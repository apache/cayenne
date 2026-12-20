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
package org.apache.cayenne.modeler.ui.project.validator;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.EmbeddableAttribute;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.ProcedureParameter;
import org.apache.cayenne.modeler.event.display.DataMapDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbAttributeDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbRelationshipDisplayEvent;
import org.apache.cayenne.modeler.event.display.DisplayEvent;
import org.apache.cayenne.modeler.event.display.EmbeddableAttributeDisplayEvent;
import org.apache.cayenne.modeler.event.display.EmbeddableDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjAttributeDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjRelationshipDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProcedureDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProcedureParameterDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProjectDisplayEvent;
import org.apache.cayenne.modeler.event.display.QueryDisplayEvent;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.project.validation.ValidationState;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.projecttools.validation.Inspection;
import org.apache.cayenne.validation.ValidationFailure;

/**
 * Displays the object of a validation failure in its editor. The display event carries the inspection of the failure,
 * so that the editor goes to the tab, row or field that the inspection checks. A member, such as an attribute, is
 * displayed after its owner.
 */
public final class ValidationDisplayHandler {

    private ValidationDisplayHandler() {
    }

    /**
     * Displays the source of the failure, going to the tab, row or field that its inspection checks.
     */
    public static void display(ProjectSession session, Object eventSource, ValidationFailure failure) {
        display(session, eventSource, failure.getSource(), ValidationState.inspectionOf(failure));
    }

    /**
     * Displays a project object, such as an entity, a member of it or a DataMap.
     */
    public static void displayObject(ProjectSession session, Object eventSource, Object object) {
        display(session, eventSource, object, null);
    }

    private static void display(ProjectSession session, Object eventSource, Object object, Inspection inspection) {
        Project project = session.project();

        switch (object) {
            case ObjAttribute a when a.getEntity() instanceof ObjEntity e -> {
                session.displayObjEntity(new ObjEntityDisplayEvent(eventSource, project, e.getDataMap(), e));
                session.displayObjAttribute(
                        with(new ObjAttributeDisplayEvent(eventSource, project, e.getDataMap(), e, a), inspection));
            }
            case DbAttribute a when a.getEntity() instanceof DbEntity e -> {
                session.displayDbEntity(new DbEntityDisplayEvent(eventSource, project, e.getDataMap(), e));
                session.displayDbAttribute(
                        with(new DbAttributeDisplayEvent(eventSource, project, e.getDataMap(), e, a), inspection));
            }
            case ObjRelationship r when r.getSourceEntity() instanceof ObjEntity e -> {
                session.displayObjEntity(new ObjEntityDisplayEvent(eventSource, project, e.getDataMap(), e));
                session.displayObjRelationship(
                        with(new ObjRelationshipDisplayEvent(eventSource, project, e.getDataMap(), e, r), inspection));
            }
            case DbRelationship r when r.getSourceEntity() instanceof DbEntity e -> {
                session.displayDbEntity(new DbEntityDisplayEvent(eventSource, project, e.getDataMap(), e));
                session.displayDbRelationship(
                        with(new DbRelationshipDisplayEvent(eventSource, project, e.getDataMap(), e, r), inspection));
            }
            case EmbeddableAttribute a when a.getEmbeddable() != null -> {
                Embeddable e = a.getEmbeddable();
                session.displayEmbeddable(new EmbeddableDisplayEvent(eventSource, project, e.getDataMap(), e));
                session.displayEmbeddableAttribute(with(
                        new EmbeddableAttributeDisplayEvent(eventSource, project, e.getDataMap(), e, a), inspection));
            }
            case ProcedureParameter p when p.getProcedure() != null -> {
                Procedure procedure = p.getProcedure();
                session.displayProcedure(
                        new ProcedureDisplayEvent(eventSource, project, procedure.getDataMap(), procedure));
                session.displayProcedureParameter(with(new ProcedureParameterDisplayEvent(
                        eventSource, project, procedure.getDataMap(), procedure, p), inspection));
            }
            case ObjEntity e -> session.displayObjEntity(
                    with(new ObjEntityDisplayEvent(eventSource, project, e.getDataMap(), e), inspection));
            case DbEntity e -> session.displayDbEntity(
                    with(new DbEntityDisplayEvent(eventSource, project, e.getDataMap(), e), inspection));
            case Embeddable e -> session.displayEmbeddable(
                    with(new EmbeddableDisplayEvent(eventSource, project, e.getDataMap(), e), inspection));
            case Procedure p -> session.displayProcedure(
                    with(new ProcedureDisplayEvent(eventSource, project, p.getDataMap(), p), inspection));
            case NamedQuery q -> session.displayQuery(
                    with(new QueryDisplayEvent(eventSource, project, q.getDataMap(), q), inspection));
            case DataMap m -> session.displayDataMap(
                    with(new DataMapDisplayEvent(eventSource, project, m), inspection));
            case Project p -> session.displayProject(new ProjectDisplayEvent(eventSource, p));
            default -> {
                // not a displayed object, or a member removed from its owner
            }
        }
    }

    private static <E extends DisplayEvent> E with(E event, Inspection inspection) {
        event.setInspection(inspection);
        return event;
    }
}
