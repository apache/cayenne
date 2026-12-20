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
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.util.Map;
import java.util.function.Supplier;
import javax.swing.JTree;
import javax.swing.UIManager;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

import org.apache.cayenne.dbsync.reverse.filters.FilterRule;
import org.apache.cayenne.modeler.toolkit.Fonts;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbPreviewPanel.PreviewNode;
import org.apache.cayenne.project.dbimport.Catalog;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.project.dbimport.Schema;

/**
 * The preview tree. Besides the names, paints on the right of each row the rule that decided the outcome of the DB
 * object, if any.
 */
class PreviewTree extends JTree {

    private final Supplier<DbImport> dbImport;

    PreviewTree(DefaultTreeModel model, Supplier<DbImport> dbImport) {
        super(model);
        this.dbImport = dbImport;

        setRootVisible(false);
        setShowsRootHandles(true);
        setEditable(false);
        setCellRenderer(new PreviewRenderer());
    }

    static Color ignoredColor() {
        Color color = UIManager.getColor("Label.disabledForeground");
        return color != null ? color : Color.GRAY;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        Rectangle clip = g.getClipBounds();
        int first = getClosestRowForLocation(0, clip.y);
        int last = getClosestRowForLocation(0, clip.y + clip.height);
        if (first < 0) {
            return;
        }

        Graphics2D g2 = textGraphics(g);
        for (int row = first; row <= last; row++) {
            TreePath path = getPathForRow(row);
            Rectangle bounds = getRowBounds(row);
            PreviewNode node = (PreviewNode) path.getLastPathComponent();
            if (node.decision != null) {
                paintDecidedBy(g2, node, bounds, isRowSelected(row));
            }
        }
        g2.dispose();
    }

    private static Graphics2D textGraphics(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints") instanceof Map<?, ?> hints) {
            g2.addRenderingHints(hints);
        }
        return g2;
    }

    private void paintDecidedBy(Graphics2D g, PreviewNode node, Rectangle row, boolean selected) {
        FilterRule rule = node.decision.rule();
        if (rule == null) {
            return;
        }

        Color foreground = selected ? selectionForeground() : null;
        FontMetrics fm = g.getFontMetrics(getFont());
        int baseline = row.y + (row.height + fm.getAscent() - fm.getDescent()) / 2;
        Rectangle visible = getVisibleRect();
        int right = visible.x + visible.width - 8;

        // the pattern in the outcome color, and a chip with the section of the rule
        Font mono = Fonts.monospacedBeside(this, Font.PLAIN);
        Font small = getFont().deriveFont(getFont().getSize2D() - 1.5f);
        FontMetrics sm = g.getFontMetrics(small);
        String pattern = rule.rule().getPattern();
        String section = section(rule, node);
        int chipWidth = sm.stringWidth(section) + 8;
        int x = right - chipWidth - 6 - g.getFontMetrics(mono).stringWidth(pattern);
        cover(g, x, row, selected);

        g.setFont(mono);
        g.setColor(foreground != null
                ? foreground
                : RuleKind.of(rule.rule()).isInclude() ? OutcomeMarker.INCLUDED_COLOR : OutcomeMarker.EXCLUDED_COLOR);
        g.drawString(pattern, x, baseline);

        int chipX = right - chipWidth;
        int chipHeight = sm.getHeight();
        int chipY = row.y + (row.height - chipHeight) / 2;
        Color chipText = foreground != null ? foreground : ignoredColor();
        g.setColor(new Color(chipText.getRed(), chipText.getGreen(), chipText.getBlue(), 40));
        g.fillRoundRect(chipX, chipY, chipWidth, chipHeight, 6, 6);
        g.setFont(small);
        g.setColor(chipText);
        g.drawString(section, chipX + 4, chipY + sm.getAscent());
    }

    // covers a long name running under the text that starts at x
    private void cover(Graphics2D g, int x, Rectangle row, boolean selected) {
        g.setColor(selected ? selectionBackground() : getBackground());
        g.fillRect(x - 8, row.y, getWidth() - x + 8, row.height);
    }

    private Color selectionForeground() {
        Color color = UIManager.getColor(hasFocus() ? "Tree.selectionForeground" : "Tree.selectionInactiveForeground");
        return color != null ? color : UIManager.getColor("Tree.selectionForeground");
    }

    private Color selectionBackground() {
        Color color = UIManager.getColor(hasFocus() ? "Tree.selectionBackground" : "Tree.selectionInactiveBackground");
        return color != null ? color : UIManager.getColor("Tree.selectionBackground");
    }

    // the section of the filters that a rule is in
    private String section(FilterRule rule, PreviewNode node) {
        if (rule.parent() != null) {
            return "in " + rule.parent().getPattern();
        }

        return switch (rule.container()) {
            case Catalog c -> c.getName();
            case Schema s -> isInCatalog(s) && node.catalog != null ? node.catalog + "." + s.getName() : s.getName();
            default -> node.catalog != null ? "all catalogs" : "all schemas";
        };
    }

    private boolean isInCatalog(Schema schema) {
        for (Catalog catalog : dbImport.get().getCatalogs()) {
            for (Schema s : catalog.getSchemas()) {
                if (s == schema) {
                    return true;
                }
            }
        }
        return false;
    }
}
