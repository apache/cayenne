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

import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import javax.swing.KeyStroke;

import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.ui.project.validator.ProblemsPanel;

/**
 * Validates the whole project and shows the problems in the Problems panel of the dock.
 */
public class ValidateAction extends AppAction {

    public ValidateAction(Application application) {
        super(application, "Validate Project");
    }

    @Override
    public KeyStroke getAcceleratorKey() {
        return KeyStroke.getKeyStroke(KeyEvent.VK_V,
                Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx() | InputEvent.SHIFT_DOWN_MASK);
    }

    @Override
    public void performAction(ActionEvent e) {
        validate(app);

        // even if there are no problems, to tell that to the user
        app.getFrame().getDock().show(ProblemsPanel.ID);
    }

    /**
     * Validates the whole open project and stores the result, without showing it.
     */
    public static void validate(Application app) {
        ProjectSession session = app.getFrame().getProjectSession();
        session.validation().setFullResult(app.getProjectValidator().validate(session.project()).getFailures());
    }

    /**
     * Opens the Problems panel if the last validation found problems, without taking the focus.
     */
    public static void showProblems(Application app) {
        if (!app.getFrame().getProjectSession().validation().getFullResult().isEmpty()) {
            app.getFrame().getDock().show(ProblemsPanel.ID);
        }
    }
}
