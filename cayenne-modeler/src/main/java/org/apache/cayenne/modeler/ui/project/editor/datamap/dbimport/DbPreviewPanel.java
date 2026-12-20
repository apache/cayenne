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

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeWillExpandListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

import org.apache.cayenne.dbsync.reverse.filters.FilterDecision;
import org.apache.cayenne.dbsync.reverse.filters.FilterDecision.Outcome;
import org.apache.cayenne.dbsync.reverse.filters.FilterRule;
import org.apache.cayenne.dbsync.reverse.filters.FiltersConfig;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbMetadata.MetaCatalog;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbMetadata.MetaSchema;
import org.apache.cayenne.project.dbimport.PatternParam;

/**
 * A read-only tree of the DB catalogs, schemas, tables, columns and procedures, showing which of them the filters
 * include, exclude or ignore, and the rule or the reason that decided it. Selecting an object highlights the rules
 * matching it, and its context menu adds rules for it.
 */
class DbPreviewPanel extends JPanel {

    private static final String TREE_CARD = "tree";
    private static final String MESSAGE_CARD = "message";
    private static final String LOADING_CARD = "loading";

    enum Kind {CATALOG, SCHEMA, TABLE, COLUMN, PROCEDURE, LOADING}

    static final class PreviewNode extends DefaultMutableTreeNode {

        final Kind kind;
        final String name;
        final String catalog;
        final MetaSchema schema;
        final String table;
        FilterDecision decision;

        PreviewNode(Kind kind, String name, String catalog, MetaSchema schema, String table) {
            this.kind = kind;
            this.name = name;
            this.catalog = catalog;
            this.schema = schema;
            this.table = table;
        }

        String schemaName() {
            return schema != null ? schema.name() : null;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private final DbImportTab tab;

    private final CardLayout cards;
    private final JPanel cardPanel;
    private final JLabel includedCount;
    private final JLabel excludedCount;
    private final JLabel ignoredCount;
    private final PreviewTree tree;
    private final DefaultTreeModel model;
    private final JLabel messageTitle;
    private final JLabel messageDetail;
    private final JLabel loadingLabel;

    private FiltersConfig config;

    DbPreviewPanel(DbImportTab tab) {
        this.tab = tab;

        this.cards = new CardLayout();
        this.cardPanel = new JPanel(cards);
        this.includedCount = new JLabel(new OutcomeMarker(Outcome.INCLUDED));
        this.excludedCount = new JLabel(new OutcomeMarker(Outcome.EXCLUDED));
        this.ignoredCount = new JLabel(new OutcomeMarker(Outcome.IGNORED));
        this.model = new DefaultTreeModel(new PreviewNode(Kind.CATALOG, "", null, null, null));
        this.tree = new PreviewTree(model, tab::getDbImport);
        this.messageTitle = new JLabel();
        this.messageDetail = new JLabel();
        this.loadingLabel = new JLabel("Loading the database schema…");

        initLayout();
        initBindings();
    }

    private void initLayout() {

        JPanel counts = new JPanel();
        counts.setLayout(new BoxLayout(counts, BoxLayout.X_AXIS));
        counts.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        counts.add(new JLabel("Tables"));
        addCount(counts, includedCount);
        addCount(counts, excludedCount);
        addCount(counts, ignoredCount);

        JPanel treeCard = new JPanel(new BorderLayout());
        treeCard.add(new JScrollPane(tree), BorderLayout.CENTER);
        treeCard.add(counts, BorderLayout.SOUTH);

        JPanel message = new JPanel();
        message.setLayout(new BoxLayout(message, BoxLayout.Y_AXIS));
        messageTitle.setFont(messageTitle.getFont().deriveFont(Font.BOLD));
        messageDetail.setForeground(PreviewTree.ignoredColor());
        message.add(messageTitle);
        message.add(Box.createVerticalStrut(6));
        message.add(messageDetail);
        JPanel messageCard = new JPanel(new GridBagLayout());
        messageCard.add(message);

        JPanel loading = new JPanel();
        loading.setLayout(new BoxLayout(loading, BoxLayout.Y_AXIS));
        JProgressBar progress = new JProgressBar();
        progress.setIndeterminate(true);
        loadingLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        progress.setAlignmentX(Component.CENTER_ALIGNMENT);
        loading.add(loadingLabel);
        loading.add(Box.createVerticalStrut(8));
        loading.add(progress);
        JPanel loadingCard = new JPanel(new GridBagLayout());
        loadingCard.add(loading);

        cardPanel.add(treeCard, TREE_CARD);
        cardPanel.add(messageCard, MESSAGE_CARD);
        cardPanel.add(loadingCard, LOADING_CARD);

        setLayout(new BorderLayout());
        add(cardPanel, BorderLayout.CENTER);
    }

    private static void addCount(JPanel counts, JLabel count) {
        count.setIconTextGap(4);
        counts.add(Box.createHorizontalStrut(12));
        counts.add(count);
    }

    private void initBindings() {

        tree.addTreeSelectionListener(e -> {
            PreviewNode node = selectedNode();
            tab.previewSelected(node != null ? node.decision : null);
        });

        tree.addTreeWillExpandListener(new TreeWillExpandListener() {
            @Override
            public void treeWillExpand(TreeExpansionEvent event) {
                PreviewNode node = (PreviewNode) event.getPath().getLastPathComponent();
                if ((node.kind == Kind.SCHEMA || node.kind == Kind.TABLE)
                        && node.schema != null
                        && !node.schema.columnsLoaded()) {
                    tab.loadColumns(node.schema);
                }
            }

            @Override
            public void treeWillCollapse(TreeExpansionEvent event) {
            }
        });

        tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                showMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                showMenu(e);
            }
        });
    }

    private PreviewNode selectedNode() {
        TreePath path = tree.getSelectionPath();
        return path != null ? (PreviewNode) path.getLastPathComponent() : null;
    }

    void showNoDatabase() {
        showMessage("No database selected", "Select one to run the import and to preview what the filters match.");
    }

    private void showMessage(String title, String detail) {
        messageTitle.setText(title);

        // wrapped at a fixed width, as a JLabel doesn't wrap on its own
        messageDetail.setText(detail != null
                ? "<html><div style='width:260px'>" + escape(detail) + "</div></html>"
                : "");
        cards.show(cardPanel, MESSAGE_CARD);
    }

    void showLoading() {
        cards.show(cardPanel, LOADING_CARD);
    }

    void showError(String message) {
        showMessage("Can't load the database schema", message);
    }

    /**
     * Shows the catalogs, schemas, tables and procedures of a DB.
     */
    void showMetadata(DbMetadata metadata) {
        PreviewNode root = new PreviewNode(Kind.CATALOG, "", null, null, null);

        for (MetaCatalog catalog : metadata.catalogs()) {
            PreviewNode catalogNode = root;
            if (catalog.name() != null) {
                catalogNode = new PreviewNode(Kind.CATALOG, catalog.name(), catalog.name(), null, null);
                root.add(catalogNode);
            }

            for (MetaSchema schema : catalog.schemas()) {
                PreviewNode schemaNode = catalogNode;
                if (schema.name() != null) {
                    schemaNode = new PreviewNode(Kind.SCHEMA, schema.name(), schema.catalog(), schema, null);
                    catalogNode.add(schemaNode);
                }

                for (String table : schema.tables()) {
                    PreviewNode tableNode = new PreviewNode(Kind.TABLE, table, schema.catalog(), schema, table);
                    addColumns(tableNode);
                    schemaNode.add(tableNode);
                }

                for (String procedure : schema.procedures()) {
                    schemaNode.add(new PreviewNode(Kind.PROCEDURE, procedure, schema.catalog(), schema, null));
                }
            }
        }

        model.setRoot(root);
        decide(root);

        // a DB with a single catalog or schema shows its content right away
        if (root.getChildCount() == 1) {
            tree.expandPath(new TreePath(((PreviewNode) root.getChildAt(0)).getPath()));
        }

        cards.show(cardPanel, TREE_CARD);
    }

    private static void addColumns(PreviewNode tableNode) {
        MetaSchema schema = tableNode.schema;
        if (!schema.columnsLoaded()) {
            tableNode.add(new PreviewNode(Kind.LOADING, "Loading…", tableNode.catalog, schema, null));
            return;
        }

        for (String column : schema.columns(tableNode.table)) {
            tableNode.add(new PreviewNode(Kind.COLUMN, column, tableNode.catalog, schema, tableNode.table));
        }
    }

    /**
     * Shows the columns of a schema, once loaded.
     */
    void showColumns(MetaSchema schema) {
        for (PreviewNode tableNode : tableNodes(schema)) {
            TreePath path = new TreePath(tableNode.getPath());
            boolean expanded = tree.isExpanded(path);

            tableNode.removeAllChildren();
            addColumns(tableNode);

            // the tree must know of the new children before decide(..) reports them as changed
            model.nodeStructureChanged(tableNode);
            decide(tableNode);

            if (expanded) {
                tree.expandPath(path);
            }
        }
    }

    private List<PreviewNode> tableNodes(MetaSchema schema) {
        List<PreviewNode> nodes = new ArrayList<>();
        Enumeration<?> e = ((PreviewNode) model.getRoot()).depthFirstEnumeration();
        while (e.hasMoreElements()) {
            PreviewNode node = (PreviewNode) e.nextElement();
            if (node.kind == Kind.TABLE && node.schema == schema) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    /**
     * Shows what the filters decide for each DB object, and the table counts.
     */
    void showDecisions(FiltersConfig config, RuleCounts counts) {
        this.config = config;
        decide((PreviewNode) model.getRoot());

        includedCount.setText(counts.included() + " included");
        excludedCount.setText(counts.excluded() + " excluded");
        ignoredCount.setText(counts.ignored() + " ignored");

        PreviewNode selected = selectedNode();
        tab.previewSelected(selected != null ? selected.decision : null);
    }

    /**
     * Selects the first DB object that a rule matches and scrolls to it, in the order of the tree. As in the rule
     * counts, only the columns of the included tables count.
     */
    void selectFirstMatch(PatternParam rule) {
        Enumeration<?> e = ((PreviewNode) model.getRoot()).preorderEnumeration();
        while (e.hasMoreElements()) {
            PreviewNode node = (PreviewNode) e.nextElement();
            if (node.decision != null && isCounted(node) && matches(node.decision, rule)) {
                TreePath path = new TreePath(node.getPath());
                tree.setSelectionPath(path);
                tree.scrollPathToVisible(path);
                tree.requestFocusInWindow();
                return;
            }
        }
    }

    private static boolean isCounted(PreviewNode node) {
        return node.kind != Kind.COLUMN
                || ((PreviewNode) node.getParent()).decision.outcome() == FilterDecision.Outcome.INCLUDED;
    }

    private static boolean matches(FilterDecision decision, PatternParam rule) {
        for (FilterRule match : decision.matches()) {
            if (match.rule() == rule) {
                return true;
            }
        }
        return false;
    }

    private void decide(PreviewNode subtree) {
        if (config == null) {
            return;
        }

        Enumeration<?> e = subtree.depthFirstEnumeration();
        while (e.hasMoreElements()) {
            PreviewNode node = (PreviewNode) e.nextElement();
            node.decision = switch (node.kind) {
                case CATALOG -> node.catalog != null ? config.decideCatalog(node.catalog) : null;
                case SCHEMA -> config.decideSchema(node.catalog, node.schemaName());
                case TABLE -> config.decideTable(node.catalog, node.schemaName(), node.table);
                case COLUMN -> config.decideColumn(node.catalog, node.schemaName(), node.table, node.name);
                case PROCEDURE -> config.decideProcedure(node.catalog, node.schemaName(), node.name);
                case LOADING -> null;
            };

            // the decided-by text changes the row width
            if (node != model.getRoot()) {
                model.nodeChanged(node);
            }
        }
    }

    private void showMenu(MouseEvent e) {
        if (!e.isPopupTrigger()) {
            return;
        }

        TreePath path = tree.getPathForLocation(e.getX(), e.getY());
        if (path == null) {
            return;
        }

        tree.setSelectionPath(path);
        PreviewNode node = (PreviewNode) path.getLastPathComponent();

        RuleKind include = switch (node.kind) {
            case TABLE -> RuleKind.INCLUDE_TABLE;
            case COLUMN -> RuleKind.INCLUDE_COLUMN;
            case PROCEDURE -> RuleKind.INCLUDE_PROCEDURE;
            default -> null;
        };

        if (include == null) {
            return;
        }

        JPopupMenu menu = new JPopupMenu();
        for (RuleKind kind : new RuleKind[]{include, include.opposite()}) {
            String noun = kind.noun().substring(0, kind.noun().length() - 1);
            JMenuItem item = new JMenuItem((kind.isInclude() ? "Include " : "Exclude ") + noun + " " + node.name);
            item.addActionListener(event -> tab.addRuleFor(node, kind, columnOwner(node)));
            menu.add(item);
        }
        menu.show(tree, e.getX(), e.getY());
    }

    // a column rule goes into the include-table rule that takes the column's table, if there is one
    private PatternParam columnOwner(PreviewNode node) {
        if (node.kind != Kind.COLUMN || config == null) {
            return null;
        }

        FilterRule rule = config.decideTable(node.catalog, node.schemaName(), node.table).rule();
        return rule != null && RuleKind.of(rule.rule()) == RuleKind.INCLUDE_TABLE ? rule.rule() : null;
    }

    private static String escape(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
