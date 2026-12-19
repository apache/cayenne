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
import org.apache.cayenne.modeler.ui.action.DBConnectionAwareAction;
import org.apache.cayenne.modeler.ui.datasource.DataSourceDialog;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbImportView;

import java.awt.event.ActionEvent;

public class GetDbConnectionAction extends DBConnectionAwareAction {

    private static final String DIALOG_TITLE = "Configure Connection to Database";
    private static final String ACTION_NAME = "Configure Connection";
    private static final String ICON_NAME = "icon-dbi-config.png";

    private final DbImportView view;

    public GetDbConnectionAction(Application application, DbImportView view) {
        super(ACTION_NAME, application);
        this.view = view;
    }

    @Override
    public String getIconName() {
        return ICON_NAME;
    }

    @Override
    public void performAction(ActionEvent e) {
        DataMap dataMap = getProjectSession().getSelectedDataMap();
        // only stores the connector for the DataMap, so the DB need not be reachable
        DataSourceDialog connectWizard = getDataSourceController(DIALOG_TITLE, dataMap, false);
        if (connectWizard == null) {
            return;
        }
        saveConnector(dataMap, connectWizard);
        view.refreshConnectionState();
    }
}
