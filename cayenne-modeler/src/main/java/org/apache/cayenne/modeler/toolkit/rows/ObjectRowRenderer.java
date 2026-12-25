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
package org.apache.cayenne.modeler.toolkit.rows;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import javax.swing.UIManager;

import org.apache.cayenne.modeler.toolkit.Fonts;
import org.apache.cayenne.modeler.toolkit.RowBackgrounds;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;

/**
 * Draws the rows of an {@link ObjectRowList}. A list may have tens of thousands of rows, so they have no components of
 * their own.
 */
class ObjectRowRenderer extends JPanel implements ListCellRenderer<ObjectRow> {

    static final int HEIGHT = 24;

    private static final int LEFT_PADDING = 8;
    private static final int RIGHT_PADDING = 4;
    private static final int INDENT = 18;
    private static final int TOGGLE_WIDTH = 14;
    private static final int ACTION_WIDTH = HEIGHT;

    private final JLabel toggle;
    private final JLabel name;
    private final JLabel count;
    private final JLabel text;
    private final JLabel action;

    private final Font nameFont;
    private final Font noteFont;

    ObjectRowRenderer() {
        this.toggle = new JLabel();
        this.name = label();
        this.count = label();
        this.text = label();
        this.action = new JLabel("", JLabel.CENTER);
        this.nameFont = Fonts.monospacedBeside(name, Font.PLAIN);
        this.noteFont = name.getFont();

        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));

        // the arrow takes its space even if there's none, so that the icons of a level line up
        fixWidth(toggle, TOGGLE_WIDTH);
        fixWidth(action, ACTION_WIDTH);

        // takes the remaining width, and is cut at the end when it doesn't fit
        text.setMinimumSize(new Dimension(0, HEIGHT));
        text.setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));

        add(toggle);
        add(name);
        add(Box.createHorizontalStrut(8));
        add(count);
        add(text);
        add(action);
    }

    private static JLabel label() {
        JLabel label = new JLabel();
        label.putClientProperty("html.disable", true);
        return label;
    }

    private static void fixWidth(JLabel label, int width) {
        Dimension size = new Dimension(width, HEIGHT);
        label.setPreferredSize(size);
        label.setMinimumSize(size);
        label.setMaximumSize(size);
    }

    static boolean isToggleAt(ObjectRow row, int x) {
        int start = LEFT_PADDING + row.level() * INDENT;
        return row.isCollapsible() && x >= start && x < start + TOGGLE_WIDTH;
    }

    static boolean isActionAt(ObjectRow row, int x, int width) {
        int end = width - RIGHT_PADDING;
        return row.actionIcon() != null && x >= end - ACTION_WIDTH && x < end;
    }

    @Override
    public Component getListCellRendererComponent(
            JList<? extends ObjectRow> list,
            ObjectRow row,
            int index,
            boolean selected,
            boolean hasFocus) {

        boolean focused = list.isFocusOwner();
        Color muted = UIManager.getColor("Label.disabledForeground");
        Color selection = selected
                ? UIManager.getColor(focused ? "List.selectionForeground" : "List.selectionInactiveForeground")
                : null;

        setBackground(selected
                ? UIManager.getColor(focused ? "List.selectionBackground" : "List.selectionInactiveBackground")
                : RowBackgrounds.tinted(0));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UIManager.getColor("Table.gridColor")),
                BorderFactory.createEmptyBorder(0, LEFT_PADDING + row.level() * INDENT, 0, RIGHT_PADDING)));

        toggle.setIcon(!row.isCollapsible()
                ? null
                : row.isCollapsed() ? IconFactory.collapsedArrowIcon() : IconFactory.expandedArrowIcon());

        name.setIcon(row.icon());
        name.setText(row.name());
        name.setFont(row.isNote() ? noteFont : nameFont);
        name.setForeground(selection != null
                ? selection
                : row.isNote() ? muted : UIManager.getColor("Label.foreground"));

        count.setText(row.count());
        count.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, row.count() != null ? 8 : 0));
        count.setForeground(selection != null ? selection : muted);

        text.setText(row.text());
        text.setForeground(selection != null ? selection : muted);

        boolean hovered = list instanceof ObjectRowList l && l.getHoveredIndex() == index;
        action.setIcon(selected || hovered ? row.actionIcon() : null);
        action.setForeground(selection != null ? selection : UIManager.getColor("Label.foreground"));
        return this;
    }
}
