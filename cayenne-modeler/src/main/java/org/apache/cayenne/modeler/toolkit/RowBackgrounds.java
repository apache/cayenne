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

import java.awt.Color;
import javax.swing.UIManager;

/**
 * The backgrounds of the rows of row lists: the list background, tinted toward the accent color to highlight a
 * row.
 */
public final class RowBackgrounds {

    /**
     * The UIManager key of the accent color, that the selection color is a light tint of.
     */
    public static final String ACCENT_KEY = "Modeler.accentColor";

    private RowBackgrounds() {
    }

    /**
     * Returns the list background tinted toward the accent color by the weight, from 0 (none) to 1 (the accent
     * color).
     */
    public static Color tinted(double weight) {
        Color base = UIManager.getColor("List.background");
        Color accent = UIManager.getColor(ACCENT_KEY);
        if (weight <= 0 || base == null || accent == null) {
            return base;
        }

        return new Color(
                (int) (base.getRed() * (1 - weight) + accent.getRed() * weight),
                (int) (base.getGreen() * (1 - weight) + accent.getGreen() * weight),
                (int) (base.getBlue() * (1 - weight) + accent.getBlue() * weight));
    }
}
