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

import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.project.ProjectNode;
import org.apache.cayenne.dbsync.naming.NameBuilder;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.Entity;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.event.display.DbEntityDisplayEvent;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.undo.CreateDbEntityUndoableEdit;

import java.awt.event.ActionEvent;

public class CreateDbEntityAction extends AppAction {

    public CreateDbEntityAction(Application application) {
        super(application, "Create DbEntity");
    }

    @Override
    public String getIconName() {
        return "icon-dbentity.png";
    }

    /**
     * Creates new DbEntity, adds it to the current DataMap, fires DbEntityEvent and DbEntityDisplayEvent.
     */
    public void performAction(ActionEvent e) {
        ProjectSession session = getProjectSession();
        DataMap map = session.getSelectedDataMap();
        DbEntity entity = new DbEntity();
        entity.setName(NameBuilder.of(entity, map).build());
        entity.setCatalog(map.getDefaultCatalog());
        entity.setSchema(map.getDefaultSchema());
        addDbEntity(map, entity);
        session.displayDbEntity(new DbEntityDisplayEvent(
                session.project(), map, entity, true, false, false, null, EditorHighlights.NONE));

        app.getUndoManager().addEdit(new CreateDbEntityUndoableEdit(session, map, entity));
    }

    /**
     * Adds a DbEntity to a DataMap, with no navigation to it.
     */
    public void addDbEntity(DataMap map, DbEntity entity) {
        map.addDbEntity(entity);
        getProjectSession().fireDbEntityEvent(DbEntityEvent.ofAdd(this, entity));
    }

    /**
     * Returns <code>true</code> if path contains a DataMap object.
     */
    @Override
    public boolean enableForPath(ProjectNode object) {
        if (object == null) {
            return false;
        }

        return ((Entity<?, ?, ?>) object).getDataMap() != null;
    }
}
