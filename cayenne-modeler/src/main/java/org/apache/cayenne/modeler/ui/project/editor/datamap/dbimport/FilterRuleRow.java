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
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.formdev.flatlaf.FlatClientProperties;
import org.apache.cayenne.project.dbimport.IncludeTable;
import org.apache.cayenne.project.dbimport.PatternParam;

/**
 * A filter rule in the rules editor: the rule kind, that is a menu to turn an include into an exclude and back, the
 * pattern, the number of DB objects it matches, and the buttons to add a nested column rule and to remove the rule.
 * A "draft" row has no rule yet: the rule is added once a pattern is entered.
 */
class FilterRuleRow extends JPanel {

    enum Highlight {NONE, MATCHED, DECIDING}

    private static final int INDENT = 22;
    private static final int HEIGHT = 24;

    // the width of the buttons in the rows and section headers, so that they line up in columns
    static final int BUTTON_WIDTH = 22;
    private static final Color INVALID_COLOR = new Color(0xD04437);
    private static final Color INVALID_BACKGROUND = new Color(0xFFF5F5);
    private static final Color NO_MATCHES_COLOR = new Color(0xB25E00);

    private final ImportFiltersPanel filters;
    private final Object owner;
    private final RuleKind kind;
    private final PatternParam rule;

    private final JButton kindButton;
    private final JLabel nounLabel;
    private final JTextField patternField;
    private final JLabel countLabel;
    private final JButton sortButton;
    private final JButton nestButton;
    private final JButton removeButton;

    private Highlight highlight;
    private boolean hasMatches;

    FilterRuleRow(ImportFiltersPanel filters, Object owner, RuleKind kind, PatternParam rule, int indent) {
        this.filters = filters;
        this.owner = owner;
        this.kind = kind;
        this.rule = rule;
        this.highlight = Highlight.NONE;

        this.kindButton = flatButton("<html>" + (kind.isInclude() ? "Include" : "Exclude")
                + " <font color='#8A8A8A'>▾</font></html>");
        this.nounLabel = new JLabel(kind.noun());
        this.patternField = new JTextField(rule != null ? rule.getPattern() : "", 12);
        this.countLabel = new JLabel("", SwingConstants.RIGHT);
        this.sortButton = rule instanceof IncludeTable && DbImportRules.canSort(rule)
                ? inlineButton("⇅")
                : null;
        this.nestButton = kind == RuleKind.INCLUDE_TABLE && rule != null ? inlineButton("+") : null;
        this.removeButton = inlineButton("×");

        initLayout(indent);
        initBindings();
    }

    private static JButton flatButton(String text) {
        return flatButton(new JButton(text));
    }

    static JButton inlineButton(String text) {
        return inlineButton(new JButton(text));
    }

    private static JButton inlineButton(JButton button) {
        flatButton(button);
        fixWidth(button, BUTTON_WIDTH);
        return button;
    }

    private static JButton flatButton(JButton button) {
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusable(false);
        button.setMargin(new Insets(0, 2, 0, 2));
        return button;
    }

    private void initLayout(int indent) {
        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UIManager.getColor("Table.gridColor")),
                BorderFactory.createEmptyBorder(0, 6 + indent * INDENT, 0, 4)));
        setFocusable(true);
        setOpaque(true);

        kindButton.setHorizontalAlignment(SwingConstants.LEFT);
        kindButton.setToolTipText(rule == null || DbImportRules.canFlip(rule)
                ? "Change between include and exclude"
                : "A rule with nested column rules can't be turned into an exclude");
        fixWidth(kindButton, 70);

        nounLabel.setForeground(UIManager.getColor("Label.disabledForeground"));
        fixWidth(nounLabel, 84);

        // a table cell rather than a text box, outlined while edited
        patternField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, switch (kind) {
            case INCLUDE_TABLE, EXCLUDE_TABLE -> "regex, e.g. table.*";
            case INCLUDE_COLUMN, EXCLUDE_COLUMN -> "regex, e.g. column.*";
            case INCLUDE_PROCEDURE, EXCLUDE_PROCEDURE -> "regex, e.g. proc.*";
        });
        patternField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, patternField.getFont().getSize()));
        patternField.setOpaque(false);
        patternField.setBorder(patternBorder(null));
        patternField.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));

        countLabel.setForeground(UIManager.getColor("Label.disabledForeground"));
        fixWidth(countLabel, 80);

        removeButton.setToolTipText("Remove the rule (Delete)");

        add(kindButton);
        add(nounLabel);
        add(patternField);
        add(Box.createHorizontalStrut(6));
        add(countLabel);
        add(Box.createHorizontalStrut(6));

        // the column rules nested in an include-table rule can be sorted
        if (sortButton != null) {
            sortButton.setToolTipText("Sort the column rules by pattern, A to Z or Z to A");
            add(sortButton);
        } else {
            add(Box.createHorizontalStrut(BUTTON_WIDTH));
        }

        if (nestButton != null) {
            nestButton.setToolTipText("Add a column rule for the tables of this rule");
            add(nestButton);
        } else {
            add(Box.createHorizontalStrut(BUTTON_WIDTH));
        }
        add(removeButton);

        setPreferredSize(new Dimension(0, HEIGHT));
        setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));
        repaintBackground();
    }

    // the height of the row, as a label has none while it has no text
    private static void fixWidth(JComponent component, int width) {
        Dimension size = new Dimension(width, HEIGHT);
        component.setPreferredSize(size);
        component.setMinimumSize(size);
        component.setMaximumSize(size);
    }

    // no visible border unless the pattern is edited or invalid
    private static Border patternBorder(Color color) {
        return color != null
                ? BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(color),
                        BorderFactory.createEmptyBorder(1, 3, 1, 3))
                : BorderFactory.createEmptyBorder(2, 4, 2, 4);
    }

    // the pattern is outlined while edited, and in red with a light red background while invalid
    private void stylePattern() {
        boolean invalid = patternField.getToolTipText() != null;
        patternField.setBorder(patternBorder(invalid
                ? INVALID_COLOR
                : patternField.isFocusOwner() ? UIManager.getColor("Component.focusColor") : null));
        patternField.setOpaque(invalid || patternField.isFocusOwner());
        patternField.setBackground(invalid ? INVALID_BACKGROUND : UIManager.getColor("TextField.background"));
        patternField.repaint();
    }

    // a column rule nested in a table rule is joined to it by a line
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (owner instanceof IncludeTable) {
            int x = getInsets().left - INDENT / 2;
            g.setColor(UIManager.getColor("Component.borderColor"));
            g.drawLine(x, 0, x, getHeight());
        }
    }

    private void initBindings() {
        kindButton.addActionListener(e -> showKindMenu());
        countLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (hasMatches) {
                    filters.showFirstMatch(rule);
                }
            }
        });
        if (sortButton != null) {
            sortButton.addActionListener(e -> filters.sortRules(rule));
        }
        if (nestButton != null) {
            nestButton.addActionListener(e -> showNestMenu());
        }
        removeButton.addActionListener(e -> remove());

        patternField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                validatePattern();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                validatePattern();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                validatePattern();
            }
        });
        patternField.addActionListener(e -> commitAndSelect());
        patternField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                stylePattern();
            }

            @Override
            public void focusLost(FocusEvent e) {
                stylePattern();
                if (!e.isTemporary()) {
                    commit();
                }
            }
        });
        bindKey(patternField, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "revert", this::revert);

        // a click on the row outside the controls selects it, and Delete or Backspace then removes the rule
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
            }
        });
        addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                repaintBackground();
            }

            @Override
            public void focusLost(FocusEvent e) {
                repaintBackground();
            }
        });
        bindKey(this, KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "remove", this::remove);
        bindKey(this, KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0), "remove", this::remove);
    }

    private static void bindKey(JComponent component, KeyStroke key, String name, Runnable action) {
        component.getInputMap(WHEN_FOCUSED).put(key, name);
        component.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    PatternParam getRule() {
        return rule;
    }

    Object getOwner() {
        return owner;
    }

    RuleKind getKind() {
        return kind;
    }

    void focusPattern() {
        patternField.requestFocusInWindow();
    }

    /**
     * Shows the number of DB objects the rule matches, or nothing if unknown.
     */
    void showCount(Integer count, String unknownReason) {
        countLabel.setText(count == null ? "" : switch (count) {
            case 0 -> "no matches";
            case 1 -> "1 match";
            default -> count + " matches";
        });
        countLabel.setForeground(count != null && count == 0
                ? NO_MATCHES_COLOR
                : UIManager.getColor("Label.disabledForeground"));
        countLabel.setToolTipText(count != null
                ? count + " " + kind.noun() + " match the pattern" + (count > 0 ? ". Click to show the first one" : "")
                : unknownReason);

        // a count of matches links to the first one in the preview
        hasMatches = count != null && count > 0;
        countLabel.setCursor(hasMatches ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
    }

    void setHighlight(Highlight highlight) {
        if (this.highlight != highlight) {
            this.highlight = highlight;
            repaintBackground();
        }
    }

    private void repaintBackground() {
        Color base = UIManager.getColor("List.background");
        Color accent = UIManager.getColor("List.selectionBackground");

        double weight = switch (highlight) {
            case NONE -> isFocusOwner() ? 0.25 : 0;
            case MATCHED -> isFocusOwner() ? 0.35 : 0.15;
            case DECIDING -> 0.4;
        };

        setBackground(weight > 0 && base != null && accent != null ? blend(base, accent, weight) : base);
        repaint();
    }

    private static Color blend(Color a, Color b, double weight) {
        return new Color(
                (int) (a.getRed() * (1 - weight) + b.getRed() * weight),
                (int) (a.getGreen() * (1 - weight) + b.getGreen() * weight),
                (int) (a.getBlue() * (1 - weight) + b.getBlue() * weight));
    }

    private void showKindMenu() {
        JPopupMenu menu = new JPopupMenu();
        for (RuleKind k : new RuleKind[]{kind, kind.opposite()}) {
            JMenuItem item = new JMenuItem(k.isInclude() ? "Include" : "Exclude");
            item.setEnabled(k != kind && rule != null && DbImportRules.canFlip(rule));
            item.addActionListener(e -> filters.flipRule(rule));
            menu.add(item);
        }
        menu.show(kindButton, 0, kindButton.getHeight());
    }

    private void showNestMenu() {
        JPopupMenu menu = new JPopupMenu();
        for (RuleKind k : new RuleKind[]{RuleKind.INCLUDE_COLUMN, RuleKind.EXCLUDE_COLUMN}) {
            JMenuItem item = new JMenuItem((k.isInclude() ? "Include " : "Exclude ") + "columns");
            item.addActionListener(e -> filters.startDraft(rule, k));
            menu.add(item);
        }
        menu.show(nestButton, 0, nestButton.getHeight());
    }

    private void remove() {
        if (rule != null) {
            filters.removeRule(rule);
        } else {
            filters.dropDraft();
        }
    }

    // Escape ends the editing with no change, leaving the row selected, or drops a draft
    private void revert() {
        if (rule != null) {
            patternField.setText(rule.getPattern());
            requestFocusInWindow();
        } else {
            filters.dropDraft();
        }
    }

    // Enter ends the editing, as in a table, leaving the row selected. A draft is replaced by the row of its rule
    private void commitAndSelect() {
        commit();
        if (getParent() != null && patternField.getToolTipText() == null) {
            requestFocusInWindow();
        }
    }

    private void commit() {

        // a row removed by a rebuild of the rules editor gets its focus-lost event late, and must not add its rule
        // again
        if (getParent() == null) {
            return;
        }

        String text = patternField.getText().trim();

        if (rule == null) {
            if (text.isEmpty()) {
                filters.dropDraft();
            } else if (isValid(text)) {
                filters.addRule(owner, kind, text);
            }
            return;
        }

        // an invalid pattern is not stored, and stays shown in red until fixed or reverted
        if (!text.equals(rule.getPattern()) && isValid(text)) {
            filters.changePattern(rule, text);
        }
    }

    private void validatePattern() {
        String text = patternField.getText().trim();
        boolean valid = text.isEmpty() && rule == null || isValid(text);
        patternField.setToolTipText(valid ? null : patternError(text));
        stylePattern();
    }

    // the filters compile patterns as PatternFilter does
    static boolean isValid(String pattern) {
        return patternError(pattern) == null;
    }

    private static String patternError(String pattern) {
        if (pattern.isBlank()) {
            return "The pattern can't be empty";
        }

        try {
            Pattern.compile(pattern, Pattern.CASE_INSENSITIVE);
            return null;
        } catch (PatternSyntaxException e) {
            return "Invalid regular expression: " + e.getDescription();
        }
    }
}
