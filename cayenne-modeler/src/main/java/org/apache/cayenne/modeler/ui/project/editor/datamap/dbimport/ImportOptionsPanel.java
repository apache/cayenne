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
import java.awt.GridLayout;
import java.util.Vector;
import java.util.function.Consumer;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

import com.formdev.flatlaf.FlatClientProperties;
import com.jgoodies.forms.builder.DefaultFormBuilder;
import com.jgoodies.forms.layout.FormLayout;
import org.apache.cayenne.modeler.NameGeneratorPreferences;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.modeler.toolkit.combobox.AutoCompletion;
import org.apache.cayenne.modeler.toolkit.combobox.CMComboBox;
import org.apache.cayenne.modeler.toolkit.text.CMUndoableTextField;
import org.apache.cayenne.project.dbimport.DbImport;

/**
 * The DB import options that are not filters: naming, meaningful PKs, table types and the like. Always visible
 * under the filters, so it is laid out compactly.
 */
class ImportOptionsPanel extends ProjectPanel {

    private final DbImportTab tab;

    private final JComboBox<String> strategyCombo;
    private final CMUndoableTextField meaningfulPk;
    private final CMUndoableTextField stripFromTableNames;
    private final CMUndoableTextField tableTypes;
    private final JCheckBox skipRelationshipsLoading;
    private final JCheckBox skipPrimaryKeyLoading;
    private final JCheckBox forceDataMapCatalog;
    private final JCheckBox forceDataMapSchema;
    private final JCheckBox useJava7Types;

    // the DbImport shown, null until a DataMap is shown
    private DbImport dbImport;

    // set while the fields are filled from the model, so that the field listeners don't write it back
    private boolean showing;

    ImportOptionsPanel(ProjectSession session, DbImportTab tab) {
        super(session);
        this.tab = tab;

        this.strategyCombo = new CMComboBox<>();
        this.meaningfulPk = new CMUndoableTextField(app.getUndoManager());
        this.stripFromTableNames = new CMUndoableTextField(app.getUndoManager());
        this.tableTypes = new CMUndoableTextField(app.getUndoManager());
        this.skipRelationshipsLoading = new JCheckBox("Skip FKs");
        this.skipPrimaryKeyLoading = new JCheckBox("Skip PKs");
        this.forceDataMapCatalog = new JCheckBox("Use DataMap catalog");
        this.forceDataMapSchema = new JCheckBox("Use DataMap schema");
        this.useJava7Types = new JCheckBox("Use java.util.Date");

        initLayout();
        initBindings();
    }

    private void initLayout() {
        AutoCompletion.enable(strategyCombo, false, true, session::getSelectedDataMap);
        strategyCombo.setToolTipText("Naming strategy to use");

        meaningfulPk.setToolTipText("""
                <html>Regular expression to filter tables with meaningful primary keys.<br>
                Multiple expressions divided by comma can be used.<br>
                Example: <b>^table1|^table2|^prefix.*|table_name</b></html>""");
        stripFromTableNames.setToolTipText("""
                <html>Regex that matches the part of the table name that needs to be stripped off<br>
                when generating ObjEntity name</html>""");
        tableTypes.setToolTipText("<html>Comma-separated table types to import, TABLE and VIEW by default</html>");

        meaningfulPk.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "regex, e.g. ^TABLE$");
        stripFromTableNames.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "regex, e.g. ^T_");
        tableTypes.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "TABLE, VIEW");

        DefaultFormBuilder builder = new DefaultFormBuilder(new FormLayout(
                "right:pref, $lcgap, fill:50dlu:grow, $ugap, right:pref, $lcgap, fill:50dlu:grow", ""));
        builder.append("Naming Strategy:", strategyCombo);
        builder.append("Table Types:", tableTypes);
        builder.append("Meaningful PK:", meaningfulPk);
        builder.append("Strip From Table Names:", stripFromTableNames);

        JPanel checkboxes = new JPanel(new GridLayout(0, 3, 8, 0));
        checkboxes.add(skipRelationshipsLoading);
        checkboxes.add(forceDataMapCatalog);
        checkboxes.add(useJava7Types);
        checkboxes.add(skipPrimaryKeyLoading);
        checkboxes.add(forceDataMapSchema);

        setLayout(new BorderLayout(0, 6));
        add(builder.getPanel(), BorderLayout.CENTER);
        add(checkboxes, BorderLayout.SOUTH);
    }

    private void initBindings() {
        meaningfulPk.addCommitListener(text -> update(d -> d.setMeaningfulPkTables(text)));
        stripFromTableNames.addCommitListener(text -> update(d -> d.setStripFromTableNames(text)));
        tableTypes.addCommitListener(this::tableTypesCommitted);
        skipRelationshipsLoading.addActionListener(
                e -> update(d -> d.setSkipRelationshipsLoading(skipRelationshipsLoading.isSelected())));
        skipPrimaryKeyLoading.addActionListener(
                e -> update(d -> d.setSkipPrimaryKeyLoading(skipPrimaryKeyLoading.isSelected())));
        forceDataMapCatalog.addActionListener(
                e -> update(d -> d.setForceDataMapCatalog(forceDataMapCatalog.isSelected())));
        forceDataMapSchema.addActionListener(
                e -> update(d -> d.setForceDataMapSchema(forceDataMapSchema.isSelected())));
        useJava7Types.addActionListener(e -> update(d -> d.setUseJava7Types(useJava7Types.isSelected())));
        strategyCombo.addActionListener(e -> strategySelected());
    }

    void showDbImport(DbImport dbImport) {
        this.dbImport = dbImport;
        this.showing = true;
        try {
            skipRelationshipsLoading.setSelected(dbImport.getSkipRelationshipsLoading());
            skipPrimaryKeyLoading.setSelected(dbImport.getSkipPrimaryKeyLoading());
            forceDataMapCatalog.setSelected(dbImport.isForceDataMapCatalog());
            forceDataMapSchema.setSelected(dbImport.isForceDataMapSchema());
            useJava7Types.setSelected(dbImport.isUseJava7Types());
            meaningfulPk.setText(dbImport.getMeaningfulPkTables());
            stripFromTableNames.setText(dbImport.getStripFromTableNames());
            tableTypes.setText(String.join(", ", dbImport.getTableTypes()));

            Vector<String> strategies = NameGeneratorPreferences.getInstance().getLastUsedStrategies(app);
            strategyCombo.setModel(new DefaultComboBoxModel<>(strategies));
            strategyCombo.setSelectedItem(dbImport.getNamingStrategy());
        } finally {
            this.showing = false;
        }
    }

    private void update(Consumer<DbImport> change) {
        if (!showing && dbImport != null) {
            change.accept(dbImport);
            session.setDirty(true);
        }
    }

    private void strategySelected() {
        if (showing || dbImport == null) {
            return;
        }

        String strategy = (String) strategyCombo.getSelectedItem();
        checkStrategy(strategy);
        dbImport.setNamingStrategy(strategy);
        NameGeneratorPreferences.getInstance().addToLastUsedStrategies(app, strategy);
        session.setDirty(true);
    }

    private void checkStrategy(String strategy) {
        try {
            Thread.currentThread().getContextClassLoader().loadClass(strategy);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(
                    this,
                    strategy + " not found. Please, add naming strategy to classpath.",
                    "Error",
                    JOptionPane.WARNING_MESSAGE);
        }
    }

    private void tableTypesCommitted(String text) {
        if (showing || dbImport == null) {
            return;
        }

        if (text == null || text.isBlank()) {
            tableTypes.setText(String.join(", ", dbImport.getTableTypes()));
            JOptionPane.showMessageDialog(
                    app.getFrame(),
                    "Table types field can't be empty.",
                    "Error setting table types",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        dbImport.getTableTypesCollection().clear();
        for (String type : text.split("\\s*,\\s*")) {
            if (!type.isBlank()) {
                dbImport.addTableType(type.trim());
            }
        }
        session.setDirty(true);

        // the preview shows only the tables of these types
        tab.reload();
    }
}
