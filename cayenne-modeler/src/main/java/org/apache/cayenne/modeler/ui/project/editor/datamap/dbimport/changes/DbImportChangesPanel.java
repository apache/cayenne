/*****************************************************************
 *   Licensed to the Apache Software Foundation (ASF) under one
 *  or more contributor license agreements.  See the NOTICE file
 *  distributed with this work for additional information
 *  regarding copyright ownership.  The ASF licenses this file
 *  to you under the Apache License, Version 2.0 (the
 *  "License"); you may not use this file except in compliance
 *  with the License.  You may obtain a copy of the License at
 *
 *    https://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing,
 *  software distributed under the License is distributed on an
 *  "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *  KIND, either express or implied.  See the License for the
 *  specific language governing permissions and limitations
 *  under the License.
 ****************************************************************/
package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.changes;

import com.formdev.flatlaf.FlatClientProperties;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.event.model.DataMapEvent;
import org.apache.cayenne.modeler.event.model.DataMapListener;
import org.apache.cayenne.modeler.event.model.DbAttributeEvent;
import org.apache.cayenne.modeler.event.model.DbAttributeListener;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.event.model.DbEntityListener;
import org.apache.cayenne.modeler.event.model.DbRelationshipEvent;
import org.apache.cayenne.modeler.event.model.DbRelationshipListener;
import org.apache.cayenne.modeler.event.model.ProcedureEvent;
import org.apache.cayenne.modeler.event.model.ProcedureListener;
import org.apache.cayenne.modeler.event.model.ProcedureParameterEvent;
import org.apache.cayenne.modeler.event.model.ProcedureParameterListener;
import org.apache.cayenne.modeler.pref.dbconnector.DBConnector;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.AppPanel;
import org.apache.cayenne.modeler.ui.dock.DockTool;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.runner.ModelerDbLoaderContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The dock tool that runs the DB import and shows the changes it found, by DataMap and by table. The user turns off the
 * changes that are not needed, and applies the rest to their DataMaps.
 */
public class DbImportChangesPanel extends AppPanel implements DockTool {

    public static final String ID = "dbImportChanges";

    private static final Logger LOGGER = LoggerFactory.getLogger(DbImportChangesPanel.class);

    private static final String LIST_CARD = "list";
    private static final String MESSAGE_CARD = "message";

    private static final Color WARNING_BACKGROUND = new Color(0xFFF4DF);
    private static final Color WARNING_BORDER = new Color(0xECD6A8);

    // the names take the width of the widest of them within these bounds
    private static final int NAME_MIN_END = 300;
    private static final int NAME_MAX_END = 460;

    private final ProjectSession session;
    private final ModelListener modelListener;

    private final JPanel toolbar;
    private final JLabel statusLabel;
    private final JButton discardButton;
    private final JButton applyButton;
    private final JButton cancelButton;

    private final JTextArea warningText;
    private final JScrollPane warningPane;
    private final RowList list;
    private final CardLayout cards;
    private final JPanel content;
    private final JProgressBar progress;
    private final JLabel messageTitle;
    private final JLabel messageDetail;

    private final List<DbImportChangesRow> rows;

    // the DataMaps and tables whose changes are hidden
    private final Set<Object> collapsed;

    // the DataMaps changed by the user since the start of the import
    private final Set<DataMap> edited;

    private DbImportRun run;
    private List<DbImportRun.Loaded> pending;
    private List<DbImportRun.Failure> failures;
    private List<DataMap> applying;

    public DbImportChangesPanel(Application app, ProjectSession session) {
        super(app);
        this.session = session;
        this.modelListener = new ModelListener();

        this.toolbar = new JPanel();
        this.statusLabel = new JLabel();
        this.discardButton = new JButton("Discard");
        this.applyButton = new JButton("Apply");
        this.cancelButton = new JButton("Cancel");

        this.warningText = new JTextArea();
        this.warningPane = new WarningPane(warningText);
        this.list = new RowList();
        this.cards = new CardLayout();
        this.content = new JPanel(cards);
        this.progress = new JProgressBar();
        this.messageTitle = new JLabel();
        this.messageDetail = new JLabel("", SwingConstants.CENTER);

        this.rows = new ArrayList<>();
        this.collapsed = new HashSet<>();
        this.edited = new HashSet<>();
        this.pending = List.of();
        this.failures = List.of();
        this.applying = List.of();

        initLayout();
        initBindings();
        showIdle();
    }

    private void initLayout() {
        setLayout(new BorderLayout());

        // shown by the dock in its header. Not a JToolBar, as FlatLaf draws the buttons of a toolbar flat
        toolbar.setOpaque(false);
        toolbar.setLayout(new BoxLayout(toolbar, BoxLayout.X_AXIS));

        statusLabel.setForeground(UIManager.getColor("Label.disabledForeground"));
        discardButton.setToolTipText("Drop these changes and leave the DataMaps as they are");
        discardButton.setFocusable(false);
        applyButton.setFocusable(false);
        applyButton.putClientProperty(FlatClientProperties.STYLE, """
                background: $Button.default.background; \
                foreground: $Button.default.foreground; \
                borderColor: $Button.default.borderColor; \
                hoverBackground: $Button.default.hoverBackground; \
                hoverBorderColor: $Button.default.hoverBorderColor; \
                pressedBackground: $Button.default.pressedBackground""");
        cancelButton.setFocusable(false);

        toolbar.add(statusLabel);
        toolbar.add(Box.createHorizontalStrut(12));
        toolbar.add(discardButton);
        toolbar.add(Box.createHorizontalStrut(8));
        toolbar.add(applyButton);
        toolbar.add(cancelButton);

        warningText.setEditable(false);
        warningText.setLineWrap(true);
        warningText.setWrapStyleWord(true);
        warningText.setFont(statusLabel.getFont());
        warningText.setBackground(WARNING_BACKGROUND);
        warningText.setForeground(UIManager.getColor("Label.foreground"));
        warningText.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));

        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBackground(UIManager.getColor("List.background"));
        JScrollPane listPane = new JScrollPane(list);
        listPane.setBorder(BorderFactory.createEmptyBorder());
        listPane.getViewport().setBackground(list.getBackground());

        progress.setIndeterminate(true);
        progress.setAlignmentX(Component.CENTER_ALIGNMENT);
        messageTitle.setFont(messageTitle.getFont().deriveFont(Font.BOLD));
        messageTitle.setAlignmentX(Component.CENTER_ALIGNMENT);
        messageDetail.setForeground(UIManager.getColor("Label.disabledForeground"));
        messageDetail.setAlignmentX(Component.CENTER_ALIGNMENT);

        JPanel message = new JPanel();
        message.setOpaque(false);
        message.setLayout(new BoxLayout(message, BoxLayout.Y_AXIS));
        message.add(progress);
        message.add(Box.createVerticalStrut(8));
        message.add(messageTitle);
        message.add(Box.createVerticalStrut(6));
        message.add(messageDetail);
        JPanel messageCard = new JPanel(new GridBagLayout());
        messageCard.setBackground(UIManager.getColor("List.background"));
        messageCard.add(message);

        content.add(listPane, LIST_CARD);
        content.add(messageCard, MESSAGE_CARD);

        add(warningPane, BorderLayout.NORTH);
        add(content, BorderLayout.CENTER);
    }

    private void initBindings() {
        discardButton.addActionListener(e -> clear());
        cancelButton.addActionListener(e -> clear());
        applyButton.addActionListener(e -> apply());

        // an edited DataMap may no longer fit the changes found by the import
        session.addDataMapListener(modelListener);
        session.addDbEntityListener(modelListener);
        session.addDbAttributeListener(modelListener);
        session.addDbRelationshipListener(modelListener);
        session.addProcedureListener(modelListener);
        session.addProcedureParameterListener(modelListener);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "DB Import Changes";
    }

    @Override
    public JComponent component() {
        return this;
    }

    @Override
    public JComponent toolbar() {
        return toolbar;
    }

    // stops the import, if it is running, and drops the changes
    @Override
    public void closed() {
        if (run != null) {
            run.stop();
            run = null;
        }

        session.removeDataMapListener(modelListener);
        session.removeDbEntityListener(modelListener);
        session.removeDbAttributeListener(modelListener);
        session.removeDbRelationshipListener(modelListener);
        session.removeProcedureListener(modelListener);
        session.removeProcedureParameterListener(modelListener);
    }

    /**
     * Returns whether the changes are being applied to more than one DataMap.
     */
    public static boolean isApplyingToMany(Application app) {
        return app.getFrame().getDock().getOpen(ID) instanceof DbImportChangesPanel panel && panel.applying.size() > 1;
    }

    /**
     * Starts the import for the given DataMaps, and shows the changes it finds in the dock in place of the previous
     * ones. If an import is running already, only shows its progress.
     */
    public static void run(Application app, Map<DataMap, DBConnector> connectors) {
        ((DbImportChangesPanel) app.getFrame().getDock().show(ID)).run(connectors);
    }

    private void run(Map<DataMap, DBConnector> connectors) {
        if (run != null) {
            return;
        }

        clear();
        run = new DbImportRun(
                connectors,
                dataMap -> new ModelerDbLoaderContext(session, app, dataMap),
                this::showResult);
        showRunning();
        run.execute();
    }

    void showResult(DbImportRun.Result result) {
        run = null;

        // a DataMap may have been removed while the import was running
        Collection<DataMap> dataMaps = session.project().getDataMaps();
        failures = result.failures().stream().filter(f -> dataMaps.contains(f.dataMap())).toList();
        List<DbImportRun.Loaded> loaded = result.loaded().stream()
                .filter(l -> dataMaps.contains(l.changes().dataMap()))
                .toList();
        pending = loaded.stream().filter(l -> !l.changes().all().isEmpty()).toList();

        if (!pending.isEmpty()) {
            showPending();
        } else if (!loaded.isEmpty()) {
            showWarnings(failureMessages());
            showMessage("No changes", quotedNames(loaded.stream().map(l -> l.changes().dataMap()).toList())
                    + (loaded.size() == 1 ? " already matches the database." : " already match the database."));
        } else if (failures.size() == 1) {
            showWarnings(List.of());
            showMessage("Can’t load the database schema", failures.getFirst().message() + " See Logs for details.");
        } else if (!failures.isEmpty()) {
            showWarnings(failureMessages());
            showMessage("Can’t load the database schema", "See Logs for details.");
        } else {
            showIdle();
        }
    }

    // drops the changes and stops the import, if it is running
    private void clear() {
        if (run != null) {
            run.stop();
            run = null;
        }
        pending = List.of();
        failures = List.of();
        edited.clear();
        collapsed.clear();
        showIdle();
    }

    private void apply() {
        List<DbImportRun.Loaded> toApply = pending.stream().filter(l -> l.changes().selectedCount() > 0).toList();
        if (toApply.isEmpty()) {
            return;
        }

        int total = pending.stream().mapToInt(l -> l.changes().all().size()).sum();
        int selected = selectedCount();
        int applied = selected;
        List<String> errors = new ArrayList<>();

        applying = toApply.stream().map(l -> l.changes().dataMap()).toList();
        try {
            for (DbImportRun.Loaded loaded : toApply) {
                int count = loaded.changes().selectedCount();
                try {
                    Set<String> failed = loaded.apply();
                    errors.addAll(failed);
                    applied -= failed.size();
                } catch (Exception e) {
                    LOGGER.error("Error applying DB import changes", e);
                    errors.add("Can’t apply the changes to “" + loaded.changes().dataMap().getName() + "”: "
                            + DbImportRun.sentence(DbImportRun.messageOf(e)));
                    applied -= count;
                }
            }
        } finally {

            // the edits made before may refer to the objects that are gone
            app.getUndoManager().discardAllEdits();

            String names = applying.stream().map(DataMap::getName).collect(Collectors.joining(", "));
            applying = List.of();
            clear();

            showWarnings(errors);
            showMessage(
                    (applied == 0 ? "No changes" : countOf(applied)) + " applied to " + names,
                    total > selected ? countOf(total - selected) + " skipped" : "");
        }
    }

    private void showIdle() {
        showWarnings(List.of());
        showMessage("No changes to review", "Use Run Import on the DB Import tab of a DataMap.");
    }

    private void showRunning() {
        showWarnings(List.of());
        showMessage("Reading the database schema…", "");
        progress.setVisible(true);
        cancelButton.setVisible(true);
    }

    private void showMessage(String title, String detail) {
        rows.clear();
        list.removeAll();

        messageTitle.setText(title);

        // a label only wraps HTML. A long error is wrapped at a fixed width
        messageDetail.setText(detail.length() > 90
                ? "<html><div style='width:420px;text-align:center'>" + escape(detail) + "</div></html>"
                : detail);
        progress.setVisible(false);
        cancelButton.setVisible(false);
        discardButton.setVisible(false);
        applyButton.setVisible(false);
        statusLabel.setText("");
        cards.show(content, MESSAGE_CARD);
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private void showPending() {
        cancelButton.setVisible(false);
        discardButton.setVisible(true);
        applyButton.setVisible(true);
        applyButton.setToolTipText("Apply the changes to " + pending.stream()
                .map(l -> l.changes().dataMap().getName())
                .collect(Collectors.joining(", ")));

        showPendingWarnings();
        rebuildRows();
        cards.show(content, LIST_CARD);
    }

    private void showPendingWarnings() {
        List<String> warnings = new ArrayList<>(failureMessages());
        List<DataMap> outdated = pending.stream()
                .map(l -> l.changes().dataMap())
                .filter(edited::contains)
                .toList();
        if (!outdated.isEmpty()) {
            warnings.add(quotedNames(outdated) + (outdated.size() == 1 ? " was" : " were")
                    + " edited after this import, so some changes may be out of date.");
        }
        showWarnings(warnings);
    }

    private List<String> failureMessages() {
        return failures.stream()
                .map(f -> "Can’t load the database schema for “" + f.dataMap().getName() + "”: " + f.message())
                .toList();
    }

    private void showWarnings(List<String> warnings) {
        warningText.setText(String.join("\n", warnings));
        warningText.setCaretPosition(0);
        warningPane.setVisible(!warnings.isEmpty());
        revalidate();
    }

    private void rebuildRows() {
        rows.clear();
        list.removeAll();

        for (DbImportRun.Loaded loaded : pending) {
            DbImportChanges changes = loaded.changes();
            if (!addRow(DbImportChangesRow.ofDataMap(changes), changes)) {
                continue;
            }

            for (DbImportChanges.Group group : changes.groups()) {
                DbImportChangesRow row = DbImportChangesRow.ofGroup(changes, group);
                if (group.children().isEmpty()) {
                    addRow(row);
                } else if (addRow(row, group)) {
                    group.children().forEach(c -> addRow(DbImportChangesRow.ofChange(changes, c)));
                }
            }
        }
        list.add(Box.createVerticalGlue());

        int nameEnd = rows.stream().mapToInt(DbImportChangesRow::nameEnd).max().orElse(0);
        int end = Math.clamp(nameEnd, NAME_MIN_END, NAME_MAX_END);
        rows.forEach(r -> r.setNameEnd(end));

        refreshStatus();
        list.revalidate();
        list.repaint();
    }

    // adds a row that can be collapsed, and returns whether it is expanded
    private boolean addRow(DbImportChangesRow row, Object key) {
        boolean isCollapsed = collapsed.contains(key);
        row.setCollapsible(isCollapsed, () -> {
            if (!collapsed.remove(key)) {
                collapsed.add(key);
            }
            rebuildRows();
        });
        addRow(row);
        return !isCollapsed;
    }

    private void addRow(DbImportChangesRow row) {
        row.onCheck(() -> {
            rows.forEach(DbImportChangesRow::refresh);
            refreshStatus();
        });
        rows.add(row);
        list.add(row);
    }

    private void refreshStatus() {
        int total = pending.stream().mapToInt(l -> l.changes().all().size()).sum();
        int selected = selectedCount();
        statusLabel.setText(selected == total ? countOf(total) : selected + " of " + countOf(total) + " selected");
        applyButton.setEnabled(selected > 0);
    }

    private int selectedCount() {
        return pending.stream().mapToInt(l -> l.changes().selectedCount()).sum();
    }

    static String countOf(int changes) {
        return changes == 1 ? "1 change" : changes + " changes";
    }

    private static String quotedNames(List<DataMap> dataMaps) {
        return dataMaps.stream().map(m -> "“" + m.getName() + "”").collect(Collectors.joining(", "));
    }

    List<DbImportChangesRow> rows() {
        return rows;
    }

    String message() {
        return messageTitle.getText();
    }

    String messageDetail() {
        return messageDetail.getText();
    }

    String warning() {
        return warningText.getText();
    }

    String status() {
        return statusLabel.getText();
    }

    JButton applyButton() {
        return applyButton;
    }

    private void dataMapEdited(DataMap dataMap) {
        if (!applying.isEmpty() || (run == null && pending.isEmpty())) {
            return;
        }

        // an object that was just removed has no DataMap
        DataMap map = dataMap != null ? dataMap : session.getSelectedDataMap();
        if (map != null) {
            edited.add(map);
        } else {
            edited.addAll(session.project().getDataMaps());
        }

        if (!pending.isEmpty()) {
            showPendingWarnings();
        }
    }

    private class ModelListener implements DataMapListener, DbEntityListener, DbAttributeListener,
            DbRelationshipListener, ProcedureListener, ProcedureParameterListener {

        @Override
        public void dataMapChanged(DataMapEvent e) {
            // the panel shows the name of the DataMap
            if (e.isNameChange() && !pending.isEmpty()) {
                showPending();
            }
        }

        @Override
        public void dataMapAdded(DataMapEvent e) {
        }

        @Override
        public void dataMapRemoved(DataMapEvent e) {
            if (!applying.isEmpty() || pending.isEmpty()) {
                return;
            }

            pending = pending.stream().filter(l -> l.changes().dataMap() != e.getDataMap()).toList();
            if (pending.isEmpty()) {
                clear();
            } else {
                showPending();
            }
        }

        @Override
        public void dbEntityChanged(DbEntityEvent e) {
            dataMapEdited(e.getEntity().getDataMap());
        }

        @Override
        public void dbEntityAdded(DbEntityEvent e) {
            dataMapEdited(e.getEntity().getDataMap());
        }

        @Override
        public void dbEntityRemoved(DbEntityEvent e) {
            dataMapEdited(e.getEntity().getDataMap());
        }

        @Override
        public void dbAttributeChanged(DbAttributeEvent e) {
            dataMapEdited(e.getEntity().getDataMap());
        }

        @Override
        public void dbAttributeAdded(DbAttributeEvent e) {
            dataMapEdited(e.getEntity().getDataMap());
        }

        @Override
        public void dbAttributeRemoved(DbAttributeEvent e) {
            dataMapEdited(e.getEntity().getDataMap());
        }

        @Override
        public void dbRelationshipChanged(DbRelationshipEvent e) {
            dataMapEdited(e.getEntity().getDataMap());
        }

        @Override
        public void dbRelationshipAdded(DbRelationshipEvent e) {
            dataMapEdited(e.getEntity().getDataMap());
        }

        @Override
        public void dbRelationshipRemoved(DbRelationshipEvent e) {
            dataMapEdited(e.getEntity().getDataMap());
        }

        @Override
        public void procedureChanged(ProcedureEvent e) {
            dataMapEdited(e.getProcedure().getDataMap());
        }

        @Override
        public void procedureAdded(ProcedureEvent e) {
            dataMapEdited(e.getProcedure().getDataMap());
        }

        @Override
        public void procedureRemoved(ProcedureEvent e) {
            dataMapEdited(e.getProcedure().getDataMap());
        }

        @Override
        public void procedureParameterChanged(ProcedureParameterEvent e) {
            dataMapEdited(session.getSelectedDataMap());
        }

        @Override
        public void procedureParameterAdded(ProcedureParameterEvent e) {
            dataMapEdited(session.getSelectedDataMap());
        }

        @Override
        public void procedureParameterRemoved(ProcedureParameterEvent e) {
            dataMapEdited(session.getSelectedDataMap());
        }
    }

    // as high as its text, but leaves at least a half of the panel to the rest
    private class WarningPane extends JScrollPane {

        WarningPane(JTextArea text) {
            super(text, VERTICAL_SCROLLBAR_AS_NEEDED, HORIZONTAL_SCROLLBAR_NEVER);
            setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, WARNING_BORDER));
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension size = super.getPreferredSize();
            int available = DbImportChangesPanel.this.getHeight();
            return available > 0 ? new Dimension(size.width, Math.min(size.height, available / 2)) : size;
        }
    }

    // the rows fill the width of the dock and scroll vertically
    private static class RowList extends JPanel implements Scrollable {

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return DbImportChangesRow.HEIGHT;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return visibleRect.height - DbImportChangesRow.HEIGHT;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
