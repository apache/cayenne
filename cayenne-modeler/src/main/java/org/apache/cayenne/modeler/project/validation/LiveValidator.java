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
package org.apache.cayenne.modeler.project.validation;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import javax.swing.SwingUtilities;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.event.model.DataMapEvent;
import org.apache.cayenne.modeler.event.model.DataMapListener;
import org.apache.cayenne.modeler.event.model.DbAttributeEvent;
import org.apache.cayenne.modeler.event.model.DbAttributeListener;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.event.model.DbEntityListener;
import org.apache.cayenne.modeler.event.model.DbRelationshipEvent;
import org.apache.cayenne.modeler.event.model.DbRelationshipListener;
import org.apache.cayenne.modeler.event.model.EmbeddableAttributeEvent;
import org.apache.cayenne.modeler.event.model.EmbeddableAttributeListener;
import org.apache.cayenne.modeler.event.model.EmbeddableEvent;
import org.apache.cayenne.modeler.event.model.EmbeddableListener;
import org.apache.cayenne.modeler.event.model.ObjAttributeEvent;
import org.apache.cayenne.modeler.event.model.ObjAttributeListener;
import org.apache.cayenne.modeler.event.model.ObjEntityEvent;
import org.apache.cayenne.modeler.event.model.ObjEntityListener;
import org.apache.cayenne.modeler.event.model.ObjRelationshipEvent;
import org.apache.cayenne.modeler.event.model.ObjRelationshipListener;
import org.apache.cayenne.modeler.event.model.ProcedureEvent;
import org.apache.cayenne.modeler.event.model.ProcedureListener;
import org.apache.cayenne.modeler.event.model.ProcedureParameterEvent;
import org.apache.cayenne.modeler.event.model.ProcedureParameterListener;
import org.apache.cayenne.modeler.event.model.QueryEvent;
import org.apache.cayenne.modeler.event.model.QueryListener;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.service.validator.ConfigurableProjectValidator;
import org.apache.cayenne.project.ProjectNode;
import org.apache.cayenne.validation.ValidationResult;

/**
 * Re-checks the object open in the editor when it or one of its members changes, stores the result in the
 * {@link ValidationState}, and highlights the problems in the editor. The changes of other objects are ignored, so that
 * bulk changes, such as a DB import, cause no checks. The added and removed entities, embeddables, procedures and
 * queries are ignored too, as they are not the open object at the time. Several changes made by one edit are checked
 * once.
 */
public class LiveValidator implements DataMapListener, ObjEntityListener, ObjAttributeListener,
        ObjRelationshipListener, DbEntityListener, DbAttributeListener, DbRelationshipListener, EmbeddableListener,
        EmbeddableAttributeListener, ProcedureListener, ProcedureParameterListener, QueryListener {

    private final ProjectSession session;
    private final ConfigurableProjectValidator validator;
    private final ValidationState state;
    private final Set<Object> pending;

    public LiveValidator(ProjectSession session, ConfigurableProjectValidator validator, ValidationState state) {
        this.session = session;
        this.validator = validator;
        this.state = state;
        this.pending = Collections.newSetFromMap(new IdentityHashMap<>());
    }

    /**
     * Subscribes to the model events of the session.
     */
    public void listen() {
        session.addDataMapListener(this);
        session.addObjEntityListener(this);
        session.addObjAttributeListener(this);
        session.addObjRelationshipListener(this);
        session.addDbEntityListener(this);
        session.addDbAttributeListener(this);
        session.addDbRelationshipListener(this);
        session.addEmbeddableListener(this);
        session.addEmbeddableAttributeListener(this);
        session.addProcedureListener(this);
        session.addProcedureParameterListener(this);
        session.addQueryListener(this);
    }

    // checks the owner later, once per edit, if it is the open object
    private void changed(Object owner) {
        if (owner == null || owner != session.getSelectedObject() || !pending.add(owner)) {
            return;
        }

        SwingUtilities.invokeLater(() -> {
            pending.remove(owner);

            // the editor may have moved on to another object in the meantime
            if (owner == session.getSelectedObject()) {
                check(owner);
            }
        });
    }

    private void check(Object owner) {
        ValidationResult result = owner instanceof DataMap map
                ? validator.validateOwnFields(map)
                : validator.validate((ProjectNode) owner);
        state.setLiveResult(owner, result.getFailures());
        session.displayHighlights(new ProblemHighlights(state, owner));
    }

    @Override
    public void dataMapChanged(DataMapEvent e) {
        changed(e.getDataMap());
    }

    @Override
    public void dataMapAdded(DataMapEvent e) {
    }

    @Override
    public void dataMapRemoved(DataMapEvent e) {
    }

    @Override
    public void objEntityChanged(ObjEntityEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void objEntityAdded(ObjEntityEvent e) {
    }

    @Override
    public void objEntityRemoved(ObjEntityEvent e) {
    }

    @Override
    public void objAttributeChanged(ObjAttributeEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void objAttributeAdded(ObjAttributeEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void objAttributeRemoved(ObjAttributeEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void objRelationshipChanged(ObjRelationshipEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void objRelationshipAdded(ObjRelationshipEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void objRelationshipRemoved(ObjRelationshipEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void dbEntityChanged(DbEntityEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void dbEntityAdded(DbEntityEvent e) {
    }

    @Override
    public void dbEntityRemoved(DbEntityEvent e) {
    }

    @Override
    public void dbAttributeChanged(DbAttributeEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void dbAttributeAdded(DbAttributeEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void dbAttributeRemoved(DbAttributeEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void dbRelationshipChanged(DbRelationshipEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void dbRelationshipAdded(DbRelationshipEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void dbRelationshipRemoved(DbRelationshipEvent e) {
        changed(e.getEntity());
    }

    @Override
    public void embeddableChanged(EmbeddableEvent e, DataMap map) {
        changed(e.getEmbeddable());
    }

    @Override
    public void embeddableAdded(EmbeddableEvent e, DataMap map) {
    }

    @Override
    public void embeddableRemoved(EmbeddableEvent e, DataMap map) {
    }

    @Override
    public void embeddableAttributeChanged(EmbeddableAttributeEvent e) {
        changed(e.getEmbeddable());
    }

    @Override
    public void embeddableAttributeAdded(EmbeddableAttributeEvent e) {
        changed(e.getEmbeddable());
    }

    @Override
    public void embeddableAttributeRemoved(EmbeddableAttributeEvent e) {
        changed(e.getEmbeddable());
    }

    @Override
    public void procedureChanged(ProcedureEvent e) {
        changed(e.getProcedure());
    }

    @Override
    public void procedureAdded(ProcedureEvent e) {
    }

    @Override
    public void procedureRemoved(ProcedureEvent e) {
    }

    @Override
    public void procedureParameterChanged(ProcedureParameterEvent e) {
        changed(e.getParameter().getProcedure());
    }

    @Override
    public void procedureParameterAdded(ProcedureParameterEvent e) {
        changed(e.getParameter().getProcedure());
    }

    @Override
    public void procedureParameterRemoved(ProcedureParameterEvent e) {
        changed(e.getParameter().getProcedure());
    }

    @Override
    public void queryChanged(QueryEvent e) {
        changed(e.getQuery());
    }

    @Override
    public void queryAdded(QueryEvent e) {
    }

    @Override
    public void queryRemoved(QueryEvent e) {
    }
}
