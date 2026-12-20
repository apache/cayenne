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
package org.apache.cayenne.modeler.ui.project.validator;

import javax.swing.SwingUtilities;

import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.project.validation.ValidationState;
import org.apache.cayenne.modeler.toolkit.table.CMTable;

/**
 * Shows the validation problems of the rows of a table of members, such as attributes or relationships: a red tint
 * over a row with problems, and the messages as its tooltip.
 */
public final class TableProblems {

    private TableProblems() {
    }

    public static void install(CMTable table, ProjectSession session) {
        ValidationState state = session.validation();
        table.markProblems(row -> ValidationState.messages(state.failuresFor(row)));

        // the tables are created with the project and live as long as it is open
        state.addChangeListener(e -> table.repaint());
    }

    /**
     * Goes to a cell of the selected row, selecting the tabs that contain the table. Runs after the display event
     * is processed, as the editors select their tabs and rows while processing it.
     *
     * @param modelColumn the column in the table model
     */
    public static void reveal(CMTable table, int modelColumn) {
        SwingUtilities.invokeLater(() -> {
            FieldProblems.reveal(table);

            int row = table.getSelectedRow();
            int column = table.convertColumnIndexToView(modelColumn);
            if (row >= 0 && column >= 0) {
                table.changeSelection(row, column, false, false);
            }
        });
    }
}
