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

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.apache.cayenne.modeler.project.validation.ValidationState;
import org.apache.cayenne.modeler.toolkit.RowBackgrounds;
import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;
import org.apache.cayenne.projecttools.validation.Inspection;
import org.apache.cayenne.validation.ValidationFailure;

/**
 * A row of the Problems panel: a group header or a problem. A click on a row highlights it and activates it, that is
 * toggles a group or goes to a problem. The keyboard does the same through the panel.
 */
abstract class ProblemsRow extends JPanel {

    static final int HEIGHT = 24;
    private static final int INDENT = 18;

    private static final String OWN_FOREGROUND = "ProblemsRow.ownForeground";
    private static final String TURN_OFF = "⊘";
    private static final int MESSAGE_GAP = 10;

    private final ProblemsPanel panel;
    private final int indent;
    private boolean highlighted;

    // the message of the problem on the row and the glyph that turns off its inspection, if there's a problem
    private JLabel messageLabel;
    private JButton turnOffButton;
    private boolean hovered;

    ProblemsRow(ProblemsPanel panel, int level) {
        this.panel = panel;
        this.indent = level * INDENT;

        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UIManager.getColor("Table.gridColor")),
                BorderFactory.createEmptyBorder(0, 8 + level * INDENT, 0, 4)));
        setOpaque(true);
        setPreferredSize(new Dimension(0, HEIGHT));
        setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));
        setBackground(RowBackgrounds.tinted(0));

        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                panel.highlight(ProblemsRow.this);
                activate();
            }
        });
    }

    /**
     * Returns the key that identifies the row across the rebuilds of the panel.
     */
    abstract Object key();

    /**
     * Goes to the object of a group, or to a problem.
     */
    abstract void activate();

    ProblemsPanel panel() {
        return panel;
    }

    /**
     * Returns the cell before the message that lines up in a column with the same cell of the other rows, or null
     * for a row with no message.
     */
    JComponent memberCell() {
        return null;
    }

    /**
     * Returns the name shown in the member cell, to show in full in the tooltip when the cell cuts it.
     */
    String memberName() {
        return null;
    }

    /**
     * Returns the width that the message and the glyph after the member cell need, or 0 for a row with no message.
     */
    int messageWidth() {
        return messageLabel != null
                ? MESSAGE_GAP + messageLabel.getPreferredSize().width + turnOffButton.getPreferredSize().width
                : 0;
    }

    /**
     * Shows the full member name with the message in the tooltip, when the member cell is too narrow for the name.
     */
    void setMemberCut(boolean cut) {
        if (messageLabel != null) {
            setToolTipText(cut && memberName() != null
                    ? memberName() + ": " + messageLabel.getText()
                    : messageLabel.getText());
        }
    }

    /**
     * Adds the message of a problem, taking the remaining width, and the "⊘" glyph, shown on hover and on the
     * highlighted row, that turns off the inspection that found the problem.
     */
    void addMessage(ValidationFailure failure) {

        // the tooltip is on the row, as a label with a tooltip would take the clicks that the row needs
        setToolTipText(failure.getDescription());

        messageLabel = new JLabel(failure.getDescription());
        // cut at the end when it doesn't fit
        messageLabel.setMinimumSize(new Dimension(0, HEIGHT));
        messageLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));

        turnOffButton = GlyphButtons.glyph("", HEIGHT);
        Inspection inspection = ValidationState.inspectionOf(failure);
        if (inspection != null) {
            turnOffButton.setToolTipText("Turn off \"" + inspection.readableName() + "\"");
            turnOffButton.addActionListener(e -> panel.turnOff(inspection));
        } else {
            turnOffButton.setEnabled(false);
        }

        // the glyph is shown while the mouse is over the row, the glyph button included
        MouseAdapter hover = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                setHovered(true);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                setHovered(contains(SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), ProblemsRow.this)));
            }
        };
        addMouseListener(hover);
        turnOffButton.addMouseListener(hover);

        add(Box.createHorizontalStrut(MESSAGE_GAP));
        add(messageLabel);
        add(turnOffButton);
    }

    private void setHovered(boolean hovered) {
        if (this.hovered != hovered) {
            this.hovered = hovered;
            showGlyph();
        }
    }

    private void showGlyph() {
        if (turnOffButton != null) {
            boolean shown = turnOffButton.isEnabled() && (hovered || highlighted);
            turnOffButton.setText(shown ? TURN_OFF : "");
        }
    }

    /**
     * Returns how far the content of the row is indented for its level.
     */
    int indent() {
        return indent;
    }

    boolean isHighlighted() {
        return highlighted;
    }

    void setHighlighted(boolean highlighted) {
        if (this.highlighted != highlighted) {
            this.highlighted = highlighted;
            updateColors();
            showGlyph();
        }
    }

    /**
     * Colors the row as a list selection when it is highlighted: the selection colors while the list has the focus, the
     * inactive selection colors when it doesn't. Called again when the list gains or loses the focus.
     */
    void updateColors() {
        boolean focused = panel.listHasFocus();
        setBackground(highlighted
                ? UIManager.getColor(focused ? "List.selectionBackground" : "List.selectionInactiveBackground")
                : RowBackgrounds.tinted(0));

        Color selectionForeground = highlighted
                ? UIManager.getColor(focused ? "List.selectionForeground" : "List.selectionInactiveForeground")
                : null;
        updateForeground(this, selectionForeground);
        repaint();
    }

    private static void updateForeground(Container container, Color selectionForeground) {
        for (Component child : container.getComponents()) {
            if (child instanceof JPanel panel) {
                updateForeground(panel, selectionForeground);
            } else if (child instanceof JComponent c) {

                // the child's own color, to go back to when the row is no longer highlighted
                Color own = (Color) c.getClientProperty(OWN_FOREGROUND);
                if (own == null) {
                    own = c.getForeground();
                    c.putClientProperty(OWN_FOREGROUND, own);
                }
                c.setForeground(selectionForeground != null ? selectionForeground : own);
            }
        }
    }

    static void fixSize(JComponent component, int width) {
        Dimension size = new Dimension(width, HEIGHT);
        component.setPreferredSize(size);
        component.setMinimumSize(size);
        component.setMaximumSize(size);
    }

    static Font monospaced(JComponent component, int style) {
        return new Font(Font.MONOSPACED, style, component.getFont().getSize());
    }
}
