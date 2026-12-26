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
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.font.TextAttribute;
import java.util.List;
import java.util.Map;

/**
 * Draws the rows of the DB Import Changes panel.
 */
class DbImportChangesRenderer extends JPanel implements ListCellRenderer<DbImportChangesRow> {

    static final int HEIGHT = 24;

    private static final int LEFT_PADDING = 8;
    private static final int INDENT = 20;
    private static final int TOGGLE_WIDTH = 16;
    private static final Color MAP_BACKGROUND = new Color(0xF7F8FA);

    // the names take the width of the widest of them within these bounds
    private static final int NAME_MIN_END = 300;
    private static final int NAME_MAX_END = 460;

    private final JLabel toggle;
    private final JCheckBox checkBox;
    private final JLabel icon;
    private final JLabel name;
    private final JLabel mark;
    private final JLabel detail;
    private final JLabel reason;

    private final Font font;
    private final Font removedFont;
    private final Font mono;

    // where the names end, from the left edge of the list
    private int nameEnd;

    DbImportChangesRenderer() {
        this.toggle = new JLabel();
        this.checkBox = new JCheckBox();
        this.icon = new JLabel();
        this.name = label();
        this.mark = new JLabel("", SwingConstants.CENTER);
        this.detail = label();
        this.reason = label();

        this.font = name.getFont();
        this.removedFont = font.deriveFont(Map.of(TextAttribute.STRIKETHROUGH, TextAttribute.STRIKETHROUGH_ON));
        this.mono = Fonts.monospacedBeside(detail, Font.PLAIN);
        this.nameEnd = NAME_MIN_END;

        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
        fixWidth(toggle, TOGGLE_WIDTH);
        fixWidth(mark, GlyphButtons.WIDTH);
        checkBox.setOpaque(false);

        // cut at the end when it doesn't fit
        detail.setMinimumSize(new Dimension(0, HEIGHT));
        detail.setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));

        add(toggle);
        add(checkBox);
        add(Box.createHorizontalStrut(6));
        add(icon);
        add(Box.createHorizontalStrut(6));
        add(name);
        add(mark);
        add(Box.createHorizontalStrut(6));
        add(detail);
        add(Box.createHorizontalStrut(6));
        add(reason);
    }

    private static JLabel label() {
        JLabel label = new JLabel();
        label.putClientProperty("html.disable", true);
        return label;
    }

    private static void fixWidth(JComponent component, int width) {
        Dimension size = new Dimension(width, HEIGHT);
        component.setPreferredSize(size);
        component.setMinimumSize(size);
        component.setMaximumSize(size);
    }

    /**
     * Lines up the ends of the names of the rows.
     */
    void alignNames(List<DbImportChangesRow> rows) {
        int end = rows.stream().mapToInt(this::nameEnd).max().orElse(0);
        nameEnd = Math.clamp(end, NAME_MIN_END, NAME_MAX_END);
    }

    private int nameEnd(DbImportChangesRow row) {
        return row.level() * INDENT + name.getFontMetrics(font).stringWidth(row.name());
    }

    boolean isNameCut(DbImportChangesRow row) {
        return nameEnd(row) > nameEnd;
    }

    boolean isToggleAt(DbImportChangesRow row, int x) {
        int start = LEFT_PADDING + row.level() * INDENT;
        return row.isCollapsible() && x >= start && x < start + TOGGLE_WIDTH;
    }

    boolean isCheckBoxAt(DbImportChangesRow row, int x) {
        int start = LEFT_PADDING + row.level() * INDENT + TOGGLE_WIDTH;
        return x >= start && x < start + checkBox.getPreferredSize().width;
    }

    @Override
    public Component getListCellRendererComponent(
            JList<? extends DbImportChangesRow> list,
            DbImportChangesRow row,
            int index,
            boolean selected,
            boolean hasFocus) {

        boolean focused = list.isFocusOwner();
        Color foreground = !selected
                ? UIManager.getColor("Label.foreground")
                : UIManager.getColor(focused ? "List.selectionForeground" : "List.selectionInactiveForeground");

        setBackground(selected
                ? UIManager.getColor(focused ? "List.selectionBackground" : "List.selectionInactiveBackground")
                : row.level() == 0 ? MAP_BACKGROUND : RowBackgrounds.tinted(0));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UIManager.getColor("Table.gridColor")),
                BorderFactory.createEmptyBorder(0, LEFT_PADDING + row.level() * INDENT, 0, 14)));

        toggle.setIcon(!row.isCollapsible()
                ? null
                : row.isCollapsed() ? IconFactory.collapsedArrowIcon() : IconFactory.expandedArrowIcon());

        checkBox.setSelected(row.isSelected());
        checkBox.setEnabled(row.isEnabled());
        checkBox.putClientProperty(
                FlatClientProperties.SELECTED_STATE,
                row.isPartial() ? FlatClientProperties.SELECTED_STATE_INDETERMINATE : null);

        icon.setIcon(row.icon());

        name.setText(row.name());
        name.setFont(row.type() == DbImportChange.Type.REMOVE ? removedFont : font);
        name.setForeground(foreground);
        fixWidth(name, nameEnd - row.level() * INDENT);

        mark.setText(mark(row.type()));
        mark.setForeground(foreground);

        detail.setText(row.detail());
        detail.setFont(row.level() == 0 ? font : mono);
        detail.setForeground(row.level() == 0 && !selected
                ? UIManager.getColor("Label.disabledForeground")
                : foreground);

        reason.setText(row.reason());
        reason.setForeground(foreground);

        getAccessibleContext().setAccessibleName(row.accessibleName());
        return this;
    }

    private static String mark(DbImportChange.Type type) {
        return switch (type) {
            case ADD -> "+";
            case CHANGE -> "~";
            case REMOVE -> "−";
            case null -> "";
        };
    }
}
