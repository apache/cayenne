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

package org.apache.cayenne.modeler.ui.project.editor.project.main;

import com.jgoodies.forms.builder.PanelBuilder;
import com.jgoodies.forms.layout.CellConstraints;
import com.jgoodies.forms.layout.FormLayout;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.modeler.event.display.ProjectDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProjectDisplayListener;
import org.apache.cayenne.modeler.event.model.ProjectEvent;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.modeler.toolkit.checkbox.CMCheckBox;
import org.apache.cayenne.modeler.ui.project.editor.EditorForm;

import javax.swing.*;
import java.awt.*;

/**
 * Panel for editing the project settings.
 */
public class ProjectMainView extends ProjectPanel implements ProjectDisplayListener {

    protected JCheckBox objectValidation;
    protected JCheckBox sharedCache;

    public ProjectMainView(ProjectSession session) {
        super(session);

        // Create and layout components
        initView();

        // hook up listeners to widgets
        initController();
    }

    protected void initView() {

        // create widgets
        this.objectValidation = new CMCheckBox(app.getUndoManager());
        this.sharedCache = new CMCheckBox(app.getUndoManager());

        // assemble
        CellConstraints cc = new CellConstraints();
        FormLayout layout = new FormLayout(
                EditorForm.LABEL_COLUMN + ", $lcgap, fill:50dlu, $lcgap, fill:47dlu, $lcgap, fill:100",
                "p, $rgap, p");

        PanelBuilder builder = new PanelBuilder(layout);
        builder.setDefaultDialogBorder();

        builder.addLabel("Object Validation:", cc.xy(1, 1));
        builder.add(objectValidation, cc.xy(3, 1));

        builder.addLabel("Shared Cache:", cc.xy(1, 3));
        builder.add(sharedCache, cc.xy(3, 3));

        this.setLayout(new BorderLayout());
        this.add(EditorForm.toolBarSpacer(), BorderLayout.NORTH);
        this.add(builder.getPanel(), BorderLayout.CENTER);
    }

    protected void initController() {
        session.addProjectDisplayListener(this);

        // add item listener to checkboxes
        objectValidation.addItemListener(e -> {
            Project project = session.project();
            if (project != null && project.isValidatingObjectsOnCommit() != objectValidation.isSelected()) {
                project.setValidatingObjectsOnCommit(objectValidation.isSelected());
                session.fireProjectEvent(ProjectEvent.ofChange(this, project));
            }
        });

        sharedCache.addItemListener(e -> {
            Project project = session.project();
            if (project != null && project.isSharedCacheEnabled() != sharedCache.isSelected()) {
                project.setSharedCacheEnabled(sharedCache.isSelected());
                session.fireProjectEvent(ProjectEvent.ofChange(this, project));
            }
        });

    }

    /**
     * Invoked on project selection event. Updates view with the values from the currently
     * selected project.
     */
    public void projectSelected(ProjectDisplayEvent e) {
        Project project = e.getProject();
        if (null == project) {
            return;
        }

        // extract values from the new project object
        objectValidation.setSelected(project.isValidatingObjectsOnCommit());
        sharedCache.setSelected(project.isSharedCacheEnabled());
    }
}
