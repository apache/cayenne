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

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.gen.CgenConfigList;
import org.apache.cayenne.gen.CgenConfiguration;
import org.apache.cayenne.gen.ClassGenerationAction;
import org.apache.cayenne.gen.ClassGenerationActionFactory;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.project.CgenOps;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.helpers.NOPLogger;

import javax.swing.JOptionPane;
import java.awt.event.ActionEvent;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Runs class generation for the DataMaps selected in the project tree, or all DataMaps of a selected project, using
 * each DataMap's stored cgen configurations, or the default configuration if it has none. Enabled only for a saved
 * project, as the output directories are resolved against the project location.
 */
public class RunCgenAction extends AppAction {

    private static final Logger LOGGER = LoggerFactory.getLogger(RunCgenAction.class);

    public RunCgenAction(Application application) {
        super(application, "Generate Classes");
    }

    @Override
    public String getIconName() {
        return "icon-gen_java.png";
    }

    // class generation needs a saved project, as the output directories are resolved against the project location
    @Override
    public boolean isEnabled() {
        return super.isEnabled() && getCurrentProject() != null && getCurrentProject().getLocation() != null;
    }

    @Override
    public void performAction(ActionEvent e) {
        ProjectSession session = getProjectSession();
        List<DataMap> dataMaps = session.getSelectedDataMaps();
        if (dataMaps.isEmpty()) {
            return;
        }

        ClassGenerationActionFactory actionFactory = app
                .createToolsInjector()
                .getInstance(ClassGenerationActionFactory.class);

        for (DataMap dataMap : dataMaps) {
            try {
                // the default configuration is not stored in the DataMap
                List<CgenConfiguration> configs = new CgenConfigList(dataMap).getAll();
                if (configs.isEmpty()) {
                    configs = List.of(CgenOps.createDefaultCgenConfiguration(dataMap, session));
                }
                for (CgenConfiguration config : configs) {
                    ClassGenerationAction action = actionFactory.createAction(config, NOPLogger.NOP_LOGGER);
                    CgenOps.applyPreferences(action, session);
                    action.prepareArtifacts();
                    action.execute();
                }
            } catch (CayenneRuntimeException ex) {
                LOGGER.error("Error generating classes", ex);
                showError(dataMap, ex.getUnlabeledMessage());
                return;
            } catch (Exception ex) {
                LOGGER.error("Error generating classes", ex);
                showError(dataMap, ex.getMessage());
                return;
            }
        }

        app.getFrame().showSuccess(
                "Classes generated",
                dataMaps.stream().map(m -> "“" + m.getName() + "”").collect(Collectors.joining(", ")));
    }

    private void showError(DataMap dataMap, String message) {
        JOptionPane.showMessageDialog(
                app.getFrame(),
                "Error generating classes for DataMap '" + dataMap.getName() + "' - " + message,
                "Class Generation Error",
                JOptionPane.ERROR_MESSAGE);
    }
}
