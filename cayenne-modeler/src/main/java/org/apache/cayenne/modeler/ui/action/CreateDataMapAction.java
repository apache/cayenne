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
import org.apache.cayenne.project.Project;
import org.apache.cayenne.dbsync.naming.NameBuilder;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.event.display.DataMapDisplayEvent;
import org.apache.cayenne.modeler.event.model.DataMapEvent;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.undo.CreateDataMapUndoableEdit;

import java.awt.event.ActionEvent;

/**
 * Action that creates new DataMap in the project.
 */
public class CreateDataMapAction extends AppAction {
    
    /**
     * Adds a new DataMap to the project. Unlike {@link #addDataMap(Object, ProjectSession, DataMap)}, that also
     * restores a DataMap on undo, starts with no preferences, even if a deleted DataMap had the same name.
     */
    public static void addNewDataMap(Object src, ProjectSession session, DataMap map) {
        map.setProject(session.project());
        session.app().getPrefsManager().clearDataMapPrefs(map);
        addDataMap(src, session, map);
    }

    /**
     * Adds a DataMap to the project, with no navigation to it.
     */
    public static void addDataMap(Object src, ProjectSession session, DataMap map) {

        Project project = session.project();
        map.setProject(project);
        project.getDataMaps().add(map);

        session.fireDataMapEvent(DataMapEvent.ofAdd(src, map));
    }

    public CreateDataMapAction(Application application) {
        super(application, "Create DataMap");
    }

    @Override
    public String getIconName() {
        return "icon-datamap.png";
    }

    public void performAction(ActionEvent e) {

        ProjectSession session = getProjectSession();
        Project project = session.project();

        DataMap map = new DataMap();
        map.setName(NameBuilder.of(map, project).build());
        addNewDataMap(this, session, map);
        session.displayDataMap(new DataMapDisplayEvent(project, map, true, false, null, EditorHighlights.NONE));

        app.getUndoManager().addEdit(new CreateDataMapUndoableEdit(session, project, map));
    }

    /**
     * Returns <code>true</code> if path contains a DataDomain object.
     */
    @Override
    public boolean enableForPath(ProjectNode object) {
        if (object == null) {
            return false;
        }

        return object instanceof Project;
    }
}
