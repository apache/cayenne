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
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.modeler.event.model.EmbeddableEvent;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.event.display.EmbeddableDisplayEvent;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.undo.CreateEmbeddableUndoableEdit;

import java.awt.event.ActionEvent;

public class CreateEmbeddableAction extends AppAction {

    public CreateEmbeddableAction(Application application) {
        super(application, "Create Embeddable");
    }

    @Override
    public String getIconName() {
        return "icon-new_embeddable.png";
    }

    @Override
    public void performAction(ActionEvent e) {
        ProjectSession session = getProjectSession();
        DataMap dataMap = session.getSelectedDataMap();

        Embeddable embeddable = new Embeddable();
        String baseName = NameBuilder.of(embeddable, dataMap).build();
        String nameWithPackage = dataMap.getNameWithDefaultPackage(baseName);
        embeddable.setClassName(nameWithPackage);
        addEmbeddable(dataMap, embeddable);
        session.displayEmbeddable(new EmbeddableDisplayEvent(
                session.project(), dataMap, embeddable, true, false, null, EditorHighlights.NONE));

        app.getUndoManager().addEdit(new CreateEmbeddableUndoableEdit(session, dataMap, embeddable));
    }

    /**
     * Adds an Embeddable to a DataMap, with no navigation to it.
     */
    public void addEmbeddable(DataMap dataMap, Embeddable embeddable) {
        dataMap.addEmbeddable(embeddable);
        getProjectSession().fireEmbeddableEvent(EmbeddableEvent.ofAdd(this, embeddable), dataMap);
    }

    /**
     * Returns <code>true</code> if path contains a DataMap object.
     */
    @Override
    public boolean enableForPath(ProjectNode object) {
        if (object == null) {
            return false;
        }

        if (object instanceof ObjEntity entity) {
            return entity.getDataMap() != null;
        }

        return false;
    }
}
