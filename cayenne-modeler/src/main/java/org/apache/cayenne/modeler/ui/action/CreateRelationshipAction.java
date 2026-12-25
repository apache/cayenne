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

package org.apache.cayenne.modeler.ui.action;

import org.apache.cayenne.dbsync.merge.context.EntityMergeSupport;
import org.apache.cayenne.project.ProjectNode;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.Entity;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.map.Relationship;
import org.apache.cayenne.modeler.event.model.ObjRelationshipEvent;
import org.apache.cayenne.modeler.event.model.DbRelationshipEvent;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.ui.dbrelationship.DbRelationshipDialog;
import org.apache.cayenne.modeler.ui.project.editor.objentity.relinfo.ObjRelationshipInfoDialog;
import org.apache.cayenne.modeler.event.display.DbRelationshipDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjRelationshipDisplayEvent;

import java.awt.event.ActionEvent;

public class CreateRelationshipAction extends AppAction {

    /**
     * Fires events when a obj rel was added
     */
    static void fireObjRelationshipEvent(Object src, ProjectSession session, ObjEntity objEntity,
                                         ObjRelationship rel) {

        session.fireObjRelationshipEvent(ObjRelationshipEvent.ofAdd(src, rel, objEntity));

        Project project = session.project();
        ObjRelationshipDisplayEvent rde = new ObjRelationshipDisplayEvent(src, project, session.getSelectedDataMap(), objEntity, rel);

        session.displayObjRelationship(rde);
    }

    /**
     * Fires events when a db rel was added
     */
    static void fireDbRelationshipEvent(Object src, ProjectSession session, DbEntity dbEntity, DbRelationship rel) {

        session.fireDbRelationshipEvent(DbRelationshipEvent.ofAdd(src, rel, dbEntity));

        Project project = session.project();
        DbRelationshipDisplayEvent rde = new DbRelationshipDisplayEvent(src, project, session.getSelectedDataMap(), dbEntity, rel);

        session.displayDbRelationship(rde);
    }

    public CreateRelationshipAction(Application application) {
        super(application, "Create Relationship");
    }

    @Override
    public String getIconName() {
        return "icon-relationship.png";
    }

    /**
     * @see AppAction#performAction(ActionEvent)
     */
    @Override
    public void performAction(ActionEvent e) {
        ObjEntity objEnt = getProjectSession().getSelectedObjEntity();
        if (objEnt != null) {

            if (ObjRelationshipInfoDialog.canMap(objEnt, app.getFrame())) {
                new ObjRelationshipInfoDialog(getProjectSession(), app.getFrame())
                        .createRelationship(objEnt)
                        .open();
            }

        } else {
            DbEntity dbEnt = getProjectSession().getSelectedDbEntity();
            if (dbEnt != null) {

                DbRelationshipDialog.openForCreate(getProjectSession(), app.getFrame(), dbEnt);
            }
        }
    }

    /**
     * Adds an ObjRelationship to an entity, with no navigation to it.
     */
    public void addObjRelationship(ObjEntity objEntity, ObjRelationship rel) {
        rel.setSourceEntity(objEntity);
        objEntity.addRelationship(rel);
        getProjectSession().fireObjRelationshipEvent(ObjRelationshipEvent.ofAdd(this, rel, objEntity));
    }

    /**
     * Adds a DbRelationship to an entity, with no navigation to it.
     */
    public void addDbRelationship(DbEntity dbEntity, DbRelationship rel) {
        dbEntity.addRelationship(rel);
        getProjectSession().fireDbRelationshipEvent(DbRelationshipEvent.ofAdd(this, rel, dbEntity));
    }

    public void createObjRelationship(ObjEntity objEntity, ObjRelationship rel) {
        ProjectSession session = getProjectSession();

        rel.setSourceEntity(objEntity);
        rel.setDeleteRule(EntityMergeSupport.defaultDeleteRule(rel));

        objEntity.addRelationship(rel);
        fireObjRelationshipEvent(this, session, objEntity, rel);
    }

    public void createDbRelationship(DbEntity dbEntity, DbRelationship rel) {
        ProjectSession session = getProjectSession();
        dbEntity.addRelationship(rel);

        fireDbRelationshipEvent(this, session, dbEntity, rel);
    }

    /**
     * Returns <code>true</code> if path contains an Entity object.
     */
    @Override
    public boolean enableForPath(ProjectNode object) {
        if (object == null) {
            return false;
        }

        if (object instanceof Relationship<?, ?, ?> relationship) {
            return relationship.getSourceEntity() != null;
        }

        return false;
    }
}
