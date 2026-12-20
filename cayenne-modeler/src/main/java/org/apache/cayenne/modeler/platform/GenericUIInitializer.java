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
package org.apache.cayenne.modeler.platform;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.fonts.inter.FlatInterFont;
import com.formdev.flatlaf.fonts.jetbrains_mono.FlatJetBrainsMonoFont;
import com.jgoodies.forms.util.LayoutStyle;
import org.apache.cayenne.modeler.toolkit.RowBackgrounds;
import org.apache.cayenne.modeler.toolkit.icon.TabCloseIcon;

import javax.swing.*;
import java.awt.*;
import java.util.Map;

public class GenericUIInitializer implements UIInitializer {

    @Override
    public void beforeSwingLaunch() {

        // the selection is a light tint of the accent color with dark text, instead of a solid accent with white text,
        // the same whether the component has the focus or not. The accent itself stays available for the row lists,
        // that tint their rows by their own weights
        //
        // the font is a point smaller than the platform's UI font size, as Inter has taller letters than the system
        // fonts (Helvetica Neue, Segoe UI) at the same size. The monospaced font follows the size of the UI font
        FlatLaf.setGlobalExtraDefaults(Map.of(
                "@selectionBackground", "tint(@accentSelectionBackground,70%)",
                "@selectionInactiveBackground", "@selectionBackground",
                RowBackgrounds.ACCENT_KEY, "@accentSelectionBackground",
                "defaultFont", "-1"));
        // the UI and the monospaced fonts are a pair designed to be used together, the same on all platforms
        FlatInterFont.install();
        FlatLaf.setPreferredFontFamily(FlatInterFont.FAMILY);
        FlatJetBrainsMonoFont.install();
        FlatLaf.setPreferredMonospacedFontFamily(FlatJetBrainsMonoFont.FAMILY);
        FlatLightLaf.setup();
        LayoutStyle.setCurrent(FlatLafLayoutStyle.INSTANCE);
        // override some default styles and colors
        overrideUIDefaults();
    }

    protected void overrideUIDefaults() {
        Color darkGrey = new Color(203, 203, 203);

        UIManager.put("CheckBoxMenuItem.selectionBackground", darkGrey);
        UIManager.put("CheckBoxMenuItem.selectionForeground", Color.BLACK);
        UIManager.put("MenuItem.selectionBackground", darkGrey);
        UIManager.put("MenuItem.selectionForeground", Color.BLACK);
        UIManager.put("RadioButtonMenuItem.selectionBackground", darkGrey);
        UIManager.put("RadioButtonMenuItem.selectionForeground", Color.BLACK);
        UIManager.put("ScrollPane.border", BorderFactory.createEmptyBorder());
        UIManager.put("Separator.background", darkGrey);
        UIManager.put("Separator.foreground", darkGrey);
        UIManager.put("Separator.opaque", Boolean.TRUE);
        UIManager.put("SplitPane.background", darkGrey);
        UIManager.put("SplitPane.border", BorderFactory.createEmptyBorder());
        UIManager.put("TabbedPane.closeIcon", new TabCloseIcon());
        UIManager.put("Table.focusCellHighlightBorder", BorderFactory.createEmptyBorder());
        UIManager.put("Table.scrollPaneBorder", BorderFactory.createEmptyBorder());
        UIManager.put("Table.showHorizontalLines", Boolean.TRUE);
        UIManager.put("Table.showVerticalLines", Boolean.TRUE);
        UIManager.put("ToolBar.buttonMargin", new Insets(4, 8, 4, 8));
        UIManager.put("Tree.drawDashedFocusIndicator", Boolean.FALSE);
        UIManager.put("Tree.paintLines", Boolean.FALSE);
    }
}
