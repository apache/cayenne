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

package org.apache.cayenne.modeler.ui.project.editor.datamap.main;

import com.jgoodies.forms.builder.DefaultFormBuilder;
import com.jgoodies.forms.layout.FormLayout;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.modeler.event.display.EditorPart;
import org.apache.cayenne.modeler.toolkit.ComponentRevealer;
import org.apache.cayenne.modeler.toolkit.FieldHighlighter;
import org.apache.cayenne.modeler.event.model.DataMapEvent;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.modeler.toolkit.checkbox.CMCheckBox;
import org.apache.cayenne.modeler.toolkit.text.CMUndoableTextField;
import org.apache.cayenne.modeler.ui.project.editor.EditorForm;
import org.apache.cayenne.modeler.ui.project.editor.datamap.main.catalog.CatalogUpdateDialog;
import org.apache.cayenne.modeler.ui.project.editor.datamap.main.locking.LockingUpdateDialog;
import org.apache.cayenne.modeler.ui.project.editor.datamap.main.pkg.PackageUpdateDialog;
import org.apache.cayenne.modeler.ui.project.editor.datamap.main.schema.SchemaUpdateDialog;
import org.apache.cayenne.modeler.ui.project.editor.datamap.main.superclass.SuperclassUpdateDialog;
import java.util.Objects;
import org.apache.cayenne.validation.ValidationException;

import javax.swing.*;
import java.awt.*;

/**
 * Panel for editing a DataMap.
 */
public class DataMapMainView extends ProjectPanel {

    private final CMUndoableTextField name;
    private final JCheckBox defaultLockType;
    private final CMUndoableTextField defaultCatalog;
    private final CMUndoableTextField defaultSchema;
    private final CMUndoableTextField defaultPackage;
    private final CMUndoableTextField defaultSuperclass;
    private final JCheckBox quoteSQLIdentifiers;
    private final CMUndoableTextField comment;
    private final JButton updateDefaultCatalog;
    private final JButton updateDefaultSchema;
    private final JButton updateDefaultPackage;
    private final JButton updateDefaultSuperclass;
    private final JButton updateDefaultLockType;

    public DataMapMainView(ProjectSession session) {
        super(session);
        name = new CMUndoableTextField(app.getUndoManager());
        defaultCatalog = new CMUndoableTextField(app.getUndoManager());
        defaultSchema = new CMUndoableTextField(app.getUndoManager());
        quoteSQLIdentifiers = new CMCheckBox(app.getUndoManager());
        comment = new CMUndoableTextField(app.getUndoManager());
        defaultPackage = new CMUndoableTextField(app.getUndoManager());
        defaultSuperclass = new CMUndoableTextField(app.getUndoManager());
        defaultLockType = new CMCheckBox(app.getUndoManager());
        updateDefaultCatalog = new JButton("Update...");
        updateDefaultSchema = new JButton("Update...");
        updateDefaultPackage = new JButton("Update...");
        updateDefaultSuperclass = new JButton("Update...");
        updateDefaultLockType = new JButton("Update...");
        initLayout();
        initBindings();
    }

    private void initLayout() {
        FormLayout layout = new FormLayout(
                EditorForm.LABEL_COLUMN + ", $lcgap, fill:180dlu, $lcgap, fill:120",
                "");
        DefaultFormBuilder builder = new DefaultFormBuilder(layout);
        builder.setDefaultDialogBorder();

        builder.append("Name:", name, 2);
        builder.append("SQL Quotes:", quoteSQLIdentifiers, 3);
        builder.append("Default Catalog:", defaultCatalog, updateDefaultCatalog);
        builder.append("Default Schema:", defaultSchema, updateDefaultSchema);
        builder.append("Default Java Package:", defaultPackage, updateDefaultPackage);
        builder.append("Default Superclass:", defaultSuperclass, updateDefaultSuperclass);
        builder.append("Lock by Default:", defaultLockType, updateDefaultLockType);
        builder.append("Comment:", comment, 2);

        setLayout(new BorderLayout());
        add(EditorForm.toolBarSpacer(), BorderLayout.NORTH);
        add(builder.getPanel(), BorderLayout.CENTER);
    }

    private void initBindings() {
        session.addEditorHighlightsListener(this::highlight);
        name.addCommitListener(this::setDataMapName);
        defaultCatalog.addCommitListener(this::setDefaultCatalog);
        defaultSchema.addCommitListener(this::setDefaultSchema);
        comment.addCommitListener(this::updateComment);
        defaultPackage.addCommitListener(this::setDefaultPackage);
        defaultSuperclass.addCommitListener(this::setDefaultSuperclass);
        quoteSQLIdentifiers.addItemListener(e -> setQuoteSQLIdentifiers(quoteSQLIdentifiers.isSelected()));
        defaultLockType.addItemListener(e -> setDefaultLockType(defaultLockType.isSelected()
                ? ObjEntity.LOCK_TYPE_OPTIMISTIC
                : ObjEntity.LOCK_TYPE_NONE));
        updateDefaultCatalog.addActionListener(e -> updateDefaultCatalog());
        updateDefaultSchema.addActionListener(e -> updateDefaultSchema());
        updateDefaultPackage.addActionListener(e -> updateDefaultPackage());
        updateDefaultSuperclass.addActionListener(e -> updateDefaultSuperclass());
        updateDefaultLockType.addActionListener(e -> updateDefaultLockType());
        session.addDataMapDisplayListener(e -> {
            DataMap map = e.dataMap();
            if (map != null) {
                initFromModel(map);
                highlight(e.highlights());
                reveal(e.editorPart());
            }
        });
    }

    private void highlight(EditorHighlights highlights) {
        FieldHighlighter.highlight(name, highlights.ofPart(EditorPart.NAME));
        FieldHighlighter.highlight(defaultPackage, highlights.ofPart(EditorPart.JAVA_PACKAGE));
    }

    private void reveal(EditorPart part) {
        switch (part) {
            case NAME -> ComponentRevealer.revealLater(name);
            case JAVA_PACKAGE -> ComponentRevealer.revealLater(defaultPackage);
            case null, default -> {
            }
        }
    }

    /**
     * Updates the view from the current model state. Invoked when a currently displayed
     * ObjEntity is changed.
     */
    private void initFromModel(DataMap map) {
        name.setText(map.getName());
        quoteSQLIdentifiers.setSelected(map.isQuotingSQLIdentifiers());
        comment.setText(map.getComment());

        // init default fields
        defaultLockType.setSelected(map.getDefaultLockType() != ObjEntity.LOCK_TYPE_NONE);
        defaultPackage.setText(map.getDefaultPackage());
        defaultCatalog.setText(map.getDefaultCatalog());
        defaultSchema.setText(map.getDefaultSchema());
        defaultSuperclass.setText(map.getDefaultSuperclass());
    }

    void setDefaultLockType(int lockType) {
        DataMap dataMap = session.getSelectedDataMap();

        if (dataMap == null) {
            return;
        }

        int oldType = dataMap.getDefaultLockType();
        if (oldType == lockType) {
            return;
        }

        dataMap.setDefaultLockType(lockType);
        session.fireDataMapEvent(DataMapEvent.ofChange(this, dataMap));
    }

    void setQuoteSQLIdentifiers(boolean flag) {
        DataMap dataMap = session.getSelectedDataMap();

        if (dataMap == null) {
            return;
        }

        if (dataMap.isQuotingSQLIdentifiers() != flag) {
            dataMap.setQuotingSQLIdentifiers(flag);

            session.fireDataMapEvent(DataMapEvent.ofChange(this, dataMap));
        }
    }

    void setDefaultPackage(String newDefaultPackage) {
        DataMap dataMap = session.getSelectedDataMap();

        if (dataMap == null) {
            return;
        }

        if (newDefaultPackage != null && newDefaultPackage.trim().isEmpty()) {
            newDefaultPackage = null;
        }

        String oldPackage = dataMap.getDefaultPackage();
        if (Objects.equals(newDefaultPackage, oldPackage)) {
            return;
        }

        dataMap.setDefaultPackage(newDefaultPackage);

        session.fireDataMapEvent(DataMapEvent.ofChange(this, dataMap));
    }

    void setDefaultCatalog(String newCatalog) {
        DataMap dataMap = session.getSelectedDataMap();

        if (dataMap == null) {
            return;
        }

        if (newCatalog != null && newCatalog.trim().isEmpty()) {
            newCatalog = null;
        }

        String oldCatalog = dataMap.getDefaultCatalog();
        if (Objects.equals(newCatalog, oldCatalog)) {
            return;
        }

        dataMap.setDefaultCatalog(newCatalog);
        session.fireDataMapEvent(DataMapEvent.ofChange(this, dataMap));
    }

    void setDefaultSchema(String newSchema) {
        DataMap dataMap = session.getSelectedDataMap();

        if (dataMap == null) {
            return;
        }

        if (newSchema != null && newSchema.trim().isEmpty()) {
            newSchema = null;
        }

        String oldSchema = dataMap.getDefaultSchema();
        if (Objects.equals(newSchema, oldSchema)) {
            return;
        }

        dataMap.setDefaultSchema(newSchema);
        session.fireDataMapEvent(DataMapEvent.ofChange(this, dataMap));
    }

    void setDefaultSuperclass(String newSuperclass) {
        DataMap dataMap = session.getSelectedDataMap();

        if (dataMap == null) {
            return;
        }

        if (newSuperclass != null && newSuperclass.trim().isEmpty()) {
            newSuperclass = null;
        }

        String oldSuperclass = dataMap.getDefaultSuperclass();
        if (Objects.equals(newSuperclass, oldSuperclass)) {
            return;
        }

        dataMap.setDefaultSuperclass(newSuperclass);
        session.fireDataMapEvent(DataMapEvent.ofChange(this, dataMap));
    }

    void setDataMapName(String newName) {
        if (newName == null || newName.trim().isEmpty()) {
            throw new ValidationException("Enter name for DataMap");
        }

        DataMap map = session.getSelectedDataMap();

        // search for matching map name across the project, as currently they have to be
        // unique globally
        Project project = session.project();

        DataMap matchingMap = project.getDataMap(newName);

        if (matchingMap != null && !matchingMap.equals(map)) {

            // there is an entity with the same name
            throw new ValidationException("There is another DataMap named '"
                    + newName
                    + "'. Use a different name.");
        }
        String oldName = map.getName();
        if (Objects.equals(newName, oldName)) {
            return;
        }

        // completely new name, set new name for the map
        DataMapEvent e = DataMapEvent.ofChange(this, map, oldName);
        app.getPrefsManager().stageDataMapRename(session.project(), map, newName);
        map.setName(newName);

        session.fireDataMapEvent(e);
    }

    void updateDefaultCatalog() {
        DataMap dataMap = session.getSelectedDataMap();

        if (dataMap == null) {
            return;
        }

        if (!dataMap.getDbEntities().isEmpty() || !dataMap.getProcedures().isEmpty()) {
            new CatalogUpdateDialog(session, app.getFrame(), dataMap).open();
        }
    }

    void updateDefaultSchema() {
        DataMap dataMap = session.getSelectedDataMap();

        if (dataMap == null) {
            return;
        }

        if (!dataMap.getDbEntities().isEmpty() || !dataMap.getProcedures().isEmpty()) {
            new SchemaUpdateDialog(session, app.getFrame(), dataMap).open();
        }
    }

    void updateDefaultSuperclass() {
        DataMap dataMap = session.getSelectedDataMap();

        if (dataMap == null) {
            return;
        }

        if (!dataMap.getObjEntities().isEmpty()) {
            new SuperclassUpdateDialog(session, app.getFrame(), dataMap).open();
        }
    }

    void updateDefaultPackage() {
        DataMap dataMap = session.getSelectedDataMap();

        if (dataMap == null) {
            return;
        }

        if (!dataMap.getObjEntities().isEmpty() || !dataMap.getEmbeddables().isEmpty()) {
            new PackageUpdateDialog(session, app.getFrame(), dataMap).open();
        }
    }

    void updateDefaultLockType() {
        DataMap dataMap = session.getSelectedDataMap();

        if (dataMap == null) {
            return;
        }

        if (!dataMap.getObjEntities().isEmpty()) {
            new LockingUpdateDialog(session, app.getFrame(), dataMap).open();
        }
    }

    void updateComment(String comment) {
        DataMap dataMap = session.getSelectedDataMap();
        if (dataMap == null) {
            return;
        }
        String currentComment = dataMap.getComment();
        if (currentComment == null) {
            currentComment = "";
        }
        if (!currentComment.equals(comment)) {
            dataMap.setComment(comment);
            session.fireDataMapEvent(DataMapEvent.ofChange(this, dataMap));
        }
    }
}
