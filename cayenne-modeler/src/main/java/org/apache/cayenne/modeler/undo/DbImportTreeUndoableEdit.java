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

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.tree.DbImportTreeNode;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbImportTree;
import org.apache.cayenne.project.dbimport.DbImport;

import javax.swing.undo.AbstractUndoableEdit;
import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;
import java.util.List;

public class DbImportTreeUndoableEdit extends AbstractUndoableEdit {

    private DbImport previousDbImport;
    private DbImport nextDbImport;
    private DbImportTree tree;
    private ProjectSession session;
    private DataMap dataMap;

    public DbImportTreeUndoableEdit(DbImport previousDbImport, DbImport nextDbImport,
                                    DbImportTree tree, ProjectSession session, DataMap dataMap) {
        this.tree = tree;
        this.previousDbImport = previousDbImport;
        this.nextDbImport = nextDbImport;
        this.session = session;
        this.dataMap = dataMap;
    }

    @Override
    public boolean canRedo() {
        return true;
    }

    @Override
    public void redo() throws CannotRedoException {
        apply(nextDbImport);
    }

    @Override
    public void undo() throws CannotUndoException {
        apply(previousDbImport);
    }

    private void apply(DbImport snapshot) {
        // the snapshot must stay intact for the next undo or redo, while the live settings are edited in place
        DbImport dbImport = new DbImport(snapshot);

        // the tree shows the settings of the selected DataMap, that may be another one by now, or none
        boolean shown = session.getSelectedDataMap() == dataMap;
        if (shown) {
            tree.stopEditing();
        }

        dataMap.setDbImport(dbImport);
        session.setDirty(true);

        if (shown) {
            tree.setDbImport(dbImport);
            List<DbImportTreeNode> list = tree.getTreeExpandList();
            tree.translateDbImportToTree(dbImport, false);
            tree.expandTree(list);
        }
    }
}
