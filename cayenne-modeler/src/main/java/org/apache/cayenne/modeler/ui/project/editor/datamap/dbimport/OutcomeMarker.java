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
package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.Icon;

import org.apache.cayenne.dbsync.reverse.filters.FilterDecision.Outcome;

/**
 * The marker of a filter outcome. Exclusion is a deliberate choice, not a problem, so it is not painted as one: a
 * filled green dot is an included object, and the objects left out are outlined, a ring with a "minus" when a rule
 * excluded them, and a plain ring when no rule matched.
 */
record OutcomeMarker(Outcome outcome) implements Icon {

    static final int SIZE = 9;

    static final Color INCLUDED_COLOR = new Color(0x2E9E44);
    static final Color EXCLUDED_COLOR = new Color(0x6E7A8A);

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
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        switch (outcome) {
            case INCLUDED -> {
                g2.setColor(INCLUDED_COLOR);
                g2.fillOval(x, y, SIZE, SIZE);
            }
            case EXCLUDED -> {
                g2.setColor(EXCLUDED_COLOR);
                g2.drawOval(x, y, SIZE - 1, SIZE - 1);
                g2.fillRect(x + 2, y + SIZE / 2, SIZE - 4, 1);
            }
            case IGNORED -> {
                g2.setColor(PreviewTree.ignoredColor());
                g2.drawOval(x, y, SIZE - 1, SIZE - 1);
            }
        }
        g2.dispose();
    }
}
