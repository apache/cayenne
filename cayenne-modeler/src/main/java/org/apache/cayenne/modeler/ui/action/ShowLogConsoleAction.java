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

import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.ui.dock.Dock;
import org.apache.cayenne.modeler.ui.logconsole.LogConsole;

import javax.swing.Action;
import java.awt.event.ActionEvent;

/**
 * Toggles the log console in the main frame dock. {@link Action#SELECTED_KEY} follows whether the log is the visible
 * dock tab, so that a bound checkbox menu item stays in sync with the dock tabs and the status bar toggle.
 */
public class ShowLogConsoleAction extends AppAction {

    public ShowLogConsoleAction(Application application) {
        super(application, "Logs");
        putValue(Action.SELECTED_KEY, false);
    }

    /**
     * Starts tracking the visibility of the log in the dock.
     */
    public void bind(Dock dock) {
        dock.addChangeListener(e -> putValue(Action.SELECTED_KEY, dock.isToolVisible(LogConsole.ID)));
    }

    @Override
    public void performAction(ActionEvent e) {
        app.getFrame().getDock().toggle(LogConsole.ID);
    }
}
