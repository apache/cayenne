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
package org.apache.cayenne.modeler.ui.project.editor.project;

import org.apache.cayenne.modeler.event.display.ProjectDisplayEvent;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.ProjectTabbedPane;
import org.apache.cayenne.modeler.ui.action.ShowInspectionsAction;
import org.apache.cayenne.modeler.ui.project.editor.project.main.ProjectMainView;
import org.apache.cayenne.modeler.ui.project.editor.project.inspections.InspectionsTab;

import javax.swing.JTabbedPane;

public class ProjectEditorView extends ProjectTabbedPane {

    private final InspectionsTab inspectionsTab;

    public ProjectEditorView(ProjectSession session) {
        super(session);
        this.inspectionsTab = new InspectionsTab(session);
        initLayout();
        initBindings();
    }

    private void initLayout() {
        setTabPlacement(JTabbedPane.TOP);
        addTab("Project", new ProjectMainView(session));
        addTab("Inspections", inspectionsTab);
    }

    private void initBindings() {
        session.addProjectDisplayListener(this::currentProjectChanged);
    }

    private void currentProjectChanged(ProjectDisplayEvent e) {
        if (e.getSource() instanceof ShowInspectionsAction) {
            setSelectedComponent(inspectionsTab);
        }
    }
}
