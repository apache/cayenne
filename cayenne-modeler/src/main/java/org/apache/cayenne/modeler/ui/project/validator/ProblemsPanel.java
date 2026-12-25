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
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.event.ChangeListener;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.project.ProjectObjects;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.pref.adapters.ProblemsPrefs;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.project.validation.InspectionParts;
import org.apache.cayenne.modeler.project.validation.ProblemHighlights;
import org.apache.cayenne.modeler.project.validation.ValidationState;
import org.apache.cayenne.modeler.toolkit.AppPanel;
import org.apache.cayenne.modeler.toolkit.Renderers;
import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.toolkit.icon.ScaledIcon;
import org.apache.cayenne.modeler.toolkit.icon.TurnOffIcon;
import org.apache.cayenne.modeler.toolkit.rows.ObjectRow;
import org.apache.cayenne.modeler.toolkit.rows.ObjectRowList;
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

    private static final Icon TURN_OFF = new TurnOffIcon();

    private static final String LIST_CARD = "list";
    private static final String EMPTY_CARD = "empty";

    // a list of more objects with the same single problem than the max shows only the first few
    private static final int SIMILAR_MAX = 6;
    private static final int SIMILAR_SHOWN = 5;

    private final ProjectSession session;
    private final JPanel toolbar;
    private final JLabel statusLabel;
    private final JButton inspectionsOffButton;
    private final JButton validateButton;
    private final ObjectRowList list;
    private final JLabel emptyLabel;
    private final CardLayout cards;
    private final JPanel content;

    private final ValidationState state;
    private final ChangeListener stateListener;
    private List<ValidationFailure> shown;
    private Set<String> collapsed;

    // the lists of objects with the same single problem that are shown in full
    private final Set<String> similarShown;
    private int shownRuns;

    public ProblemsPanel(Application app, ProjectSession session) {
        super(app);
        this.session = session;
        this.state = session.validation();
        this.stateListener = e -> refresh();
        this.toolbar = new JPanel();
        this.statusLabel = new JLabel();
        this.inspectionsOffButton = GlyphButtons.flat(new JButton());
        this.validateButton = new JButton("Validate");
        this.list = new ObjectRowList();
        this.emptyLabel = new JLabel("", SwingConstants.CENTER);
        this.cards = new CardLayout();
        this.content = new JPanel(cards);
        this.shown = List.of();
        this.collapsed = prefs().getCollapsed();
        this.similarShown = new HashSet<>();

        initLayout();
        initBindings();
        state.addChangeListener(stateListener);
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
        validateButton.addActionListener(e -> app.getActionManager().getAction(ValidateAction.class).performAction(e));
        inspectionsOffButton.addActionListener(
                e -> app.getActionManager().getAction(ShowInspectionsAction.class).performAction(e));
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

    @Override
    public void closed() {
        state.removeChangeListener(stateListener);
    }

    private ProblemsPrefs prefs() {
        return new ProblemsPrefs(app.getPrefsManager().projectPref(session.project(), ProblemsPrefs.NODE));
    }

    private void refresh() {
        List<ValidationFailure> failures = state.getFullResult();
        boolean changed = !failures.equals(shown);
        boolean hadProblems = !shown.isEmpty();
        this.shown = failures;
        if (hadProblems != !shown.isEmpty()) {
            app.getFrame().getDock().titleChanged(ID);
        }

        // a new run lists the similar problems short again
        int runs = state.getRuns();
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
        // no count when there are none, as the list says "No problems"
        int count = shown.size();
        statusLabel.setText(count == 0 ? "" : count == 1 ? "1 problem" : count + " problems");

        int off = state.getDisabledCount();
        inspectionsOffButton.setVisible(off > 0);
        inspectionsOffButton.setText(off == 1 ? "1 inspection off" : off + " inspections off");
    }

    private void rebuildRows() {
        List<ObjectRow> rows = new ArrayList<>();

        // groups by DataMap, then by owner, in the order of the validation run
        Map<DataMap, Map<Object, List<ValidationFailure>>> groups = new LinkedHashMap<>();
        for (ValidationFailure f : shown) {
            Object owner = ProjectObjects.ownerOf(f.getSource());
            groups.computeIfAbsent(ProjectObjects.dataMapOf(owner), m -> new LinkedHashMap<>())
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
            rows.add(groupRow(0, mapKey, map != null ? map : session.project(),
                    map != null ? map.getName() : "Project", count, mapCollapsed, mapHeaderFailure));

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
                        rows.add(failureRow(1, failure));
                    }
                    if (cut && seen == SIMILAR_SHOWN) {
                        String note = (similarCount - SIMILAR_SHOWN) + " similar problems";
                        rows.add(new ObjectRow(1, similarKey, null, note, () -> showSimilar(similarKey)).note());
                    }
                    continue;
                }

                // the other problems of the DataMap itself come first, with no header of their own
                if (owner == map) {
                    if (mapHeaderFailure == null) {
                        for (ValidationFailure f : ownerGroup.getValue()) {
                            rows.add(failureRow(1, f));
                        }
                    }
                    continue;
                }

                // a single problem of the object itself is shown on the header
                List<ValidationFailure> failures = ownerGroup.getValue();
                List<ValidationFailure> ownFailures = failures.stream().filter(f -> f.getSource() == owner).toList();
                ValidationFailure headerFailure = ownFailures.size() == 1 ? ownFailures.getFirst() : null;

                String ownerKey = mapKey + "/" + owner.getClass().getSimpleName() + ":" + Renderers.objectName(owner);
                boolean ownerCollapsed = collapsed.contains(ownerKey);
                rows.add(groupRow(1, ownerKey, owner, Renderers.objectName(owner), failures.size(), ownerCollapsed,
                        headerFailure));

                if (!ownerCollapsed) {
                    for (ValidationFailure f : failures) {
                        if (f != headerFailure) {
                            rows.add(failureRow(2, f));
                        }
                    }
                }
            }
        }

        list.setRows(rows);
        emptyLabel.setText(state.hasRun() ? "No problems" : "");
        cards.show(content, rows.isEmpty() ? EMPTY_CARD : LIST_CARD);
    }

    // a header with the number of the problems under it. A single problem of the object itself is shown on the header
    private ObjectRow groupRow(
            int level,
            String key,
            Object object,
            String name,
            int count,
            boolean collapsed,
            ValidationFailure failure) {

        ObjectRow row = new ObjectRow(level, key, IconFactory.iconForObject(object), name,
                failure != null ? () -> navigateTo(failure) : () -> navigateToObject(object)).count(count);

        // nothing to collapse if the only problem is on the header
        if (count > (failure != null ? 1 : 0)) {
            row.collapsible(collapsed, () -> toggle(key));
        }
        return failure != null ? addProblem(row, failure) : row;
    }

    // a member that has a problem, or an object with a single problem of its own. The other problems of an object
    // itself have no name, as it is on the header above them
    private ObjectRow failureRow(int level, ValidationFailure failure) {
        Object source = failure.getSource();
        boolean named = !(source instanceof DataMap) && (level == 1 || source != ProjectObjects.ownerOf(source));
        return addProblem(
                new ObjectRow(level, failure, named ? IconFactory.iconForObject(source) : null,
                        named ? Renderers.objectName(source) : "", () -> navigateTo(failure)),
                failure);
    }

    private ObjectRow addProblem(ObjectRow row, ValidationFailure failure) {
        row.text(failure.getDescription());
        Inspection inspection = ValidationState.inspectionOf(failure);
        return inspection != null
                ? row.action(TURN_OFF, "Turn off \"" + inspection.readableName() + "\"", () -> turnOff(inspection))
                : row;
    }

    // an object whose only problem is its own, that takes a single row
    private static boolean isSimilar(Object owner, List<ValidationFailure> failures, DataMap map) {
        return owner != map && failures.size() == 1 && failures.getFirst().getSource() == owner;
    }

    private static String similarKey(String mapKey, ValidationFailure failure) {
        return "similar:" + mapKey + ":" + failure.getDescription();
    }

    private void showSimilar(String key) {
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
                .thenComparing(e -> Renderers.objectName(e.getKey()), String.CASE_INSENSITIVE_ORDER));
        return sorted;
    }

    private void toggle(String groupKey) {
        Set<String> updated = new LinkedHashSet<>(collapsed);
        if (!updated.remove(groupKey)) {
            updated.add(groupKey);
        }

        this.collapsed = updated;
        prefs().setCollapsed(updated);
        rebuildRows();
    }

    void navigateTo(ValidationFailure failure) {
        session.navigateTo(
                failure.getSource(),
                InspectionParts.partOf(ValidationState.inspectionOf(failure)),
                new ProblemHighlights(state, ProjectObjects.ownerOf(failure.getSource())));
    }

    private void navigateToObject(Object object) {
        session.navigateTo(object, null, new ProblemHighlights(state, object));
    }

    private void turnOff(Inspection inspection) {
        app.getActionManager().getAction(DisableInspectionAction.class)
                .putInspection(inspection)
                .performAction(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, null));
    }
}
