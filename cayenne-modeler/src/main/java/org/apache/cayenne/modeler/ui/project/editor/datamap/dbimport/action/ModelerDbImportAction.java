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

package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.action;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.pref.dbconnector.DBConnector;
import org.apache.cayenne.modeler.ui.action.DBConnectionAwareAction;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.changes.DbImportChangesPanel;

import java.awt.event.ActionEvent;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Imports the DB structure. The changes that it finds are shown in the dock, and the user applies them to the DataMap
 * from there.
 */
public class ModelerDbImportAction extends DBConnectionAwareAction {

    private static final String ACTION_NAME = "Reengineer Database Schema";
    private static final String ICON_NAME = "icon-dbi-runImport.png";
    private static final String DIALOG_TITLE = "Reengineer DB Schema: Connect to Database";

    public ModelerDbImportAction(Application application) {
        super(ACTION_NAME, application);
    }

    @Override
    public String getIconName() {
        return ICON_NAME;
    }

    public void performAction(Collection<DataMap> dataMaps) {
        Map<DataMap, DBConnector> connectors = new LinkedHashMap<>();
        for (DataMap dataMap : dataMaps) {
            DBConnector connector = getConnector(DIALOG_TITLE, dataMap);
            if (connector != null) {
                connectors.put(dataMap, connector);
            }
        }

        if (!connectors.isEmpty()) {
            DbImportChangesPanel.run(app, connectors);
        }
    }

    @Override
    public void performAction(ActionEvent event) {
        performAction(List.of(getProjectSession().getSelectedDataMap()));
    }
}
