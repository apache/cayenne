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
package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport;

import javax.swing.undo.AbstractUndoableEdit;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.project.dbimport.DbImport;

/**
 * An edit of the DB import filters of a DataMap, undone by restoring a snapshot of the whole DbImport config.
 */
class DbImportFiltersEdit extends AbstractUndoableEdit {

    private final DbImport before;
    private final DbImport after;
    private final DataMap dataMap;
    private final ProjectSession session;
    private final DbImportTab tab;

    DbImportFiltersEdit(DbImport before, DbImport after, DataMap dataMap, ProjectSession session, DbImportTab tab) {
        this.before = before;
        this.after = after;
        this.dataMap = dataMap;
        this.session = session;
        this.tab = tab;
    }

    @Override
    public String getPresentationName() {
        return "Edit DB Import Filters";
    }

    @Override
    public void undo() {
        super.undo();
        apply(before);
    }

    @Override
    public void redo() {
        super.redo();
        apply(after);
    }

    private void apply(DbImport snapshot) {
        // the snapshot must stay intact for the next undo or redo, while the live config is edited in place
        dataMap.setDbImport(new DbImport(snapshot));
        session.setDirty(true);

        // the tab shows the selected DataMap, that may be another one by now
        if (session.getSelectedDataMap() == dataMap) {
            tab.showDataMap(dataMap);
        }
    }
}
