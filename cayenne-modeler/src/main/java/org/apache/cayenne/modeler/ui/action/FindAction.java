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

import com.formdev.flatlaf.FlatClientProperties;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.ui.dock.Dock;
import org.apache.cayenne.modeler.ui.find.ProjectSearch;
import org.apache.cayenne.modeler.ui.find.SearchResultsPanel;

import javax.swing.JTextField;
import java.awt.event.ActionEvent;
import java.util.List;

/**
 * Searches the project for the text of the toolbar search field. Goes to the found object if there's only one, and shows
 * the results in the dock if there are more.
 */
public class FindAction extends AppAction {

    public FindAction(Application application) {
        super(application, "Find");
    }

    @Override
    public void performAction(ActionEvent e) {
        JTextField source = (JTextField) e.getSource();
        String text = source.getText().trim();
        if (text.startsWith("*")) {
            text = text.substring(1);
        }

        if (text.isEmpty()) {
            markNotFound(source);
            return;
        }

        ProjectSession session = getProjectSession();
        List<Object> found = new ProjectSearch(text).find(session.project());

        Dock dock = app.getFrame().getDock();
        if (found.size() > 1) {
            SearchResultsPanel panel = (SearchResultsPanel) dock.show(SearchResultsPanel.ID);
            panel.showResults(text, found);
            panel.focusResults();
            return;
        }

        // the open panel should not be left with the results of another search
        if (dock.getOpen(SearchResultsPanel.ID) instanceof SearchResultsPanel panel) {
            panel.showResults(text, found);
        }

        if (found.isEmpty()) {
            markNotFound(source);
        } else {
            session.navigator().goTo(found.getFirst());
        }
    }

    private void markNotFound(JTextField source) {
        source.putClientProperty(FlatClientProperties.OUTLINE, FlatClientProperties.OUTLINE_ERROR);
    }
}
