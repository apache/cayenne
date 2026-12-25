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

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.modeler.ui.action.CreateProcedureAction;
import org.apache.cayenne.modeler.ui.action.RemoveAction;
import org.apache.cayenne.modeler.project.ProjectSession;

public class CreateProcedureUndoableEdit extends CayenneUndoableEdit {

    private DataMap map;
    private Procedure procedure;

    public CreateProcedureUndoableEdit(ProjectSession session, DataMap map, Procedure procedure) {
        super(session);
        this.map = map;
        this.procedure = procedure;
    }

    @Override
    public String getPresentationName() {
        return "Create Stored Procedure";
    }

    @Override
    public void redo() throws CannotRedoException {
        CreateProcedureAction action = globalActions
                .getAction(CreateProcedureAction.class);
        action.addProcedure(map, procedure);
        session.navigator().goTo(procedure);
    }

    @Override
    public void undo() throws CannotUndoException {
        RemoveAction action = globalActions.getAction(RemoveAction.class);
        action.removeProcedure(map, procedure);
        session.navigator().leaveRemoved(map, procedure);
    }
}
