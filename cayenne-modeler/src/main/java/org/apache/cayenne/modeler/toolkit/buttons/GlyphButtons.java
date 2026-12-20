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
package org.apache.cayenne.modeler.toolkit.buttons;

import java.awt.Dimension;
import java.awt.Insets;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

/**
 * Flat buttons placed on the rows and section headers of row lists, acting on what they sit on: a glyph, such as
 * "+", "×" or "↕", an icon, such as the "⊘" of {@code TurnOffIcon}, or a short text. The glyphs are characters that
 * the bundled UI font has, as a font loaded by the application falls back to no other font for the characters it
 * lacks.
 */
public final class GlyphButtons {

    /**
     * The width of the glyph buttons, so that they line up in columns across the rows.
     */
    public static final int WIDTH = 22;

    /**
     * The "remove" / "close" glyph, also painted on the close buttons of the closable tabs.
     */
    public static final String CLOSE = "×";

    private GlyphButtons() {
    }

    /**
     * Returns a flat glyph button of the standard width and the given height.
     */
    public static JButton glyph(String glyph, int height) {
        JButton button = flat(new JButton(glyph));
        Dimension size = new Dimension(WIDTH, height);
        button.setPreferredSize(size);
        button.setMinimumSize(size);
        button.setMaximumSize(size);
        return button;
    }

    /**
     * Marks a button that opens a menu with a "▾" after its text: the expanded icon of the trees, as the UI font has no
     * "▾" glyph.
     */
    public static <B extends AbstractButton> B dropDown(B button) {
        button.setIcon(UIManager.getIcon("Tree.expandedIcon"));
        button.setHorizontalTextPosition(SwingConstants.LEADING);
        return button;
    }

    /**
     * Makes a button flat: no border or background, and not focusable, as the row it is on takes the focus.
     */
    public static JButton flat(JButton button) {
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusable(false);
        button.setMargin(new Insets(0, 2, 0, 2));
        return button;
    }
}
