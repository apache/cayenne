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

import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.project.ProjectNode;

import java.util.List;

/**
 * Removal of several objects at once. Goes to their parent once, instead of going to each of the objects.
 */
public class RemoveCompoundUndoableEdit extends CayenneUndoableEdit {

    private final ProjectNode parent;
    private final List<RemoveUndoableEdit> edits;

    public RemoveCompoundUndoableEdit(ProjectSession session, ProjectNode parent, List<RemoveUndoableEdit> edits) {
        super(session);
        this.parent = parent;
        this.edits = edits;
    }

    @Override
    public void undo() {
        edits.reversed().forEach(RemoveUndoableEdit::restore);
        session.navigator().goTo(parent);
    }

    @Override
    public void redo() {
        edits.forEach(RemoveUndoableEdit::remove);
        session.navigator().goTo(parent);
    }

    @Override
    public String getPresentationName() {
        return "Remove Objects";
    }
}
