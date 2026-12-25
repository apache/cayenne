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
package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.changes;

import org.apache.cayenne.modeler.toolkit.rows.RowList;

import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.List;

/**
 * The list of the DB Import Changes panel. The checkboxes are turned on and off with a click or with Space.
 */
class DbImportChangesList extends RowList<DbImportChangesRow> {

    private final DbImportChangesRenderer renderer;
    private final Runnable onSelectionChange;

    /**
     * @param onSelectionChange called when some changes were turned on or off
     */
    DbImportChangesList(Runnable onSelectionChange) {
        this(new DbImportChangesRenderer(), onSelectionChange);
    }

    private DbImportChangesList(DbImportChangesRenderer renderer, Runnable onSelectionChange) {
        super(renderer, DbImportChangesRenderer.HEIGHT);
        this.renderer = renderer;
        this.onSelectionChange = onSelectionChange;

        bindKey(KeyEvent.VK_SPACE, "check", this::check);
        bindKey(KeyEvent.VK_LEFT, "collapse", row -> setCollapsed(row, true));
        bindKey(KeyEvent.VK_RIGHT, "expand", row -> setCollapsed(row, false));
    }

    @Override
    protected Object keyOf(DbImportChangesRow row) {
        return row.key();
    }

    @Override
    protected void pressed(DbImportChangesRow row, int x) {
        if (renderer.isToggleAt(row, x)) {
            row.toggleCollapsed();
        } else if (renderer.isCheckBoxAt(row, x)) {
            check(row);
        }
    }

    private void check(DbImportChangesRow row) {
        if (row.isEnabled()) {
            row.toggleSelected();

            // the rows above and under this one, and those that need its changes, change too
            repaint();
            onSelectionChange.run();
        }
    }

    private void setCollapsed(DbImportChangesRow row, boolean collapsed) {
        if (row.isCollapsible() && row.isCollapsed() != collapsed) {
            row.toggleCollapsed();
        }
    }

    @Override
    public void setRows(List<DbImportChangesRow> rows) {
        renderer.alignNames(rows);
        super.setRows(rows);
    }

    // the name, if it is cut
    @Override
    public String getToolTipText(MouseEvent e) {
        int index = rowAt(e.getPoint());
        return index >= 0 && renderer.isNameCut(getRows().get(index)) ? getRows().get(index).name() : null;
    }
}
