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

import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;

import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.ui.action.CreateAttributeAction;
import org.apache.cayenne.modeler.ui.action.RemoveAttributeAction;

import java.util.List;

public class RemoveDbAttributeUndoableEdit extends BaseRemovePropertyUndoableEdit {

    private final DbAttribute[] attributes;

    public RemoveDbAttributeUndoableEdit(ProjectSession session, DbEntity entity, DbAttribute[] attributes) {
        super(session);
        this.dbEntity = entity;
        this.attributes = attributes;
    }

    @Override
    public void redo() throws CannotRedoException {
        RemoveAttributeAction action = globalActions.getAction(RemoveAttributeAction.class);
        action.removeDbAttributes(dbEntity.getDataMap(), dbEntity, attributes);
        focusDBEntity();
    }

    @Override
    public void undo() throws CannotUndoException {
        CreateAttributeAction action = globalActions.getAction(CreateAttributeAction.class);
        for (DbAttribute attr : attributes) {
            action.addDbAttribute(dbEntity, attr);
        }
        session.navigateToAll(dbEntity, List.of(attributes));
    }

    @Override
    public String getPresentationName() {
        return (attributes.length > 1) ? "Remove DbAttributes" : "Remove DbAttribute";
    }
}
