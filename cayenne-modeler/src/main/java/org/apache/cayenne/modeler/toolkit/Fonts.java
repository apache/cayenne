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

import java.awt.Font;
import javax.swing.JComponent;
import javax.swing.UIManager;

/**
 * The fonts of the Modeler beyond the default UI font.
 */
public final class Fonts {

    private Fonts() {
    }

    /**
     * Returns the font for anything the user would type in code or XML: names, Java classes, DB paths, queries. Its
     * family is set by the look and feel, see {@code FlatLaf.setPreferredMonospacedFontFamily(..)}.
     */
    public static Font monospaced(int style, float size) {
        Font font = UIManager.getFont("monospaced.font");
        return font != null ? font.deriveFont(style, size) : new Font(Font.MONOSPACED, style, Math.round(size));
    }

    /**
     * Returns the monospaced font for code set among the text of a component in the UI font, half a point smaller. At
     * the same size, the two fonts have the same letter heights, but the monospaced letters are wider and look larger.
     */
    public static Font monospacedBeside(JComponent component, int style) {
        return monospaced(style, component.getFont().getSize2D() - 0.5f);
    }
}
