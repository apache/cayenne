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
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.apache.cayenne.dbsync.reverse.filters.FilterDecision;
import org.apache.cayenne.dbsync.reverse.filters.FilterRule;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbMetadata.MetaCatalog;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbMetadata.MetaSchema;
import org.apache.cayenne.project.dbimport.Catalog;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.project.dbimport.FilterContainer;
import org.apache.cayenne.project.dbimport.IncludeTable;
import org.apache.cayenne.project.dbimport.PatternParam;
import org.apache.cayenne.project.dbimport.Schema;
import org.apache.cayenne.project.dbimport.SchemaContainer;

/**
 * The filter rules editor: a section for the rules of all catalogs and schemas, and one for each catalog and schema
 * with rules of its own. The source of truth for the filters, as opposed to the DB preview that only shows what they
 * match.
 */
class ImportFiltersPanel extends JPanel implements Scrollable {

    // a rule being added: the row is shown, but the rule is only added to the model once its pattern is entered
    private record Draft(Object owner, RuleKind kind) {
    }

    private static final RuleKind[] SECTION_KINDS = {
            RuleKind.INCLUDE_TABLE,
            RuleKind.EXCLUDE_TABLE,
            RuleKind.INCLUDE_COLUMN,
            RuleKind.EXCLUDE_COLUMN,
            RuleKind.INCLUDE_PROCEDURE,
            RuleKind.EXCLUDE_PROCEDURE
    };

    private final DbImportTab tab;
    private final Map<PatternParam, FilterRuleRow> rows;

    private DbImport dbImport;
    private Draft draft;
    private FilterRuleRow draftRow;

    // the header of the section added last, while the rows are built
    private JComponent lastHeader;

    // the rule, or the draft, to focus once the rows are rebuilt
    private Object focusTarget;

    ImportFiltersPanel(DbImportTab tab) {
        this.tab = tab;
        this.rows = new IdentityHashMap<>();

        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBackground(UIManager.getColor("List.background"));
    }

    /**
     * Rebuilds the rules editor for the rules of a DbImport.
     */
    void showRules(DbImport dbImport) {
        if (this.dbImport != dbImport) {
            this.draft = null;
        }
        this.dbImport = dbImport;

        removeAll();
        rows.clear();
        draftRow = null;
        lastHeader = null;

        addSection(sectionTitle(), dbImport, 0, false);

        for (Catalog catalog : dbImport.getCatalogs()) {
            addSection("Catalog " + catalog.getName(), catalog, 0, true);
            for (Schema schema : catalog.getSchemas()) {
                addSection("Schema " + schema.getName(), schema, 1, true);
            }
        }

        for (Schema schema : dbImport.getSchemas()) {
            addSection("Schema " + schema.getName(), schema, 0, true);
        }

        add(Box.createVerticalGlue());

        revalidate();
        repaint();
        restoreFocus();
    }

    private String sectionTitle() {
        DbMetadata metadata = tab.getMetadata();
        return metadata != null && !metadata.hasCatalogs() ? "All schemas" : "All catalogs and schemas";
    }

    private void restoreFocus() {
        Object target = focusTarget;
        focusTarget = null;

        FilterRuleRow row = target instanceof Draft ? draftRow : target != null ? rows.get(target) : null;
        if (row != null) {
            // a new row is edited right away, and a rule that was just added or changed stays selected
            SwingUtilities.invokeLater(() -> {
                if (target instanceof Draft) {
                    row.focusPattern();
                } else {
                    row.requestFocusInWindow();
                }
                row.scrollRectToVisible(new Rectangle(row.getSize()));
            });
        }
    }

    private void addSection(String title, FilterContainer container, int indent, boolean removable) {
        JPanel header = new JPanel(new BorderLayout());

        // a header right under another one has no line of its own above, so that the lines don't double
        int count = getComponentCount();
        boolean lineAbove = count > 0 && getComponent(count - 1) != lastHeader;
        Color line = UIManager.getColor("Component.borderColor");
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(lineAbove ? 1 : 0, 0, 1, 0, line),
                BorderFactory.createEmptyBorder(3, 4 + indent * 22, 3, 4)));

        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD));
        if (container instanceof Catalog) {
            titleLabel.setIcon(IconFactory.buildIcon("icon-dbi-catalog.png"));
        } else if (container instanceof Schema) {
            titleLabel.setIcon(IconFactory.buildIcon("icon-dbi-schema.png"));
        }
        header.add(titleLabel, BorderLayout.CENTER);

        // the buttons line up with those of the rule rows, with a gap where the section has no such button
        JPanel buttons = new JPanel();
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.setOpaque(false);
        if (DbImportRules.canSort(container)) {
            JButton sortButton = FilterRuleRow.inlineButton("⇅");
            sortButton.setToolTipText(container instanceof SchemaContainer
                    ? "Sort the rules by pattern and the catalogs and schemas by name, A to Z or Z to A"
                    : "Sort the rules by pattern, A to Z or Z to A");
            sortButton.addActionListener(e -> sortRules(container));
            buttons.add(sortButton);
        } else {
            buttons.add(Box.createHorizontalStrut(FilterRuleRow.BUTTON_WIDTH));
        }

        JButton addButton = FilterRuleRow.inlineButton("+");
        addButton.setToolTipText(container instanceof DbImport
                ? "Add a rule, a schema or a catalog"
                : container instanceof Catalog ? "Add a rule or a schema" : "Add a rule");
        addButton.addActionListener(e -> showAddMenu(addButton, container));
        buttons.add(addButton);
        if (removable) {
            JButton removeButton = FilterRuleRow.inlineButton("×");
            removeButton.setToolTipText("Remove the " + (container instanceof Catalog ? "catalog" : "schema")
                    + " with all its rules");
            removeButton.addActionListener(e -> tab.edit(d -> DbImportRules.removeContainer(d, container)));
            buttons.add(removeButton);
        } else {
            buttons.add(Box.createHorizontalStrut(FilterRuleRow.BUTTON_WIDTH));
        }
        header.add(buttons, BorderLayout.EAST);
        addRow(header);
        lastHeader = header;

        for (RuleKind kind : SECTION_KINDS) {
            for (PatternParam rule : kind.rules(container)) {
                addRuleRow(container, kind, rule, indent);

                if (rule instanceof IncludeTable table) {
                    for (RuleKind nested : new RuleKind[]{RuleKind.INCLUDE_COLUMN, RuleKind.EXCLUDE_COLUMN}) {
                        for (PatternParam nestedRule : nested.rules(table)) {
                            addRuleRow(table, nested, nestedRule, indent + 1);
                        }
                        addDraftRow(table, nested, indent + 1);
                    }
                }
            }
            addDraftRow(container, kind, indent);
        }
    }

    private void addRuleRow(Object owner, RuleKind kind, PatternParam rule, int indent) {
        FilterRuleRow row = new FilterRuleRow(this, owner, kind, rule, indent);
        rows.put(rule, row);
        addRow(row);
    }

    private void addDraftRow(Object owner, RuleKind kind, int indent) {
        if (draft != null && draft.owner() == owner && draft.kind() == kind) {
            draftRow = new FilterRuleRow(this, owner, kind, null, indent);
            addRow(draftRow);
        }
    }

    private void addRow(JComponent row) {
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        add(row);
    }

    private void showAddMenu(JComponent invoker, FilterContainer container) {
        JPopupMenu menu = new JPopupMenu();
        for (RuleKind kind : SECTION_KINDS) {
            JMenuItem item = new JMenuItem((kind.isInclude() ? "Include " : "Exclude ") + kind.noun());
            item.addActionListener(e -> startDraft(container, kind));
            menu.add(item);
        }

        if (container instanceof Catalog catalog) {
            menu.addSeparator();
            JMenuItem addSchema = new JMenuItem("Add schema…");
            addSchema.addActionListener(e -> showAddSchemaMenu(invoker, catalog.getName()));
            menu.add(addSchema);
        } else if (container instanceof DbImport) {
            menu.addSeparator();

            JMenuItem addSchema = new JMenuItem("Add schema…");
            addSchema.setToolTipText(
                    "Add rules for a schema. Once a schema is listed, the ones not listed are ignored");
            addSchema.addActionListener(e -> showAddSchemaMenu(invoker));
            menu.add(addSchema);

            DbMetadata metadata = tab.getMetadata();
            if (metadata == null || metadata.hasCatalogs()) {
                JMenuItem addCatalog = new JMenuItem("Add catalog…");
                addCatalog.setToolTipText(
                        "Add rules for a catalog. Once a catalog is listed, the ones not listed are ignored");
                addCatalog.addActionListener(e -> showAddCatalogMenu(invoker));
                menu.add(addCatalog);
            }
        }

        menu.show(invoker, 0, invoker.getHeight());
    }

    // the catalogs and schemas of the DB that are not listed yet, and an item to type a name
    private void showAddCatalogMenu(JComponent invoker) {
        JPopupMenu menu = new JPopupMenu();

        DbMetadata metadata = tab.getMetadata();
        if (metadata != null) {
            for (MetaCatalog catalog : metadata.catalogs()) {
                if (catalog.name() != null && !DbImportRules.isListed(dbImport, catalog.name(), null)) {
                    JMenuItem item = new JMenuItem(catalog.name());
                    item.addActionListener(e -> addContainer(catalog.name(), null));
                    menu.add(item);
                }
            }
        }

        showOrAskName(menu, invoker, "Catalog name:", name -> addContainer(name, null));
    }

    private void showAddSchemaMenu(JComponent invoker) {
        showAddSchemaMenu(invoker, null);
    }

    // with a catalog, adds a schema of that catalog, otherwise of any catalog of the DB, or a top-level one
    private void showAddSchemaMenu(JComponent invoker, String catalogName) {
        JPopupMenu menu = new JPopupMenu();

        DbMetadata metadata = tab.getMetadata();
        if (metadata != null) {
            for (MetaCatalog catalog : metadata.catalogs()) {
                if (catalogName != null && !catalogName.equals(catalog.name())) {
                    continue;
                }

                for (MetaSchema schema : catalog.schemas()) {
                    if (schema.name() != null && !DbImportRules.isListed(dbImport, schema.catalog(), schema.name())) {
                        String label = catalogName == null && schema.catalog() != null
                                ? schema.catalog() + "." + schema.name()
                                : schema.name();
                        JMenuItem item = new JMenuItem(label);
                        item.addActionListener(e -> addContainer(schema.catalog(), schema.name()));
                        menu.add(item);
                    }
                }
            }
        }

        showOrAskName(menu, invoker, "Schema name:", name -> addContainer(catalogName, name));
    }

    // with no names to pick from, asks for one right away
    private void showOrAskName(JPopupMenu menu, JComponent invoker, String prompt, Consumer<String> action) {
        if (menu.getComponentCount() == 0) {
            askName(prompt, action);
            return;
        }

        menu.addSeparator();
        JMenuItem other = new JMenuItem("Other…");
        other.addActionListener(e -> askName(prompt, action));
        menu.add(other);
        menu.show(invoker, 0, invoker.getHeight());
    }

    private void askName(String prompt, Consumer<String> action) {
        // centered on the Modeler window
        String name = JOptionPane.showInputDialog(SwingUtilities.getWindowAncestor(this), prompt);
        if (name != null && !name.isBlank()) {
            action.accept(name.trim());
        }
    }

    private void addContainer(String catalogName, String schemaName) {
        tab.edit(d -> DbImportRules.container(d, catalogName, schemaName));
    }

    /**
     * Shows a row for a new rule, that is added once its pattern is entered.
     */
    void startDraft(Object owner, RuleKind kind) {
        draft = new Draft(owner, kind);
        focusTarget = draft;
        showRules(dbImport);
        tab.showCounts();
    }

    /**
     * Sorts the rules of a section, or the column rules of an include-table rule, by pattern.
     */
    void sortRules(Object owner) {
        tab.edit(d -> DbImportRules.sort(owner));
    }

    void dropDraft() {
        if (draft != null) {
            draft = null;
            showRules(dbImport);
            tab.showCounts();
        }
    }

    void addRule(Object owner, RuleKind kind, String pattern) {
        draft = null;
        tab.edit(d -> focusTarget = DbImportRules.add(owner, kind, pattern));
    }

    void changePattern(PatternParam rule, String pattern) {
        // the rows stay as they are, so that the focus can move on to another row
        tab.edit(d -> rule.setPattern(pattern), false);
    }

    void showFirstMatch(PatternParam rule) {
        tab.showFirstMatch(rule);
    }

    void flipRule(PatternParam rule) {
        tab.edit(d -> focusTarget = DbImportRules.flip(d, rule));
    }

    void removeRule(PatternParam rule) {
        tab.edit(d -> DbImportRules.remove(d, rule));
    }

    /**
     * Shows the number of DB objects each rule matches.
     */
    void showCounts(RuleCounts counts) {
        for (FilterRuleRow row : rows.values()) {
            if (counts == null) {
                row.showCount(null, "Select a database to see what the rule matches");
            } else if (isColumnRule(row.getKind()) && !counts.columnsLoaded()) {
                row.showCount(null, "Expand the schemas in the preview to count the columns");
            } else {
                row.showCount(counts.matches(row.getRule()), null);
            }
        }
    }

    private static boolean isColumnRule(RuleKind kind) {
        return kind == RuleKind.INCLUDE_COLUMN || kind == RuleKind.EXCLUDE_COLUMN;
    }

    /**
     * Highlights the rules matching a DB object selected in the preview, and the one that decided its fate.
     */
    void highlight(FilterDecision decision) {
        List<PatternParam> matched = new ArrayList<>();
        if (decision != null) {
            for (FilterRule rule : decision.matches()) {
                matched.add(rule.rule());
            }
        }

        PatternParam deciding = decision != null && decision.rule() != null ? decision.rule().rule() : null;
        for (Map.Entry<PatternParam, FilterRuleRow> e : rows.entrySet()) {
            PatternParam rule = e.getKey();
            FilterRuleRow.Highlight highlight = rule == deciding
                    ? FilterRuleRow.Highlight.DECIDING
                    : matched.stream().anyMatch(m -> m == rule)
                    ? FilterRuleRow.Highlight.MATCHED
                    : FilterRuleRow.Highlight.NONE;
            e.getValue().setHighlight(highlight);
        }

        FilterRuleRow decidingRow = deciding != null ? rows.get(deciding) : null;
        if (decidingRow != null) {
            decidingRow.scrollRectToVisible(new Rectangle(decidingRow.getSize()));
        }
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
        return 16;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
        return visibleRect.height - 16;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return false;
    }
}
