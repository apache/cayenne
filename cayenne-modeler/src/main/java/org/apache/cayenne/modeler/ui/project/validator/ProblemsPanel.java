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
package org.apache.cayenne.modeler.ui.project.validator;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.pref.adapters.ProblemsPrefs;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.project.validation.ValidationState;
import org.apache.cayenne.modeler.toolkit.AppPanel;
import org.apache.cayenne.modeler.toolkit.Renderers;
import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.toolkit.icon.ScaledIcon;
import org.apache.cayenne.modeler.ui.action.DisableInspectionAction;
import org.apache.cayenne.modeler.ui.action.ShowInspectionsAction;
import org.apache.cayenne.modeler.ui.action.ValidateAction;
import org.apache.cayenne.modeler.ui.dock.DockTool;
import org.apache.cayenne.projecttools.validation.Inspection;
import org.apache.cayenne.validation.ValidationFailure;

/**
 * The dock tool that shows the problems found by the last full validation run, grouped by DataMap and then by
 * entity, embeddable, procedure or query. A click on a problem, or Enter, goes to it. The live checks of the edited
 * objects don't change the panel: a fixed problem stays listed until the next full run.
 */
public class ProblemsPanel extends AppPanel implements DockTool {

    public static final String ID = "problems";

    private static final String LIST_CARD = "list";
    private static final String EMPTY_CARD = "empty";

    // the member column measures its widest cell within these bounds
    private static final int MEMBER_MIN_WIDTH = 80;

    // a list of more objects with the same single problem than the max shows only the first few
    private static final int SIMILAR_MAX = 6;
    private static final int SIMILAR_SHOWN = 5;
    // the member column before the panel has a width
    private static final int MEMBER_MAX_WIDTH = 260;


    private final ProjectSession session;
    private final JPanel toolbar;
    private final JLabel statusLabel;
    private final JButton inspectionsOffButton;
    private final JButton validateButton;
    private final RowList list;
    private final JLabel emptyLabel;
    private final CardLayout cards;
    private final JPanel content;
    private final List<ProblemsRow> rows;

    private ValidationState state;
    private List<ValidationFailure> shown;
    private Set<String> collapsed;

    // the lists of objects with the same single problem that are shown in full
    private final Set<String> similarShown;
    private int shownRuns;
    private ProblemsRow highlighted;

    public ProblemsPanel(Application app, ProjectSession session) {
        super(app);
        this.session = session;
        this.toolbar = new JPanel();
        this.statusLabel = new JLabel();
        this.inspectionsOffButton = GlyphButtons.flat(new JButton());
        this.validateButton = new JButton("Validate");
        this.list = new RowList();
        this.emptyLabel = new JLabel("", SwingConstants.CENTER);
        this.cards = new CardLayout();
        this.content = new JPanel(cards);
        this.rows = new ArrayList<>();
        this.shown = List.of();
        this.collapsed = Set.of();
        this.similarShown = new HashSet<>();

        initLayout();
        initBindings();
        refresh();
    }

    private void initLayout() {
        setLayout(new BorderLayout());

        // shown by the dock in its header. Not a JToolBar, as FlatLaf draws the buttons of a toolbar flat, and the
        // Validate button should look like a button
        toolbar.setOpaque(false);
        toolbar.setLayout(new BoxLayout(toolbar, BoxLayout.X_AXIS));

        statusLabel.setForeground(UIManager.getColor("Label.disabledForeground"));
        inspectionsOffButton.setForeground(UIManager.getColor("Component.linkColor"));
        inspectionsOffButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        inspectionsOffButton.setToolTipText("Show the inspections of the project, to turn them back on");
        validateButton.setFocusable(false);
        validateButton.setToolTipText("Validate the project (⇧⌘V)");

        toolbar.add(statusLabel);
        toolbar.add(Box.createHorizontalStrut(8));
        toolbar.add(inspectionsOffButton);
        toolbar.add(Box.createHorizontalStrut(8));
        toolbar.add(validateButton);

        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBackground(UIManager.getColor("List.background"));
        list.setFocusable(true);

        JScrollPane scrollPane = new JScrollPane(list);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());

        emptyLabel.setForeground(UIManager.getColor("Label.disabledForeground"));
        JPanel emptyPanel = new JPanel(new BorderLayout());
        emptyPanel.setBackground(UIManager.getColor("List.background"));
        emptyPanel.add(emptyLabel, BorderLayout.CENTER);

        content.add(scrollPane, LIST_CARD);
        content.add(emptyPanel, EMPTY_CARD);
        add(content, BorderLayout.CENTER);
    }

    private void initBindings() {

        // the member column takes the width the messages leave, so it changes with the width of the panel
        list.addComponentListener(new ComponentAdapter() {
            private int width;

            @Override
            public void componentResized(ComponentEvent e) {
                if (list.getWidth() != width) {
                    width = list.getWidth();
                    sizeMemberColumn();
                    list.revalidate();
                }
            }
        });
        validateButton.addActionListener(e -> app.getActionManager().getAction(ValidateAction.class).performAction(e));
        inspectionsOffButton.addActionListener(
                e -> app.getActionManager().getAction(ShowInspectionsAction.class).performAction(e));

        bindKey(KeyEvent.VK_UP, "previous", () -> moveHighlight(-1));
        bindKey(KeyEvent.VK_DOWN, "next", () -> moveHighlight(1));
        bindKey(KeyEvent.VK_ENTER, "activate", () -> {
            if (highlighted != null) {
                highlighted.activate();
            }
        });
        bindKey(KeyEvent.VK_LEFT, "collapse", () -> setHighlightedCollapsed(true));
        bindKey(KeyEvent.VK_RIGHT, "expand", () -> setHighlightedCollapsed(false));

        list.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                if (highlighted == null && !rows.isEmpty()) {
                    highlight(rows.getFirst());
                } else if (highlighted != null) {
                    highlighted.updateColors();
                }
            }

            @Override
            public void focusLost(FocusEvent e) {
                if (highlighted != null) {
                    highlighted.updateColors();
                }
            }
        });
    }

    private void bindKey(int keyCode, String name, Runnable action) {
        list.getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(keyCode, 0), name);
        list.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Problems";
    }

    // the warning sign of the dialogs, while there are problems
    @Override
    public Icon icon() {
        return shown.isEmpty() ? null : new ScaledIcon(UIManager.getIcon("OptionPane.warningIcon"), 14);
    }

    @Override
    public JComponent component() {
        return this;
    }

    @Override
    public JComponent toolbar() {
        return toolbar;
    }

    /**
     * Starts showing the problems of the project opened in the session.
     */
    public void projectOpened() {
        this.state = session.validation();
        this.collapsed = prefs().getCollapsed();
        state.addChangeListener(e -> refresh());
        refresh();
    }

    public void projectClosed() {
        this.state = null;
        this.collapsed = Set.of();
        similarShown.clear();
        refresh();
    }

    private ProblemsPrefs prefs() {
        return new ProblemsPrefs(app.getPrefsManager().projectPref(session.project(), ProblemsPrefs.NODE));
    }

    private void refresh() {
        List<ValidationFailure> failures = state != null ? state.getFullResult() : List.of();
        boolean changed = !failures.equals(shown);
        boolean hadProblems = !shown.isEmpty();
        this.shown = failures;
        if (hadProblems != !shown.isEmpty()) {
            app.getFrame().getDock().titleChanged(ID);
        }

        // a new run lists the similar problems short again
        int runs = state != null ? state.getRuns() : 0;
        if (runs != shownRuns) {
            shownRuns = runs;
            similarShown.clear();
            changed = true;
        }

        showStatus();
        if (changed) {
            rebuildRows();
        }
    }

    private void showStatus() {
        validateButton.setEnabled(state != null);

        // no count when there are none, as the list says "No problems"
        int count = shown.size();
        statusLabel.setText(count == 0 ? "" : count == 1 ? "1 problem" : count + " problems");

        int off = state != null ? state.getDisabledCount() : 0;
        inspectionsOffButton.setVisible(off > 0);
        inspectionsOffButton.setText(off == 1 ? "1 inspection off" : off + " inspections off");
    }

    private void rebuildRows() {
        Object highlightedKey = highlighted != null ? highlighted.key() : null;

        list.removeAll();
        rows.clear();
        highlighted = null;

        // groups by DataMap, then by owner, in the order of the validation run
        Map<DataMap, Map<Object, List<ValidationFailure>>> groups = new LinkedHashMap<>();
        for (ValidationFailure f : shown) {
            Object owner = ValidationState.ownerOf(f.getSource());
            groups.computeIfAbsent(ValidationState.dataMapOf(owner), m -> new LinkedHashMap<>())
                    .computeIfAbsent(owner, o -> new ArrayList<>())
                    .add(f);
        }

        for (Map.Entry<DataMap, Map<Object, List<ValidationFailure>>> mapGroup : groups.entrySet()) {
            DataMap map = mapGroup.getKey();
            String mapKey = "map:" + (map != null ? map.getName() : "");
            int count = mapGroup.getValue().values().stream().mapToInt(List::size).sum();
            boolean mapCollapsed = collapsed.contains(mapKey);

            // a single problem of the DataMap itself is shown on its header
            List<ValidationFailure> mapFailures = mapGroup.getValue().getOrDefault(map, List.of());
            ValidationFailure mapHeaderFailure = mapFailures.size() == 1 ? mapFailures.getFirst() : null;
            addRow(new ProblemsGroupRow(this, 0, mapKey, map != null ? map : session.project(),
                    IconFactory.iconForObject(map), map != null ? map.getName() : "Project", count, mapCollapsed,
                    mapHeaderFailure));

            if (mapCollapsed) {
                continue;
            }

            List<Map.Entry<Object, List<ValidationFailure>>> owners = sortedOwners(mapGroup.getValue());

            // a long list of objects with the same single problem shows only the first few of them, unless expanded
            Map<String, Integer> similarCounts = new HashMap<>();
            for (Map.Entry<Object, List<ValidationFailure>> ownerGroup : owners) {
                if (isSimilar(ownerGroup.getKey(), ownerGroup.getValue(), map)) {
                    similarCounts.merge(similarKey(mapKey, ownerGroup.getValue().getFirst()), 1, Integer::sum);
                }
            }
            Map<String, Integer> similarSeen = new HashMap<>();

            for (Map.Entry<Object, List<ValidationFailure>> ownerGroup : owners) {
                Object owner = ownerGroup.getKey();

                // an object whose only problem is its own takes one row, with the object in place of the member
                if (isSimilar(owner, ownerGroup.getValue(), map)) {
                    ValidationFailure failure = ownerGroup.getValue().getFirst();
                    String similarKey = similarKey(mapKey, failure);
                    int similarCount = similarCounts.get(similarKey);
                    int seen = similarSeen.merge(similarKey, 1, Integer::sum);
                    boolean cut = similarCount > SIMILAR_MAX && !similarShown.contains(similarKey);
                    if (!cut || seen <= SIMILAR_SHOWN) {
                        addRow(new ProblemsFailureRow(this, 1, failure, ownerName(owner),
                                IconFactory.iconForObject(owner)));
                    }
                    if (cut && seen == SIMILAR_SHOWN) {
                        addRow(new ProblemsSimilarRow(this, 1, similarKey, similarCount - SIMILAR_SHOWN));
                    }
                    continue;
                }

                // the other problems of the DataMap itself come first, with no header of their own
                if (owner == map) {
                    if (mapHeaderFailure == null) {
                        for (ValidationFailure f : ownerGroup.getValue()) {
                            addRow(new ProblemsFailureRow(this, 1, f, member(f)));
                        }
                    }
                    continue;
                }

                // a single problem of the object itself is shown on the header
                List<ValidationFailure> failures = ownerGroup.getValue();
                List<ValidationFailure> ownFailures = failures.stream().filter(f -> f.getSource() == owner).toList();
                ValidationFailure headerFailure = ownFailures.size() == 1 ? ownFailures.getFirst() : null;

                String ownerKey = mapKey + "/" + owner.getClass().getSimpleName() + ":" + ownerName(owner);
                boolean ownerCollapsed = collapsed.contains(ownerKey);
                addRow(new ProblemsGroupRow(this, 1, ownerKey, owner, IconFactory.iconForObject(owner),
                        ownerName(owner), failures.size(), ownerCollapsed, headerFailure));

                if (!ownerCollapsed) {
                    for (ValidationFailure f : failures) {
                        if (f != headerFailure) {
                            addRow(new ProblemsFailureRow(this, 2, f, member(f)));
                        }
                    }
                }
            }
        }

        list.add(Box.createVerticalGlue());
        sizeMemberColumn();

        emptyLabel.setText(state != null && state.hasRun() ? "No problems" : "");
        cards.show(content, rows.isEmpty() ? EMPTY_CARD : LIST_CARD);

        list.revalidate();
        list.repaint();

        if (highlightedKey != null) {
            for (ProblemsRow row : rows) {
                if (highlightedKey.equals(row.key())) {
                    highlight(row);
                    break;
                }
            }
        }
    }

    private void addRow(ProblemsRow row) {
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        rows.add(row);
        list.add(row);
    }

    // the members line up in a column as wide as the widest of them, as far as the widest message leaves room for
    // in the width of the panel. The rows are indented by their level, so a deeper row has a narrower member column,
    // and the messages of all rows start at the same x
    private void sizeMemberColumn() {
        Map<ProblemsRow, Integer> natural = new HashMap<>();
        int maxIndent = 0;
        int end = 0;
        int messageWidth = 0;
        int padding = 0;
        for (ProblemsRow row : rows) {
            JComponent cell = row.memberCell();
            if (cell != null) {

                // measures the content of the cell, not the width it was given before
                cell.setPreferredSize(null);
                cell.setMinimumSize(null);
                cell.setMaximumSize(null);
                natural.put(row, cell.getPreferredSize().width);

                Insets insets = row.getInsets();
                maxIndent = Math.max(maxIndent, row.indent());
                end = Math.max(end, row.indent() + natural.get(row));
                messageWidth = Math.max(messageWidth, row.messageWidth());
                padding = Math.max(padding, insets.left - row.indent() + insets.right);
            }
        }

        // before the panel is laid out, there's no width to fit in
        int width = list.getWidth();
        int maxEnd = width > 0 ? width - padding - messageWidth : maxIndent + MEMBER_MAX_WIDTH;
        end = Math.max(Math.min(end, maxEnd), maxIndent + MEMBER_MIN_WIDTH);

        for (ProblemsRow row : rows) {
            JComponent cell = row.memberCell();
            if (cell != null) {
                ProblemsRow.fixSize(cell, end - row.indent());
                row.setMemberCut(natural.get(row) > end - row.indent());
            }
        }
    }

    // an object whose only problem is its own, that takes a single row
    private static boolean isSimilar(Object owner, List<ValidationFailure> failures, DataMap map) {
        return owner != map && failures.size() == 1 && failures.getFirst().getSource() == owner;
    }

    private static String similarKey(String mapKey, ValidationFailure failure) {
        return "similar:" + mapKey + ":" + failure.getDescription();
    }

    void showSimilar(String key) {
        similarShown.add(key);
        rebuildRows();
    }

    // the objects of a DataMap, the kinds in the order of the validation run, and the objects of a kind by name
    private static List<Map.Entry<Object, List<ValidationFailure>>> sortedOwners(
            Map<Object, List<ValidationFailure>> owners) {

        Map<Class<?>, Integer> kinds = new HashMap<>();
        for (Object owner : owners.keySet()) {
            kinds.putIfAbsent(owner != null ? owner.getClass() : Object.class, kinds.size());
        }

        List<Map.Entry<Object, List<ValidationFailure>>> sorted = new ArrayList<>(owners.entrySet());
        sorted.sort(Comparator
                .<Map.Entry<Object, List<ValidationFailure>>>comparingInt(
                        e -> kinds.get(e.getKey() != null ? e.getKey().getClass() : Object.class))
                .thenComparing(e -> e.getKey() != null ? ownerName(e.getKey()) : "", String.CASE_INSENSITIVE_ORDER));
        return sorted;
    }

    private static String ownerName(Object owner) {
        String name = switch (owner) {
            case Embeddable e -> e.getClassName();
            case DataMap m -> m.getName();
            case NamedQuery q -> q.getName();
            default -> Renderers.asString(owner);
        };
        return name == null || name.isEmpty() ? "(unnamed)" : name;
    }

    // the name of the member that a failure is about, or empty for a failure of the owner, that the group header
    // above it names
    private static String member(ValidationFailure failure) {
        Object source = failure.getSource();
        if (source == ValidationState.ownerOf(source)) {
            return "";
        }

        String name = Renderers.asString(source);
        return name == null || name.isEmpty() ? "(unnamed)" : name;
    }

    boolean listHasFocus() {
        return list.isFocusOwner();
    }

    void highlight(ProblemsRow row) {
        if (highlighted != row) {
            if (highlighted != null) {
                highlighted.setHighlighted(false);
            }
            highlighted = row;
            if (row != null) {
                row.setHighlighted(true);
                row.scrollRectToVisible(new Rectangle(row.getSize()));
            }
        }
        list.requestFocusInWindow();
    }

    private void moveHighlight(int delta) {
        if (rows.isEmpty()) {
            return;
        }

        int i = highlighted != null ? rows.indexOf(highlighted) + delta : 0;
        highlight(rows.get(Math.max(0, Math.min(rows.size() - 1, i))));
    }

    private void setHighlightedCollapsed(boolean collapse) {
        if (highlighted instanceof ProblemsGroupRow group && group.isCollapsed() != collapse) {
            toggle((String) group.key());
        }
    }

    void toggle(String groupKey) {
        Set<String> updated = new LinkedHashSet<>(collapsed);
        if (!updated.remove(groupKey)) {
            updated.add(groupKey);
        }

        this.collapsed = updated;
        prefs().setCollapsed(updated);
        rebuildRows();
    }

    void goTo(ValidationFailure failure) {

        // a problem of an object removed since the validation run has nowhere to go
        Object owner = ValidationState.ownerOf(failure.getSource());
        if (owner == null || ValidationState.dataMapOf(owner) == null) {
            return;
        }

        ValidationDisplayHandler.display(session, this, failure);
    }

    void goToObject(Object object) {

        // an object removed since the validation run has nowhere to go
        if (!(object instanceof Project) && ValidationState.dataMapOf(object) == null) {
            return;
        }

        ValidationDisplayHandler.displayObject(session, this, object);
    }

    void turnOff(Inspection inspection) {
        app.getActionManager().getAction(DisableInspectionAction.class)
                .putInspection(inspection)
                .performAction(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, null));
    }

    // the rows fill the width of the dock and scroll vertically
    private static class RowList extends JPanel implements Scrollable {

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return ProblemsRow.HEIGHT;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return visibleRect.height - ProblemsRow.HEIGHT;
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
