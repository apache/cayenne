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
import org.apache.cayenne.modeler.ui.project.editor.EditorForm;
import org.apache.cayenne.modeler.ui.project.editor.query.LabelCapsRenderer;
import org.apache.cayenne.modeler.ui.project.editor.query.RawQueryPropertiesPanel;
import org.apache.cayenne.modeler.ui.project.editor.query.SelectPropertiesPanel;
import com.jgoodies.forms.builder.PanelBuilder;
import com.jgoodies.forms.layout.CellConstraints;
import com.jgoodies.forms.layout.FormLayout;
import com.jgoodies.forms.layout.RowSpec;
import org.apache.cayenne.modeler.event.model.QueryEvent;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.EntityResolver;
import org.apache.cayenne.map.MappingNamespace;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.NamedProcedureQuery;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.modeler.toolkit.combobox.CMUndoableComboBox;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.Renderers;
import org.apache.cayenne.modeler.toolkit.text.CMUndoableTextField;
import org.apache.cayenne.modeler.project.ProjectComparators;
import org.apache.cayenne.query.CapsStrategy;
import java.util.Objects;
import org.apache.cayenne.validation.ValidationException;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.Arrays;


public class ProcedureQueryView extends ProjectPanel {

    protected CMUndoableTextField name;
    protected CMUndoableTextField comment;
    protected JComboBox<Procedure> queryRoot;
    protected SelectPropertiesPanel<NamedProcedureQuery> properties;

    public ProcedureQueryView(ProjectSession session) {
        super(session);
        initLayout();
        initBindings();
    }

    private void initLayout() {
        // create widgets
        name = new CMUndoableTextField(app.getUndoManager());
        name.addCommitListener(this::setQueryName);

        comment = new CMUndoableTextField(app.getUndoManager());
        comment.addCommitListener(this::setQueryComment);

        queryRoot = new CMUndoableComboBox<>(app.getUndoManager());
        queryRoot.setRenderer(Renderers.listRendererWithIcons());
        properties = new ProcedureQueryPropertiesPanel(session);

        // assemble
        CellConstraints cc = new CellConstraints();
        FormLayout layout = new FormLayout(
                EditorForm.LABEL_COLUMN + ", $lcgap, fill:max(200dlu;pref)",
                "p, $rgap, p");
        PanelBuilder builder = new PanelBuilder(layout);
        builder.setBorder(EditorForm.formBorder());

        builder.addLabel("Name:", cc.xy(1, 1));
        builder.add(name, cc.xy(3, 1));
        builder.addLabel("Procedure:", cc.xy(1, 3));
        builder.add(queryRoot, cc.xy(3, 3));

        // the comment closes the form, below the query properties
        PanelBuilder commentBuilder = new PanelBuilder(
                new FormLayout(EditorForm.LABEL_COLUMN + ", $lcgap, fill:max(200dlu;pref)", "p"));
        commentBuilder.setBorder(EditorForm.lastSectionBorder());
        commentBuilder.addLabel("Comment:", cc.xy(1, 1));
        commentBuilder.add(comment, cc.xy(3, 1));

        JPanel propertiesAndComment = new JPanel(new BorderLayout());
        propertiesAndComment.add(properties, BorderLayout.NORTH);
        propertiesAndComment.add(commentBuilder.getPanel(), BorderLayout.CENTER);

        JPanel sections = new JPanel(new BorderLayout());
        sections.add(builder.getPanel(), BorderLayout.NORTH);
        sections.add(propertiesAndComment, BorderLayout.CENTER);

        // no toolbar in this editor, but its form should still start where the other editors' forms do
        this.setLayout(new BorderLayout());
        this.add(EditorForm.toolBarSpacer(), BorderLayout.NORTH);
        this.add(sections, BorderLayout.CENTER);
    }

    private void initBindings() {
        session.addEditorHighlightsListener(this::highlight);

        queryRoot.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent event) {
                if (session.getSelectedQuery() instanceof NamedProcedureQuery query) {
                    query.setRoot(queryRoot.getModel().getSelectedItem());
                    session.fireQueryEvent(QueryEvent.ofChange(this, query));
                }
            }
        });

        session.addQueryDisplayListener(e -> {
            initFromModel();
            highlight(e.highlights());
            reveal(e.editorPart());
        });
    }

    private void highlight(EditorHighlights highlights) {
        FieldHighlighter.highlight(name, highlights.ofPart(EditorPart.NAME));
        FieldHighlighter.highlight(queryRoot, highlights.ofPart(EditorPart.QUERY_ROOT));
        FieldHighlighter.highlight(properties.getCacheGroupsField(), highlights.ofPart(EditorPart.CACHE_GROUP));
    }

    private void reveal(EditorPart part) {
        switch (part) {
            case NAME -> ComponentRevealer.revealLater(name);
            case QUERY_ROOT -> ComponentRevealer.revealLater(queryRoot);
            case CACHE_GROUP -> ComponentRevealer.revealLater(properties.getCacheGroupsField());
            case null, default -> {
            }
        }
    }

    /**
     * Updates the view from the current model state. Invoked when a currently displayed
     * query is changed.
     */
    void initFromModel() {
        if (!(session.getSelectedQuery() instanceof NamedProcedureQuery query)) {
            setVisible(false);
            return;
        }

        properties.setEnabled(true);
        name.setText(query.getName());
        comment.setText(query.getComment());

        // init root choices and title label..

        // - ProcedureQuery supports Procedure roots

        // TODO: now we only allow roots from the current map,
        // since query root is fully resolved during map loading,
        // making it impossible to reference other DataMaps.

        DataMap map = session.getSelectedDataMap();
        Procedure[] roots = map.getProcedures().toArray(new Procedure[0]);

        if (roots.length > 1) {
            Arrays.sort(roots, ProjectComparators.forDataMapChildren());
        }

        DefaultComboBoxModel<Procedure> model = new DefaultComboBoxModel<>(roots);
        model.setSelectedItem(query.getRoot());
        queryRoot.setModel(model);

        properties.initFromModel(query);
        setVisible(true);
    }

    /**
     * Initializes Query name from string.
     */
    void setQueryName(String newName) {
        if (newName != null && newName.trim().length() == 0) {
            newName = null;
        }

        NamedQuery query = session.getSelectedQuery();
        if (query == null) {
            return;
        }

        if (Objects.equals(newName, query.getName())) {
            return;
        }

        if (newName == null) {
            throw new ValidationException("Query name is required.");
        }

        DataMap map = session.getSelectedDataMap();

        if (map.getNamedQuery(newName) == null) {
            // completely new name, set new name for entity
            String oldName = query.getName();
            QueryEvent e = QueryEvent.ofChange(this, query, oldName, map);
            query.setName(newName);
            query.setDataMap(map);
            map.removeNamedQuery(oldName);
            map.addNamedQuery(query);
            MappingNamespace ns = map.getNamespace();
            if (ns instanceof EntityResolver) {
                ((EntityResolver) ns).refreshMappingCache();
            }
            session.fireQueryEvent(e);
        } else {
            // there is a query with the same name
            throw new ValidationException("There is another query named '" + newName + "'. Use a different name.");
        }
    }

    /**
     * Returns an entity that maps to a procedure query result class.
     */
    ObjEntity getEntity(NamedProcedureQuery query) {
        String entityName = query.getResultEntityName();
        if (entityName == null) {
            return null;
        }

        DataMap map = session.getSelectedDataMap();
        if (map == null) {
            return null;
        }

        return map.getObjEntity(entityName);
    }

    void setEntity(ObjEntity entity) {
        NamedQuery query = session.getSelectedQuery();
        if (query instanceof NamedProcedureQuery) {
            ((NamedProcedureQuery) query).setResultEntityName(entity != null ? entity.getName() : null);
            session.fireQueryEvent(QueryEvent.ofChange(this, query));
        }
    }

    private void setQueryComment(String text) {
        NamedQuery query = session.getSelectedQuery();
        if (query == null) {
            return;
        }
        query.setComment(text);
        session.fireQueryEvent(QueryEvent.ofChange(this, query));
    }

    final class ProcedureQueryPropertiesPanel extends RawQueryPropertiesPanel<NamedProcedureQuery> {

        private JComboBox<CapsStrategy> labelCase;

        ProcedureQueryPropertiesPanel(ProjectSession session) {
            super(session, NamedProcedureQuery.class);
        }

        protected PanelBuilder createPanelBuilder() {
            labelCase = new CMUndoableComboBox<>(app.getUndoManager());
            labelCase.setRenderer(new LabelCapsRenderer());
            labelCase.addActionListener(event -> {
                CapsStrategy value = (CapsStrategy) labelCase.getModel().getSelectedItem();
                setQueryProperty(NamedProcedureQuery::getColumnNamesCapitalization,
                        NamedProcedureQuery::setColumnNamesCapitalization, value);
            });

            PanelBuilder builder = super.createPanelBuilder();

            RowSpec[] extraRows = RowSpec.decodeSpecs("$rgap, p, $rgap, p, $rgap, p");
            for (RowSpec extraRow : extraRows) {
                builder.appendRow(extraRow);
            }

            CellConstraints cc = new CellConstraints();
            builder.addLabel("Fetch Offset, Rows:", cc.xy(1, 9));
            builder.add(fetchOffset, cc.xywh(3, 9, 3, 1));
            builder.addLabel("Fetch Limit, Rows:", cc.xy(1, 11));
            builder.add(fetchLimit, cc.xywh(3, 11, 3, 1));
            builder.addLabel("Row Label Case:", cc.xy(1, 13));
            builder.add(labelCase, cc.xywh(3, 13, 5, 1));

            return builder;
        }

        @Override
        public void initFromModel(NamedProcedureQuery query) {
            super.initFromModel(query);

            fetchOffset.setText(String.valueOf(query.getFetchOffset()));
            fetchLimit.setText(String.valueOf(query.getFetchLimit()));

            DefaultComboBoxModel<CapsStrategy> labelCaseModel =
                    new DefaultComboBoxModel<>(LabelCapsRenderer.STRATEGIES);
            CapsStrategy columnNameCapitalization = query.getColumnNamesCapitalization();
            labelCaseModel.setSelectedItem(columnNameCapitalization != null ?
                    columnNameCapitalization : CapsStrategy.DEFAULT);
            labelCase.setModel(labelCaseModel);
        }

        @Override
        protected void setFetchOffset(int fetchOffset) {
            setQueryProperty(NamedProcedureQuery::getFetchOffset, NamedProcedureQuery::setFetchOffset,
                    fetchOffset);
        }

        @Override
        protected void setFetchLimit(int fetchLimit) {
            setQueryProperty(NamedProcedureQuery::getFetchLimit, NamedProcedureQuery::setFetchLimit,
                    fetchLimit);
        }

        protected void setEntity(ObjEntity entity) {
            ProcedureQueryView.this.setEntity(entity);
        }

        public ObjEntity getEntity(NamedProcedureQuery query) {
            return ProcedureQueryView.this.getEntity(query);
        }
    }
}
