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
package org.apache.cayenne.modeler.undo;

import org.apache.cayenne.project.Project;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.ui.action.CreateDataMapAction;
import org.apache.cayenne.modeler.ui.action.CreateDbEntityAction;
import org.apache.cayenne.modeler.ui.action.CreateEmbeddableAction;
import org.apache.cayenne.modeler.ui.action.CreateObjEntityAction;
import org.apache.cayenne.modeler.ui.action.CreateProcedureAction;
import org.apache.cayenne.modeler.ui.action.CreateQueryAction;
import org.apache.cayenne.modeler.ui.action.CreateRelationshipAction;
import org.apache.cayenne.modeler.ui.action.RemoveAction;
import org.apache.cayenne.project.ProjectNode;

import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

/**
 * Removal of a single object: a DataMap, or an object of a DataMap.
 */
public class RemoveUndoableEdit extends CayenneUndoableEdit {

    private DataMap map;
    private DbEntity dbEntity;
    private ObjEntity objEntity;
    private NamedQuery query;
    private Procedure procedure;

    private Project project;

    private Embeddable embeddable;

    private final Map<DbEntity, List<DbRelationship>> dbRelationshipMap = new HashMap<>();
    private final Map<ObjEntity, List<ObjRelationship>> objRelationshipMap = new HashMap<>();

    private enum REMOVE_MODE {
        OBJECT_ENTITY, DB_ENTITY, QUERY, PROCEDURE, MAP_FROM_PROJECT, EMBEDDABLE
    }

    private final REMOVE_MODE mode;

    public RemoveUndoableEdit(ProjectSession session, DataMap map) {
        super(session);
        this.project = session.project();
        this.map = map;
        this.mode = REMOVE_MODE.MAP_FROM_PROJECT;
    }

    public RemoveUndoableEdit(ProjectSession session, DataMap map, ObjEntity objEntity) {
        super(session);
        this.map = map;
        this.objEntity = objEntity;
        this.mode = REMOVE_MODE.OBJECT_ENTITY;

        for (ObjEntity ent : map.getObjEntities()) {
            // take a copy since we're going to modify the entity
            for (ObjRelationship relationship : new ArrayList<>(ent.getRelationships())) {
                if (this.objEntity.getName().equals(relationship.getTargetEntityName())) {
                    objRelationshipMap.computeIfAbsent(relationship.getSourceEntity(), k -> new LinkedList<>());
                    objRelationshipMap.get(relationship.getSourceEntity()).add(relationship);
                }
            }
        }
    }

    public RemoveUndoableEdit(ProjectSession session, DataMap map, DbEntity dbEntity) {
        super(session);
        this.map = map;
        this.dbEntity = dbEntity;
        this.mode = REMOVE_MODE.DB_ENTITY;

        for (ObjEntity objEnt : map.getObjEntities()) {
            for (ObjRelationship rel : objEnt.getRelationships()) {
                for (DbRelationship dbRel : rel.getDbRelationships()) {
                    // the name is checked first, as looking up an entity that is already gone is slow
                    if (dbEntity.getName().equals(dbRel.getTargetEntityName())
                            && dbRel.getTargetEntity() == dbEntity) {
                        dbRelationshipMap.computeIfAbsent(dbRel.getSourceEntity(), k -> new LinkedList<>());
                        dbRelationshipMap.get(dbRel.getSourceEntity()).add(dbRel);
                        break;
                    }
                }
            }
        }
    }

    public RemoveUndoableEdit(ProjectSession session, DataMap map, NamedQuery query) {
        super(session);
        this.map = map;
        this.query = query;
        this.mode = REMOVE_MODE.QUERY;
    }

    public RemoveUndoableEdit(ProjectSession session, DataMap map, Procedure procedure) {
        super(session);
        this.map = map;
        this.procedure = procedure;
        this.mode = REMOVE_MODE.PROCEDURE;
    }

    public RemoveUndoableEdit(ProjectSession session, DataMap map, Embeddable embeddable) {
        super(session);
        this.map = map;
        this.embeddable = embeddable;
        this.mode = REMOVE_MODE.EMBEDDABLE;
    }

    @Override
    public String getPresentationName() {
        switch (this.mode) {
            case OBJECT_ENTITY:
                return "Remove Object Entity";
            case DB_ENTITY:
                return "Remove Db Entity";
            case QUERY:
                return "Remove Query";
            case PROCEDURE:
                return "Remove Procedure";
            case MAP_FROM_PROJECT:
                return "Remove DataMap";
            case EMBEDDABLE:
                return "Remove Embeddable";
            default:
                return "Remove";

        }
    }

    @Override
    public void redo() throws CannotRedoException {
        remove();
        session.navigator().leaveRemoved(mode == REMOVE_MODE.MAP_FROM_PROJECT ? project : map, removed());
    }

    @Override
    public void undo() throws CannotUndoException {
        restore();
        session.navigator().goTo(removed());
    }

    private ProjectNode removed() {
        return switch (mode) {
            case OBJECT_ENTITY -> objEntity;
            case DB_ENTITY -> dbEntity;
            case QUERY -> query;
            case PROCEDURE -> procedure;
            case MAP_FROM_PROJECT -> map;
            case EMBEDDABLE -> embeddable;
        };
    }

    /**
     * Removes the object again, with no navigation.
     */
    void remove() {
        RemoveAction action = globalActions.getAction(RemoveAction.class);

        switch (this.mode) {
            case OBJECT_ENTITY:
                action.removeObjEntity(map, objEntity);
                break;
            case DB_ENTITY:
                action.removeDbEntity(map, dbEntity);
                break;
            case QUERY:
                action.removeQuery(map, query);
                break;
            case PROCEDURE:
                action.removeProcedure(map, procedure);
                break;
            case MAP_FROM_PROJECT:
                action.removeDataMap(map);
                break;
            case EMBEDDABLE:
                action.removeEmbeddable(map, embeddable);
                break;
        }
    }

    /**
     * Puts the object back, with no navigation.
     */
    void restore() {

        CreateRelationshipAction relationshipAction = globalActions.getAction(CreateRelationshipAction.class);

        switch (this.mode) {
            case OBJECT_ENTITY: {
                for (Entry<ObjEntity, List<ObjRelationship>> entry : objRelationshipMap.entrySet()) {
                    ObjEntity objEntity = entry.getKey();
                    for (ObjRelationship rel : entry.getValue()) {
                        relationshipAction.addObjRelationship(objEntity, rel);
                    }
                }
                CreateObjEntityAction action = globalActions.getAction(CreateObjEntityAction.class);
                action.addObjEntity(map, objEntity);
                break;
            }
            case DB_ENTITY: {
                for (Entry<DbEntity, List<DbRelationship>> entry : dbRelationshipMap.entrySet()) {
                    DbEntity dbEntity = entry.getKey();
                    for (DbRelationship rel : entry.getValue()) {
                        relationshipAction.addDbRelationship(dbEntity, rel);
                    }
                }
                CreateDbEntityAction action = globalActions.getAction(CreateDbEntityAction.class);
                action.addDbEntity(map, dbEntity);
                break;
            }
            case QUERY: {
                CreateQueryAction action = globalActions.getAction(CreateQueryAction.class);
                action.addQuery(map, query);
                break;
            }
            case PROCEDURE: {
                CreateProcedureAction action = globalActions.getAction(CreateProcedureAction.class);
                action.addProcedure(map, procedure);
                break;
            }
            case MAP_FROM_PROJECT: {
                CreateDataMapAction.addDataMap(this, session, map);
                break;
            }
            case EMBEDDABLE: {
                CreateEmbeddableAction action = globalActions.getAction(CreateEmbeddableAction.class);
                action.addEmbeddable(map, embeddable);
                break;
            }
        }
    }
}
