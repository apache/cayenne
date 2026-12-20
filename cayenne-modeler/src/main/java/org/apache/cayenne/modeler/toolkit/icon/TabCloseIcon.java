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
package org.apache.cayenne.modeler.toolkit.icon;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.Icon;
import javax.swing.UIManager;

import com.formdev.flatlaf.ui.FlatButtonUI;
import com.formdev.flatlaf.ui.FlatUIUtils;
import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;

/**
 * The close button of closable tabs, installed as the "TabbedPane.closeIcon" default. It paints the
 * {@link GlyphButtons#CLOSE} glyph in the button font, the same as the "×" glyph buttons, instead of the larger cross
 * that FlatLaf draws. The hover and pressed backgrounds and colors are those of FlatLaf.
 */
public class TabCloseIcon implements Icon {

    private static final int SIZE = 16;
    private static final int ARC = 4;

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

            Color bg = FlatButtonUI.buttonStateColor(c,
                    UIManager.getColor("TabbedPane.closeBackground"),
                    null,
                    null,
                    UIManager.getColor("TabbedPane.closeHoverBackground"),
                    UIManager.getColor("TabbedPane.closePressedBackground"));
            if (bg != null) {
                g2.setColor(FlatUIUtils.deriveColor(bg, c.getBackground()));
                g2.fillRoundRect(x, y, SIZE, SIZE, ARC, ARC);
            }

            Color fg = FlatButtonUI.buttonStateColor(c,
                    UIManager.getColor("TabbedPane.closeForeground"),
                    null,
                    null,
                    UIManager.getColor("TabbedPane.closeHoverForeground"),
                    UIManager.getColor("TabbedPane.closePressedForeground"));
            g2.setColor(FlatUIUtils.deriveColor(fg, c.getForeground()));

            Font font = UIManager.getFont("Button.font");
            g2.setFont(font);
            FontMetrics fm = g2.getFontMetrics();
            int gx = x + (SIZE - fm.stringWidth(GlyphButtons.CLOSE)) / 2;
            int gy = y + (SIZE - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(GlyphButtons.CLOSE, gx, gy);
        } finally {
            g2.dispose();
        }
    }
}
