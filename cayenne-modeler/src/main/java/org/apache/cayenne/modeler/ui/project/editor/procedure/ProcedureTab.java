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

package org.apache.cayenne.modeler.ui.project.editor.procedure;

import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.modeler.event.display.EditorPart;
import org.apache.cayenne.modeler.toolkit.ComponentRevealer;
import org.apache.cayenne.modeler.toolkit.FieldHighlighter;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.modeler.ui.project.editor.EditorForm;
import org.apache.cayenne.modeler.ui.project.editor.query.ExistingSelectionProcessor;
import com.jgoodies.forms.builder.DefaultFormBuilder;
import com.jgoodies.forms.layout.FormLayout;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.event.display.ProcedureDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProcedureDisplayListener;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.EntityResolver;
import org.apache.cayenne.map.MappingNamespace;
import org.apache.cayenne.modeler.event.model.ProcedureEvent;
import org.apache.cayenne.modeler.toolkit.text.CMUndoableTextField;
import org.apache.cayenne.modeler.ui.action.CreateProcedureParameterAction;
import org.apache.cayenne.modeler.toolkit.checkbox.CMCheckBox;
import java.util.Objects;
import org.apache.cayenne.validation.ValidationException;

import javax.swing.*;
import java.awt.*;
import java.util.EventObject;

/**
 * A panel for editing stored procedure general settings, such as name, schema, etc.
 */
public class ProcedureTab extends ProjectPanel implements ProcedureDisplayListener, ExistingSelectionProcessor {

    protected CMUndoableTextField name;
    protected CMUndoableTextField schema;
    protected CMUndoableTextField catalog;
    protected CMUndoableTextField comment;
    protected JCheckBox returnsValue;
    protected boolean ignoreChange;

    public ProcedureTab(ProjectSession session) {
        super(session);

        initView();
        initController();
    }

    private void initView() {
        // create widgets

        this.name = new CMUndoableTextField(app.getUndoManager());
        this.name.addCommitListener(this::setProcedureName);

        this.schema = new CMUndoableTextField(app.getUndoManager());
        this.schema.addCommitListener(this::setSchema);

        this.catalog = new CMUndoableTextField(app.getUndoManager());
        this.catalog.addCommitListener(this::setCatalog);

        this.comment = new CMUndoableTextField(app.getUndoManager());
        this.comment.addCommitListener(this::setComment);

        this.returnsValue = new CMCheckBox(app.getUndoManager());
        this.returnsValue.setToolTipText("first parameter will be used as return value");

        FormLayout layout = new FormLayout(EditorForm.LABEL_COLUMN + ", $lcgap, fill:200dlu", "");
        DefaultFormBuilder builder = new DefaultFormBuilder(layout);
        builder.setDefaultDialogBorder();

        builder.append("Name:", name);
        builder.append("Catalog:", catalog);
        builder.append("Schema:", schema);
        builder.append("Returns Value:", returnsValue);
        builder.append("Comment:", comment);

        JToolBar toolBar = new JToolBar();
        toolBar.setBorder(BorderFactory.createEmptyBorder());
        toolBar.setFloatable(false);
        toolBar.add(app.getActionManager().getAction(CreateProcedureParameterAction.class).buildButton());

        this.setLayout(new BorderLayout());
        this.add(toolBar, BorderLayout.NORTH);
        this.add(builder.getPanel(), BorderLayout.CENTER);
    }

    private void initController() {
        returnsValue.addItemListener(e -> {
            Procedure procedure = session.getSelectedProcedure();
            if (procedure != null && !ignoreChange) {
                procedure.setReturningValue(returnsValue.isSelected());
                session.fireProcedureEvent(ProcedureEvent.ofChange(ProcedureTab.this, procedure));
            }
        });

        session.addProcedureDisplayListener(this);
        session.addEditorHighlightsListener(this::highlight);
    }

    public void processExistingSelection(EventObject e) {
        ProcedureDisplayEvent pde = new ProcedureDisplayEvent(session.project(),
                session.getSelectedDataMap(),
                session.getSelectedProcedure());
        session.displayProcedure(pde);
    }

    /**
     * Invoked when currently selected Procedure object is changed.
     */
    public void procedureSelected(ProcedureDisplayEvent e) {
        Procedure procedure = e.procedure();
        if (procedure == null) {
            return;
        }

        name.setText(procedure.getName());
        schema.setText(procedure.getSchema());
        catalog.setText(procedure.getCatalog());
        comment.setText(procedure.getComment());

        ignoreChange = true;
        returnsValue.setSelected(procedure.isReturningValue());
        ignoreChange = false;

        highlight(e.highlights());
        reveal(e.editorPart());
    }

    private void highlight(EditorHighlights highlights) {
        FieldHighlighter.highlight(name, highlights.ofPart(EditorPart.NAME));
    }

    private void reveal(EditorPart part) {
        if (part == EditorPart.NAME) {
            ComponentRevealer.revealLater(name);
        }
    }

    void setProcedureName(String newName) {
        if (newName != null && newName.trim().length() == 0) {
            newName = null;
        }

        Procedure procedure = session.getSelectedProcedure();

        if (procedure == null || Objects.equals(newName, procedure.getName())) {
            return;
        }

        if (newName == null) {
            throw new ValidationException("Procedure name is required.");
        } else if (procedure.getDataMap().getProcedure(newName) == null) {
            // completely new name, set new name for entity
            String oldName = procedure.getName();
            ProcedureEvent e = ProcedureEvent.ofChange(this, procedure, oldName);
            DataMap map = procedure.getDataMap();
            procedure.setName(newName);
            map.removeProcedure(oldName);
            map.addProcedure(procedure);
            MappingNamespace ns = map.getNamespace();
            if (ns instanceof EntityResolver) {
                ((EntityResolver) ns).refreshMappingCache();
            }
            session.fireProcedureEvent(e);
        } else {
            // there is an entity with the same name
            throw new ValidationException("There is another procedure with name '" + newName + "'.");
        }
    }

    void setSchema(String text) {
        if (text != null && text.trim().length() == 0) {
            text = null;
        }

        Procedure procedure = session.getSelectedProcedure();

        if (procedure != null && !Objects.equals(procedure.getSchema(), text)) {
            procedure.setSchema(text);
            session.fireProcedureEvent(ProcedureEvent.ofChange(this, procedure));
        }
    }

    void setCatalog(String text) {
        if (text != null && text.trim().length() == 0) {
            text = null;
        }

        Procedure procedure = session.getSelectedProcedure();

        if (procedure != null && !Objects.equals(procedure.getCatalog(), text)) {
            procedure.setCatalog(text);
            session.fireProcedureEvent(ProcedureEvent.ofChange(this, procedure));
        }
    }

    void setComment(String comment) {
        Procedure procedure = session.getSelectedProcedure();

        if (procedure == null) {
            return;
        }

        procedure.setComment(comment);
        session.fireProcedureEvent(ProcedureEvent.ofChange(this, procedure));
    }
}
