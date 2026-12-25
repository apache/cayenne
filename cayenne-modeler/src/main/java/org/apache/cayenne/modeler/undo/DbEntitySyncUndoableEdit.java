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

import org.apache.cayenne.dbsync.merge.context.EntityMergeResult;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.modeler.project.ProjectSession;

import javax.swing.undo.CompoundEdit;

public class DbEntitySyncUndoableEdit extends CompoundEdit {

    @Override
    public boolean isInProgress() {
        return false;
    }

    @Override
    public boolean canUndo() {
        return !edits.isEmpty();
    }

    private final ProjectSession session;

    public DbEntitySyncUndoableEdit(ProjectSession session) {
        this.session = session;
    }

    /**
     * Records the changes made to the entity by the sync, in the order they were made.
     */
    public void addEntityChanges(ObjEntity entity, EntityMergeResult changes) {

        if (!changes.removedAttributes().isEmpty()) {
            ObjAttribute[] removed = changes.removedAttributes().toArray(ObjAttribute[]::new);
            addEdit(new RemoveObjAttributeUndoableEdit(session, entity, removed));
        }

        if (!changes.addedAttributes().isEmpty()) {
            ObjAttribute[] added = changes.addedAttributes().toArray(ObjAttribute[]::new);
            addEdit(new CreateObjAttributeUndoableEdit(session, entity, added));
        }

        if (!changes.addedRelationships().isEmpty()) {
            ObjRelationship[] added = changes.addedRelationships().toArray(ObjRelationship[]::new);
            addEdit(new CreateObjRelationshipUndoableEdit(session, entity, added));
        }
    }

    @Override
    public String getRedoPresentationName() {
        return "Redo Db Entity Sync";
    }

    @Override
    public String getUndoPresentationName() {
        return "Undo Db Entity Sync";
    }
}
