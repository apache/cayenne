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

import org.apache.cayenne.modeler.event.model.QueryEvent;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.ui.project.querytype.QueryTypeDialog;

import java.awt.event.ActionEvent;

public class CreateQueryAction extends AppAction {

    public CreateQueryAction(Application application) {
        super(application, "Create Query");
    }

    @Override
    public String getIconName() {
        return "icon-query.png";
    }

    @Override
    public void performAction(ActionEvent e) {
        createQuery();
    }

    protected void createQuery() {
        new QueryTypeDialog(getProjectSession(), app.getFrame()).open();
    }
    
    /**
     * Adds a query to a DataMap, with no navigation to it.
     */
    public void addQuery(DataMap dataMap, NamedQuery query) {
        dataMap.addNamedQuery(query);
        getProjectSession().fireQueryEvent(QueryEvent.ofAdd(this, query, dataMap));
    }
}
