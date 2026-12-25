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

package org.apache.cayenne.modeler.toolkit;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.ComponentListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;

import com.formdev.flatlaf.ui.FlatUIUtils;
import com.formdev.flatlaf.util.ColorFunctions;
import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;

/**
 * A small message about a finished operation, shown over the bottom right corner of an "anchor" component without
 * taking the focus. It goes away by itself, unless the mouse is over it, or when closed with its "×" button.
 */
public class Toast extends JPanel {

    static final int MARGIN = 12;

    private static final int DISPLAY_MS = 4000;
    private static final int ARC = 10;

    private final JLayeredPane layeredPane;
    private final JLabel title;
    private final JLabel detail;
    private final JButton closeButton;
    private final Timer hideTimer;
    private final ComponentListener anchorListener;

    private Component anchor;

    public Toast(JLayeredPane layeredPane) {
        this.layeredPane = layeredPane;
        this.title = new JLabel();
        this.detail = new JLabel();
        this.closeButton = GlyphButtons.glyph(GlyphButtons.CLOSE, 20);

        this.hideTimer = new Timer(DISPLAY_MS, e -> close());
        this.hideTimer.setRepeats(false);

        // the anchor changes its size with the window, and also when the dock below it is opened, closed or resized
        this.anchorListener = new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                updateBounds();
            }

            @Override
            public void componentMoved(ComponentEvent e) {
                updateBounds();
            }
        };

        initLayout();
        initBindings();
    }

    private void initLayout() {
        Color green = UIManager.getColor("Actions.Green");

        setOpaque(false);
        setBackground(ColorFunctions.mix(green, UIManager.getColor("List.background"), 0.18f));
        setForeground(green);
        setLayout(new BorderLayout(10, 0));
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 8));

        title.setFont(title.getFont().deriveFont(Font.BOLD));

        // the text may contain the names from the project, that should not be interpreted as HTML
        title.putClientProperty("html.disable", true);
        detail.putClientProperty("html.disable", true);

        JLabel icon = new JLabel(new CheckIcon(green));
        icon.setVerticalAlignment(SwingConstants.TOP);

        JPanel text = new JPanel(new GridLayout(2, 1, 0, 2));
        text.setOpaque(false);
        text.add(title);
        text.add(detail);

        JPanel close = new JPanel(new BorderLayout());
        close.setOpaque(false);
        close.add(closeButton, BorderLayout.NORTH);

        add(icon, BorderLayout.WEST);
        add(text, BorderLayout.CENTER);
        add(close, BorderLayout.EAST);
    }

    private void initBindings() {
        closeButton.addActionListener(e -> close());

        // having a listener also keeps the clicks from getting to the components under the toast
        MouseAdapter hover = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                hideTimer.stop();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                // moving between the toast and its button is not leaving the toast
                Point p = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), Toast.this);
                if (isShowingMessage() && !contains(p)) {
                    hideTimer.restart();
                }
            }
        };
        addMouseListener(hover);
        closeButton.addMouseListener(hover);
    }

    /**
     * Shows a message about a successful operation, replacing the current message, if any.
     */
    public void showSuccess(Component anchor, String title, String detail) {
        close();

        this.title.setText(title);
        this.detail.setText(detail);

        this.anchor = anchor;
        anchor.addComponentListener(anchorListener);
        layeredPane.add(this, JLayeredPane.POPUP_LAYER);
        updateBounds();

        hideTimer.restart();
    }

    public void close() {
        hideTimer.stop();
        if (isShowingMessage()) {
            anchor.removeComponentListener(anchorListener);
            anchor = null;
            layeredPane.remove(this);
            layeredPane.repaint(getBounds());
        }
    }

    boolean isShowingMessage() {
        return anchor != null;
    }

    JButton closeButton() {
        return closeButton;
    }

    private void updateBounds() {
        if (!isShowingMessage()) {
            return;
        }

        Dimension size = getPreferredSize();
        int width = Math.min(size.width, Math.max(0, anchor.getWidth() - 2 * MARGIN));
        Point corner = SwingUtilities.convertPoint(anchor, anchor.getWidth(), anchor.getHeight(), layeredPane);
        setBounds(corner.x - MARGIN - width, corner.y - MARGIN - size.height, width, size.height);
        revalidate();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            FlatUIUtils.setRenderingHints(g2);
            g2.setColor(getForeground());
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), ARC, ARC);
            g2.setColor(getBackground());
            g2.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, ARC - 2, ARC - 2);
        } finally {
            g2.dispose();
        }
    }

    // painted, as the bundled UI font may have no check mark
    private record CheckIcon(Color color) implements Icon {

        private static final int SIZE = 16;

        @Override
        public int getIconWidth() {
            return SIZE;
        }

        @Override
        public int getIconHeight() {
            return SIZE;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                FlatUIUtils.setRenderingHints(g2);
                g2.translate(x, y);
                g2.setColor(color);
                g2.fillOval(0, 0, SIZE, SIZE);

                Path2D check = new Path2D.Float();
                check.moveTo(4.5, 8.5);
                check.lineTo(7, 11);
                check.lineTo(11.5, 5.5);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(check);
            } finally {
                g2.dispose();
            }
        }
    }
}
