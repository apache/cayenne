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

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.action.ModelerDbImportAction;

import javax.swing.JOptionPane;
import java.awt.event.ActionEvent;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Runs DB import for the DataMaps selected in the project tree, or all DataMaps of a selected project. DataMaps
 * without a DB import configuration are skipped.
 */
public class RunDbImportAction extends AppAction {

    private final ModelerDbImportAction dbImportAction;

    public RunDbImportAction(Application application) {
        super(application, "Run DB Import");
        this.dbImportAction = new ModelerDbImportAction(application);
    }

    @Override
    public String getIconName() {
        return "icon-dbi-runImport.png";
    }


    @Override
    public void performAction(ActionEvent e) {
        Set<DataMap> dataMaps = new LinkedHashSet<>();
        for (DataMap dataMap : getProjectSession().getSelectedDataMaps()) {
            if (dataMap.getDbImport() != null) {
                dataMaps.add(dataMap);
            }
        }

        if (dataMaps.isEmpty()) {
            JOptionPane.showMessageDialog(
                    app.getFrame(),
                    "No DB Import configuration in the selected DataMaps. "
                            + "Configure it on the DataMap \"DB Import\" tab.");
            return;
        }

        app.getFrame().getDbImportResultDialog().setGlobalImport(dataMaps.size() > 1);
        dbImportAction.performAction(dataMaps);
    }
}
