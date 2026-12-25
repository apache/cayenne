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
import org.apache.cayenne.modeler.ui.action.PasteAction;

import java.util.List;

/**
 * Paste of several objects at once. Goes to where they are pasted once, instead of going to each of the objects.
 */
public class PasteCompoundUndoableEdit extends CayenneUndoableEdit {

    private final List<PasteUndoableEdit> edits;

    public PasteCompoundUndoableEdit(ProjectSession session, List<PasteUndoableEdit> edits) {
        super(session);
        this.edits = edits;
    }

    @Override
    public void undo() {
        edits.reversed().forEach(PasteUndoableEdit::remove);
        if (edits.getFirst().isPastedToTree()) {
            session.navigator().goTo(edits.getFirst().where());
        }
    }

    @Override
    public void redo() {
        edits.forEach(PasteUndoableEdit::paste);
        globalActions.getAction(PasteAction.class).goToPasted(
                edits.getFirst().where(),
                edits.stream().map(PasteUndoableEdit::content).toList());
    }

    @Override
    public String getPresentationName() {
        return "Paste Objects";
    }
}
