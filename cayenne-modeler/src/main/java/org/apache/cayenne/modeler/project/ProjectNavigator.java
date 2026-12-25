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
package org.apache.cayenne.modeler.project;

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
import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.modeler.event.display.EditorPart;
import org.apache.cayenne.modeler.event.display.EmbeddableAttributeDisplayEvent;
import org.apache.cayenne.modeler.event.display.EmbeddableDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjAttributeDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjRelationshipDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProcedureDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProcedureParameterDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProjectDisplayEvent;
import org.apache.cayenne.modeler.event.display.QueryDisplayEvent;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectNode;

/**
 * Goes to any object of the open project: selects it in the project tree and opens its editor. A member, such as an
 * attribute, is shown in the editor of its owner, that scrolls to the table row of the member. This is the way to
 * navigate to an object from the other parts of the UI, such as search results, problems or links.
 */
public class ProjectNavigator {

    private final ProjectSession session;

    ProjectNavigator(ProjectSession session) {
        this.session = session;
    }

    /**
     * Goes to a project object. Does nothing if the object is null, or is no longer in the project.
     */
    public void goTo(Object object) {
        goTo(object, null, EditorHighlights.NONE);
    }

    /**
     * Goes to a part of the editor of a project object: a tab, a table cell or a field. Does nothing if the object is
     * null, or is no longer in the project.
     *
     * @param editorPart the part to go to, or null to go to the object itself
     * @param highlights what to highlight in the editor of the object, or of its owner if the object is a member
     */
    public void goTo(Object object, EditorPart editorPart, EditorHighlights highlights) {
        Project project = session.project();

        switch (ProjectObjects.current(project, object)) {
            case ObjAttribute a when a.getEntity() instanceof ObjEntity e -> {
                session.displayObjEntity(
                        revealing(new ObjEntityDisplayEvent(this, project, e.getDataMap(), e), null, highlights));
                session.displayObjAttribute(
                        revealing(new ObjAttributeDisplayEvent(this, project, e.getDataMap(), e, a),
                                editorPart,
                                highlights));
            }
            case DbAttribute a when a.getEntity() instanceof DbEntity e -> {
                session.displayDbEntity(
                        revealing(new DbEntityDisplayEvent(this, project, e.getDataMap(), e), null, highlights));
                session.displayDbAttribute(
                        revealing(new DbAttributeDisplayEvent(this, project, e.getDataMap(), e, a),
                                editorPart,
                                highlights));
            }
            case ObjRelationship r when r.getSourceEntity() instanceof ObjEntity e -> {
                session.displayObjEntity(
                        revealing(new ObjEntityDisplayEvent(this, project, e.getDataMap(), e), null, highlights));
                session.displayObjRelationship(
                        revealing(new ObjRelationshipDisplayEvent(this, project, e.getDataMap(), e, r),
                                editorPart,
                                highlights));
            }
            case DbRelationship r when r.getSourceEntity() instanceof DbEntity e -> {
                session.displayDbEntity(
                        revealing(new DbEntityDisplayEvent(this, project, e.getDataMap(), e), null, highlights));
                session.displayDbRelationship(
                        revealing(new DbRelationshipDisplayEvent(this, project, e.getDataMap(), e, r),
                                editorPart,
                                highlights));
            }
            case EmbeddableAttribute a when a.getEmbeddable() != null -> {
                Embeddable e = a.getEmbeddable();
                session.displayEmbeddable(
                        revealing(new EmbeddableDisplayEvent(this, project, e.getDataMap(), e), null, highlights));
                session.displayEmbeddableAttribute(
                        revealing(new EmbeddableAttributeDisplayEvent(this, project, e.getDataMap(), e, a),
                                editorPart,
                                highlights));
            }
            case ProcedureParameter p when p.getProcedure() != null -> {
                Procedure procedure = p.getProcedure();
                session.displayProcedure(
                        revealing(new ProcedureDisplayEvent(this, project, procedure.getDataMap(), procedure),
                                null,
                                highlights));
                session.displayProcedureParameter(
                        revealing(new ProcedureParameterDisplayEvent(
                                        this, project, procedure.getDataMap(), procedure, p),
                                editorPart,
                                highlights));
            }
            case ObjEntity e -> session.displayObjEntity(
                    revealing(new ObjEntityDisplayEvent(this, project, e.getDataMap(), e), editorPart, highlights));
            case DbEntity e -> session.displayDbEntity(
                    revealing(new DbEntityDisplayEvent(this, project, e.getDataMap(), e), editorPart, highlights));
            case Embeddable e -> session.displayEmbeddable(
                    revealing(new EmbeddableDisplayEvent(this, project, e.getDataMap(), e), editorPart, highlights));
            case Procedure p -> session.displayProcedure(
                    revealing(new ProcedureDisplayEvent(this, project, p.getDataMap(), p), editorPart, highlights));
            case NamedQuery q -> session.displayQuery(
                    revealing(new QueryDisplayEvent(this, project, q.getDataMap(), q), editorPart, highlights));
            case DataMap m -> session.displayDataMap(
                    revealing(new DataMapDisplayEvent(this, project, m), editorPart, highlights));
            case Project p -> session.displayProject(new ProjectDisplayEvent(this, p));
            case null, default -> {
                // removed from the project, or not a displayed object
            }
        }
    }

    /**
     * Goes to the neighbor of an object that was just removed, if that object, or something in it, is still open.
     *
     * @param parent  the project or the DataMap the object was in
     * @param removed the removed object
     */
    public void leaveRemoved(ProjectNode parent, ProjectNode removed) {
        if (session.getSelectedObject() == removed || session.getSelectedDataMap() == removed) {
            goTo(ProjectObjects.neighborOf(parent, removed));
        }
    }

    private static <E extends DisplayEvent> E revealing(E event, EditorPart editorPart, EditorHighlights highlights) {
        event.reveal(editorPart, highlights);
        return event;
    }
}
