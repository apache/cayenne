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

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.Icon;
import javax.swing.JTree;
import javax.swing.tree.DefaultTreeCellRenderer;

import org.apache.cayenne.dbsync.reverse.filters.FilterDecision.Outcome;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbPreviewPanel.Kind;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbPreviewPanel.PreviewNode;

/**
 * Renders the outcome dot, the icon and the name of a DB object in the preview. The "decided by" column is painted by
 * {@link PreviewTree}.
 */
class PreviewRenderer extends DefaultTreeCellRenderer {

    private static final Icon CATALOG_ICON = IconFactory.buildIcon("icon-dbi-catalog.png");
    private static final Icon SCHEMA_ICON = IconFactory.buildIcon("icon-dbi-schema.png");
    private static final Icon TABLE_ICON = IconFactory.buildIcon("icon-dbentity.png");
    private static final Icon COLUMN_ICON = IconFactory.buildIcon("icon-dbi-column.png");
    private static final Icon PROCEDURE_ICON = IconFactory.buildIcon("icon-stored-procedure.png");

    @Override
    public Component getTreeCellRendererComponent(
            JTree tree,
            Object value,
            boolean selected,
            boolean expanded,
            boolean leaf,
            int row,
            boolean hasFocus) {

        super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, hasFocus);
        PreviewNode node = (PreviewNode) value;
        Icon icon = icon(node.kind);
        setIcon(node.decision != null ? new OutcomeIcon(node.decision.outcome(), icon) : icon);
        return this;
    }

    private static Icon icon(Kind kind) {
        return switch (kind) {
            case CATALOG -> CATALOG_ICON;
            case SCHEMA -> SCHEMA_ICON;
            case TABLE -> TABLE_ICON;
            case COLUMN -> COLUMN_ICON;
            case PROCEDURE -> PROCEDURE_ICON;
            case LOADING -> null;
        };
    }

    /**
     * The outcome dot of a DB object, followed by its icon.
     */
    private record OutcomeIcon(Outcome outcome, Icon icon) implements Icon {

        private static final int DOT = 7;
        private static final int GAP = 5;

        @Override
        public int getIconWidth() {
            return DOT + GAP + (icon != null ? icon.getIconWidth() : 0);
        }

        @Override
        public int getIconHeight() {
            return Math.max(DOT, icon != null ? icon.getIconHeight() : 0);
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int dotY = y + (getIconHeight() - DOT) / 2;
            switch (outcome) {
                case INCLUDED -> {
                    g2.setColor(PreviewTree.INCLUDED_COLOR);
                    g2.fillOval(x, dotY, DOT, DOT);
                }
                case EXCLUDED -> {
                    g2.setColor(PreviewTree.EXCLUDED_COLOR);
                    g2.fillOval(x, dotY, DOT, DOT);
                }
                case IGNORED -> {
                    g2.setColor(PreviewTree.ignoredColor());
                    g2.drawOval(x, dotY, DOT - 1, DOT - 1);
                }
            }
            g2.dispose();

            if (icon != null) {
                icon.paintIcon(c, g, x + DOT + GAP, y + (getIconHeight() - icon.getIconHeight()) / 2);
            }
        }
    }
}
