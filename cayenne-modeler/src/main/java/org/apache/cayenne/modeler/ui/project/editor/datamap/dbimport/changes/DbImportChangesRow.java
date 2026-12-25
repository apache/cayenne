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
import org.apache.cayenne.modeler.toolkit.Fonts;
import org.apache.cayenne.modeler.toolkit.RowBackgrounds;
import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.font.TextAttribute;
import java.util.List;
import java.util.Map;

/**
 * A row of the DB Import Changes panel: a DataMap, a table or a procedure, or a change of a part of a table. The
 * checkbox turns on and off all changes under the row.
 */
class DbImportChangesRow extends JPanel {

    static final int HEIGHT = 24;

    private static final int INDENT = 20;
    private static final int TOGGLE_WIDTH = 16;
    private static final Color MAP_BACKGROUND = new Color(0xF7F8FA);

    private final DbImportChanges changes;
    private final List<DbImportChange> covered;
    private final DbImportChange change;
    private final int level;

    private final JLabel toggle;
    private final JCheckBox checkBox;
    private final JLabel nameLabel;
    private final JLabel detailLabel;
    private final JLabel reasonLabel;

    /**
     * Creates a row of a DataMap.
     */
    static DbImportChangesRow ofDataMap(DbImportChanges changes) {
        return new DbImportChangesRow(changes, changes.all(), null, 0,
                changes.dataMap().getName(), "icon-datamap.png");
    }

    /**
     * Creates a row of a table or a procedure.
     */
    static DbImportChangesRow ofGroup(DbImportChanges changes, DbImportChanges.Group group) {
        return new DbImportChangesRow(changes, group.all(), group.self(), 1,
                group.name(), group.procedure() ? "icon-stored-procedure.png" : "icon-dbentity.png");
    }

    /**
     * Creates a row of a change of a part of a table.
     */
    static DbImportChangesRow ofChange(DbImportChanges changes, DbImportChange change) {
        String icon = change.kind() == DbImportChange.Kind.RELATIONSHIP
                ? "icon-dbi-relationship.png"
                : "icon-dbi-column.png";
        return new DbImportChangesRow(changes, List.of(change), change, 2, change.name(), icon);
    }

    /**
     * @param covered the changes that the checkbox turns on and off
     * @param change  the change shown on the row, or null if there are only changes under it
     */
    private DbImportChangesRow(
            DbImportChanges changes,
            List<DbImportChange> covered,
            DbImportChange change,
            int level,
            String name,
            String icon) {

        this.changes = changes;
        this.covered = covered;
        this.change = change;
        this.level = level;

        this.toggle = new JLabel();
        this.checkBox = new JCheckBox();
        this.nameLabel = new JLabel(name);
        this.detailLabel = new JLabel(change != null ? change.detail() : "");
        this.reasonLabel = new JLabel();

        initLayout(IconFactory.buildIcon(icon));
        refresh();
    }

    private void initLayout(Icon icon) {
        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UIManager.getColor("Table.gridColor")),
                BorderFactory.createEmptyBorder(0, 8 + level * INDENT, 0, 14)));
        setPreferredSize(new Dimension(0, HEIGHT));
        setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));
        setAlignmentX(Component.LEFT_ALIGNMENT);
        setBackground(level == 0 ? MAP_BACKGROUND : RowBackgrounds.tinted(0));

        fixWidth(toggle, TOGGLE_WIDTH);
        checkBox.setOpaque(false);
        checkBox.getAccessibleContext().setAccessibleName(
                "Import " + (change != null ? change.label() : nameLabel.getText()));

        Font mono = Fonts.monospacedBeside(nameLabel, Font.PLAIN);
        boolean removed = change != null && change.type() == DbImportChange.Type.REMOVE;
        nameLabel.setFont(removed
                ? mono.deriveFont(Map.of(TextAttribute.STRIKETHROUGH, TextAttribute.STRIKETHROUGH_ON))
                : mono);

        JLabel mark = new JLabel(change != null ? mark(change.type()) : "", SwingConstants.CENTER);
        fixWidth(mark, GlyphButtons.WIDTH);

        if (level == 0) {
            detailLabel.setForeground(UIManager.getColor("Label.disabledForeground"));
        } else {
            detailLabel.setFont(mono);
        }

        // cut at the end when it doesn't fit
        detailLabel.setMinimumSize(new Dimension(0, HEIGHT));
        detailLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));

        add(toggle);
        add(checkBox);
        add(Box.createHorizontalStrut(6));
        add(new JLabel(icon));
        add(Box.createHorizontalStrut(6));
        add(nameLabel);
        add(mark);
        add(Box.createHorizontalStrut(6));
        add(detailLabel);
        add(Box.createHorizontalStrut(6));
        add(reasonLabel);
    }

    private static String mark(DbImportChange.Type type) {
        return switch (type) {
            case ADD -> "+";
            case CHANGE -> "~";
            case REMOVE -> "−";
        };
    }

    /**
     * Shows the arrow that hides and shows the rows under this one.
     */
    void setCollapsible(boolean collapsed, Runnable onToggle) {
        toggle.setIcon(UIManager.getIcon(collapsed ? "Tree.collapsedIcon" : "Tree.expandedIcon"));
        toggle.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                onToggle.run();
            }
        });
    }

    void onCheck(Runnable action) {
        checkBox.addActionListener(e -> {
            changes.toggle(covered);
            action.run();
        });
    }

    /**
     * Shows which changes are selected now.
     */
    void refresh() {
        int selected = (int) covered.stream().filter(changes::isSelected).count();
        boolean partial = selected > 0 && selected < covered.size();

        checkBox.setSelected(selected == covered.size());
        checkBox.putClientProperty(
                FlatClientProperties.SELECTED_STATE,
                partial ? FlatClientProperties.SELECTED_STATE_INDETERMINATE : null);

        // FlatLaf doesn't repaint on a change of the property alone, e.g. from "off" to "partial"
        checkBox.repaint();
        checkBox.setEnabled(covered.stream().anyMatch(c -> changes.blocker(c) == null));

        if (level == 0) {
            detailLabel.setText(partial || selected == 0
                    ? selected + " of " + DbImportChangesPanel.countOf(covered.size())
                    : DbImportChangesPanel.countOf(selected));
        }

        DbImportChange blocker = change != null ? changes.blocker(change) : null;
        reasonLabel.setText(blocker != null
                ? "needs " + blocker.label() + (blocker.type() == DbImportChange.Type.REMOVE ? " removed" : "")
                : "");
    }

    JCheckBox checkBox() {
        return checkBox;
    }

    String reason() {
        return reasonLabel.getText();
    }

    /**
     * Returns where the name would end if it was not cut, from the left edge of the panel.
     */
    int nameEnd() {
        return level * INDENT + nameLabel.getUI().getPreferredSize(nameLabel).width;
    }

    /**
     * Lines up the end of the name with the other rows.
     */
    void setNameEnd(int end) {
        fixWidth(nameLabel, end - level * INDENT);
        nameLabel.setToolTipText(nameEnd() > end ? nameLabel.getText() : null);
    }

    private static void fixWidth(JComponent component, int width) {
        Dimension size = new Dimension(width, HEIGHT);
        component.setPreferredSize(size);
        component.setMinimumSize(size);
        component.setMaximumSize(size);
    }
}
