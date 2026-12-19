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
package org.apache.cayenne.modeler.ui.project.editor.project.inspections;

import org.apache.cayenne.modeler.event.display.InspectionDisplayEvent;
import org.apache.cayenne.modeler.event.display.InspectionDisplayListener;
import org.apache.cayenne.modeler.event.display.ProjectDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProjectDisplayListener;
import org.apache.cayenne.modeler.event.model.ProjectEvent;
import org.apache.cayenne.modeler.event.model.ProjectListener;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.modeler.ui.action.UpdateValidationConfigAction;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.projecttools.validation.Inspection;
import org.apache.cayenne.projecttools.validation.ValidationConfig;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.ScrollPaneConstants;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The project inspections editor: a list of the inspections grouped by the kind of the checked model objects, each
 * with a checkbox that enables or disables it. Laid out like the class list of the cgen editor.
 */
public class InspectionsTab extends ProjectPanel
        implements ProjectDisplayListener, ProjectListener, InspectionDisplayListener {

    private static final int ROW_HEIGHT = 22;

    // the inspection checkboxes are indented under the checkbox of their group
    private static final int GROUP_INDENT = 8;
    private static final int INSPECTION_INDENT = 28;

    private final JCheckBox selectAll;
    private final JPanel inspectionList;
    private final JScrollPane scrollPane;
    private final List<GroupRow> groupRows;
    private final Map<Inspection, InspectionRow> inspectionRows;

    private Set<Inspection> enabledInspections;
    private InspectionRow highlightedRow;

    public InspectionsTab(ProjectSession session) {
        super(session);

        this.selectAll = new JCheckBox("Select All");
        this.inspectionList = new JPanel();
        this.groupRows = new ArrayList<>();
        this.inspectionRows = new EnumMap<>(Inspection.class);
        this.enabledInspections = EnumSet.noneOf(Inspection.class);
        this.scrollPane = new JScrollPane(
                listHolder(),
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);

        initLayout();
        initBindings();
    }

    private void initLayout() {
        Color listBackground = UIManager.getColor("List.background");

        inspectionList.setLayout(new BoxLayout(inspectionList, BoxLayout.Y_AXIS));
        inspectionList.setBackground(listBackground);

        Map<Inspection.Group, List<Inspection>> groups = new EnumMap<>(Inspection.Group.class);
        for (Inspection inspection : Inspection.values()) {
            if (!inspection.isDeprecated()) {
                groups.computeIfAbsent(inspection.group(), g -> new ArrayList<>()).add(inspection);
            }
        }

        boolean first = true;
        for (Map.Entry<Inspection.Group, List<Inspection>> group : groups.entrySet()) {
            if (!first) {
                inspectionList.add(buildSeparator());
            }
            first = false;

            GroupRow groupRow = new GroupRow(group.getKey(), group.getValue());
            groupRows.add(groupRow);
            inspectionList.add(groupRow);

            for (Inspection inspection : group.getValue()) {
                InspectionRow row = new InspectionRow(inspection);
                inspectionRows.put(inspection, row);
                inspectionList.add(row);
            }
        }

        scrollPane.getViewport().setBackground(listBackground);
        scrollPane.getVerticalScrollBar().setUnitIncrement(12);

        // white like the list below it, with a grey line on top and bottom, as in the cgen editor
        selectAll.setOpaque(false);
        JPanel selectAllRow = new JPanel(new BorderLayout());
        selectAllRow.setBackground(listBackground);
        selectAllRow.setBorder(BorderFactory.createEmptyBorder(4, GROUP_INDENT, 4, 8));
        selectAllRow.add(selectAll, BorderLayout.WEST);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(listBackground);
        header.add(selectAllRow, BorderLayout.CENTER);
        header.add(buildSeparator(), BorderLayout.SOUTH);

        setLayout(new BorderLayout());
        add(header, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
    }

    private void initBindings() {
        selectAll.addActionListener(e -> updateInspections(inspectionRows.keySet(), selectAll.isSelected()));

        session.addProjectDisplayListener(this);
        session.addProjectListener(this);
        session.addInspectionDisplayListener(this);

        // the tab is created before the project is selected
        refreshFromProject(session.getSelectedProject());
    }

    // keeps the rows at their preferred height instead of stretching them over the viewport
    private JPanel listHolder() {
        JPanel listHolder = new JPanel(new BorderLayout());
        listHolder.setBackground(UIManager.getColor("List.background"));
        listHolder.add(inspectionList, BorderLayout.NORTH);
        return listHolder;
    }

    @Override
    public void projectSelected(ProjectDisplayEvent e) {
        refreshFromProject(e.getProject());
    }

    @Override
    public void projectChanged(ProjectEvent e) {
        refreshFromProject(e.getProject());
    }

    @Override
    public void inspectionSelected(InspectionDisplayEvent event) {
        InspectionRow row = event.getInspection() != null ? inspectionRows.get(event.getInspection()) : null;
        if (row == null) {
            return;
        }

        if (highlightedRow != null) {
            highlightedRow.setHighlighted(false);
        }
        highlightedRow = row;
        row.setHighlighted(true);
        inspectionList.scrollRectToVisible(row.getBounds());
    }

    private void refreshFromProject(Project project) {
        ValidationConfig config = project != null ? ValidationConfig.fromProject(project) : new ValidationConfig();
        Set<Inspection> enabled = config.getEnabledInspections();
        enabledInspections = enabled.isEmpty() ? EnumSet.noneOf(Inspection.class) : EnumSet.copyOf(enabled);
        syncCheckBoxes();
    }

    private void syncCheckBoxes() {
        inspectionRows.values().forEach(InspectionRow::syncSelection);
        groupRows.forEach(GroupRow::syncSelection);
        selectAll.setSelected(enabledInspections.containsAll(inspectionRows.keySet()));
    }

    // enables or disables the inspections as a single undoable change of the project
    private void updateInspections(Set<Inspection> inspections, boolean enabled) {
        Set<Inspection> updated = EnumSet.copyOf(enabledInspections);
        if (enabled) {
            updated.addAll(inspections);
        } else {
            updated.removeAll(inspections);
        }

        if (updated.equals(enabledInspections)) {
            syncCheckBoxes();
            return;
        }

        // the project change event refreshes the checkboxes
        app.getActionManager()
                .getAction(UpdateValidationConfigAction.class)
                .putConfig(new ValidationConfig(updated))
                .setUndoable(true)
                .performAction(this);
    }

    // a thin grey line that does not stretch vertically under the BoxLayout of the list
    private static JSeparator buildSeparator() {
        JSeparator separator = new JSeparator();
        separator.setMaximumSize(new Dimension(Integer.MAX_VALUE, separator.getPreferredSize().height));
        return separator;
    }

    /**
     * A row of the list: a real checkbox and a label. Clicking anywhere in the row toggles the checkbox.
     */
    private abstract static class CheckBoxRow extends JPanel {

        protected final JCheckBox checkBox;
        protected final JLabel label;

        CheckBoxRow(String text, int indent) {
            super(new BorderLayout());

            this.checkBox = new JCheckBox();
            this.label = new JLabel(text);

            checkBox.setOpaque(false);
            label.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));

            setBackground(UIManager.getColor("List.background"));
            setBorder(BorderFactory.createEmptyBorder(0, indent, 0, 8));
            add(checkBox, BorderLayout.WEST);
            add(label, BorderLayout.CENTER);

            checkBox.addActionListener(e -> toggled(checkBox.isSelected()));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    checkBox.doClick();
                }
            });
        }

        abstract void toggled(boolean selected);

        @Override
        public Dimension getPreferredSize() {
            // keep the width computed from the row contents, so that a narrow tab scrolls horizontally instead of
            // clipping long names
            return new Dimension(super.getPreferredSize().width, ROW_HEIGHT);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, ROW_HEIGHT);
        }
    }

    /**
     * The row of a group of inspections, whose checkbox is selected when all the inspections of the group are enabled.
     */
    private class GroupRow extends CheckBoxRow {

        private final Set<Inspection> inspections;

        GroupRow(Inspection.Group group, List<Inspection> inspections) {
            super(group.readableName(), GROUP_INDENT);
            this.inspections = EnumSet.copyOf(inspections);

            label.setFont(label.getFont().deriveFont(Font.BOLD));
            setToolTipText(group.readableName() + " inspections.");
        }

        @Override
        void toggled(boolean selected) {
            updateInspections(inspections, selected);
        }

        void syncSelection() {
            checkBox.setSelected(enabledInspections.containsAll(inspections));
        }
    }

    /**
     * The row of a single inspection, with its description as a tooltip.
     */
    private class InspectionRow extends CheckBoxRow {

        private final Inspection inspection;

        InspectionRow(Inspection inspection) {
            super(inspection.readableName(), INSPECTION_INDENT);
            this.inspection = inspection;

            String description = inspection.description();
            setToolTipText(description.endsWith(".") ? description : description + ".");
        }

        @Override
        void toggled(boolean selected) {
            updateInspections(EnumSet.of(inspection), selected);
        }

        void syncSelection() {
            checkBox.setSelected(enabledInspections.contains(inspection));
        }

        void setHighlighted(boolean highlighted) {
            setBackground(UIManager.getColor(highlighted ? "List.selectionBackground" : "List.background"));
            label.setForeground(UIManager.getColor(highlighted ? "List.selectionForeground" : "Label.foreground"));
        }
    }
}
