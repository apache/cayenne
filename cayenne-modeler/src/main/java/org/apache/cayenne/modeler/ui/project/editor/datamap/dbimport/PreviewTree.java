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
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.Map;
import java.util.function.Supplier;
import java.util.prefs.Preferences;
import javax.swing.BorderFactory;
import javax.swing.JTree;
import javax.swing.UIManager;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.TableColumnModelEvent;
import javax.swing.event.TableColumnModelListener;
import javax.swing.table.DefaultTableColumnModel;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

import org.apache.cayenne.dbsync.reverse.filters.FilterDecision;
import org.apache.cayenne.dbsync.reverse.filters.FilterDecision.Outcome;
import org.apache.cayenne.dbsync.reverse.filters.FilterRule;
import org.apache.cayenne.modeler.toolkit.table.SortButtonRenderer;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbPreviewPanel.Kind;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbPreviewPanel.PreviewNode;
import org.apache.cayenne.project.dbimport.Catalog;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.project.dbimport.Schema;

/**
 * The preview tree. Besides the names, paints the outcome dot of each DB object in a gutter on the left, and in a
 * "Decided by" column the rule or the reason that decided the outcome.
 */
class PreviewTree extends JTree {

    static final Color INCLUDED_COLOR = new Color(0x2E9E44);
    static final Color EXCLUDED_COLOR = new Color(0xD04437);

    private static final int GUTTER = 18;
    private static final int DOT = 7;

    // the same key as CMTablePrefs uses for table column widths
    private static final String NAME_WIDTH_KEY = "colWidth0";

    private final Supplier<DbImport> dbImport;
    private final TableColumnModel columns;
    private final Preferences prefs;
    private boolean columnsSized;

    // the last width stored, as Swing fires width events in floods while a column is dragged
    private int storedWidth;

    PreviewTree(DefaultTreeModel model, Supplier<DbImport> dbImport, Preferences prefs) {
        super(model);
        this.dbImport = dbImport;
        this.prefs = prefs;
        this.columns = new DefaultTableColumnModel();

        TableColumn name = new TableColumn(0);
        name.setHeaderValue("Name");
        name.setMinWidth(GUTTER + 60);
        columns.addColumn(name);
        TableColumn decidedBy = new TableColumn(1);
        decidedBy.setHeaderValue("Decided by");
        columns.addColumn(decidedBy);

        columns.addColumnModelListener(new TableColumnModelListener() {
            @Override
            public void columnMarginChanged(ChangeEvent e) {
                fitColumns();
                storeNameWidth();
                repaint();
            }

            @Override
            public void columnAdded(TableColumnModelEvent e) {
            }

            @Override
            public void columnRemoved(TableColumnModelEvent e) {
            }

            @Override
            public void columnMoved(TableColumnModelEvent e) {
            }

            @Override
            public void columnSelectionChanged(ListSelectionEvent e) {
            }
        });
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                fitColumns();
            }
        });

        setRootVisible(false);
        setShowsRootHandles(true);
        setEditable(false);
        setCellRenderer(new PreviewRenderer());
        setBorder(BorderFactory.createEmptyBorder(0, GUTTER, 0, 0));
    }

    static Color ignoredColor() {
        Color color = UIManager.getColor("Label.disabledForeground");
        return color != null ? color : Color.GRAY;
    }

    // where the "Decided by" column starts
    int columnX() {
        return columns.getColumn(0).getWidth();
    }

    /**
     * The header of the tree columns, to be shown as the column header of the tree scroll pane. Dragging the column
     * divider moves the "Decided by" column.
     */
    JTableHeader createHeader() {
        JTableHeader header = new JTableHeader(columns);

        // the header renderer of the entity tables
        SortButtonRenderer renderer = new SortButtonRenderer();
        renderer.setSortingEnabled(false);
        header.setDefaultRenderer(renderer);
        header.setBackground(getBackground());

        header.setReorderingAllowed(false);
        header.setResizingAllowed(true);
        return header;
    }

    // the "Decided by" column takes the width left of the tree, and starts at a bit past the middle until resized
    private void fitColumns() {
        int width = getWidth();
        if (width <= 0) {
            return;
        }

        TableColumn name = columns.getColumn(0);
        if (!columnsSized) {
            storedWidth = prefs.getInt(NAME_WIDTH_KEY, Math.max(220, width * 11 / 20));
            columnsSized = true;
            name.setWidth(storedWidth);
        }

        // a column set to the width it has fires no event, so the column listener calling this again ends here
        columns.getColumn(1).setWidth(Math.max(0, width - name.getWidth()));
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
                paintDot(g2, node.decision.outcome(), bounds);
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

    private void paintDot(Graphics2D g, Outcome outcome, Rectangle row) {
        int x = (GUTTER - DOT) / 2;
        int y = row.y + (row.height - DOT) / 2;
        switch (outcome) {
            case INCLUDED -> {
                g.setColor(INCLUDED_COLOR);
                g.fillOval(x, y, DOT, DOT);
            }
            case EXCLUDED -> {
                g.setColor(EXCLUDED_COLOR);
                g.fillOval(x, y, DOT, DOT);
            }
            case IGNORED -> {
                g.setColor(ignoredColor());
                g.drawOval(x, y, DOT - 1, DOT - 1);
            }
        }
    }

    private void paintDecidedBy(Graphics2D g, PreviewNode node, Rectangle row, boolean selected) {
        int x = columnX();

        // covers a name running into the column
        g.setColor(selected ? selectionBackground() : getBackground());
        g.fillRect(x - 8, row.y, getWidth() - x + 8, row.height);

        Color foreground = selected ? UIManager.getColor("Tree.selectionForeground") : null;
        FontMetrics fm = g.getFontMetrics(getFont());
        int baseline = row.y + (row.height + fm.getAscent() - fm.getDescent()) / 2;

        FilterDecision decision = node.decision;
        FilterRule rule = decision.rule();
        if (rule == null) {
            g.setFont(getFont());
            g.setColor(foreground != null ? foreground : ignoredColor());
            g.drawString(reason(node), x, baseline);
            return;
        }

        // the pattern in the outcome color, and a chip with the section of the rule
        Font mono = new Font(Font.MONOSPACED, Font.PLAIN, getFont().getSize());
        g.setFont(mono);
        g.setColor(foreground != null
                ? foreground
                : RuleKind.of(rule.rule()).isInclude() ? INCLUDED_COLOR : EXCLUDED_COLOR);
        String pattern = rule.rule().getPattern();
        g.drawString(pattern, x, baseline);
        x += g.getFontMetrics().stringWidth(pattern) + 6;

        Font small = getFont().deriveFont(getFont().getSize2D() - 1.5f);
        FontMetrics sm = g.getFontMetrics(small);
        String section = section(rule, node);
        int chipWidth = sm.stringWidth(section) + 8;
        int chipHeight = sm.getHeight();
        int chipY = row.y + (row.height - chipHeight) / 2;

        Color chipText = foreground != null ? foreground : ignoredColor();
        g.setColor(new Color(chipText.getRed(), chipText.getGreen(), chipText.getBlue(), 40));
        g.fillRoundRect(x, chipY, chipWidth, chipHeight, 6, 6);
        g.setFont(small);
        g.setColor(chipText);
        g.drawString(section, x + 4, chipY + sm.getAscent());
    }

    private Color selectionBackground() {
        Color color = UIManager.getColor(hasFocus() ? "Tree.selectionBackground" : "Tree.selectionInactiveBackground");
        return color != null ? color : UIManager.getColor("Tree.selectionBackground");
    }

    private void storeNameWidth() {
        int width = columns.getColumn(0).getWidth();
        if (columnsSized && width != storedWidth) {
            prefs.putInt(NAME_WIDTH_KEY, width);
            storedWidth = width;
        }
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

    // the reason for a decision with no rule
    private static String reason(PreviewNode node) {
        return switch (node.decision.reason()) {
            case RULE, LISTED -> "listed";
            case DEFAULT -> switch (node.kind) {
                case TABLE -> "default: no table includes";
                case COLUMN -> "via table " + node.table;
                case PROCEDURE -> "default: no procedure includes";
                default -> node.kind == Kind.CATALOG ? "all catalogs" : "all schemas";
            };
            case CATALOG_NOT_LISTED -> "catalog not listed";
            case SCHEMA_NOT_LISTED -> "schema not listed";
            case NO_INCLUDE_MATCHED -> "no include matches";
            case PROCEDURES_ONLY -> "only procedures included";
            case TABLE_NOT_INCLUDED -> "table not included";
        };
    }
}
