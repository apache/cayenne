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

import java.awt.Component;
import java.awt.Graphics;
import javax.swing.Icon;

/**
 * Two icons side by side, centered vertically, such as a status marker followed by the icon of an object. Either of
 * them may be null.
 */
public record CompositeIcon(Icon first, Icon second) implements Icon {

    private static final int GAP = 5;

    @Override
    public int getIconWidth() {
        return width(first) + (first != null && second != null ? GAP : 0) + width(second);
    }

    @Override
    public int getIconHeight() {
        return Math.max(first != null ? first.getIconHeight() : 0, second != null ? second.getIconHeight() : 0);
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        int height = getIconHeight();
        if (first != null) {
            first.paintIcon(c, g, x, y + (height - first.getIconHeight()) / 2);
        }
        if (second != null) {
            int secondX = x + width(first) + (first != null ? GAP : 0);
            second.paintIcon(c, g, secondX, y + (height - second.getIconHeight()) / 2);
        }
    }

    private static int width(Icon icon) {
        return icon != null ? icon.getIconWidth() : 0;
    }
}
