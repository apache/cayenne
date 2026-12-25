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
package org.apache.cayenne.modeler.toolkit.rows;

import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

/**
 * A list of project objects with something to tell about each, such as a validation problem or a search result. The
 * rows are indented as in a tree. The list is walked with the arrow keys, and Enter activates a row.
 */
public class ObjectRowList extends RowList<ObjectRow> {

    private int hoveredIndex;

    public ObjectRowList() {
        super(new ObjectRowRenderer(), ObjectRowRenderer.HEIGHT);
        this.hoveredIndex = -1;

        MouseAdapter hover = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                setHoveredIndex(rowAt(e.getPoint()));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                setHoveredIndex(-1);
            }
        };
        addMouseListener(hover);
        addMouseMotionListener(hover);

        bindKey(KeyEvent.VK_ENTER, "activate", ObjectRow::activate);
        bindKey(KeyEvent.VK_LEFT, "collapse", row -> setCollapsed(row, true));
        bindKey(KeyEvent.VK_RIGHT, "expand", row -> setCollapsed(row, false));
    }

    @Override
    protected Object keyOf(ObjectRow row) {
        return row.key();
    }

    @Override
    protected void pressed(ObjectRow row, int x) {
        if (ObjectRowRenderer.isToggleAt(row, x)) {
            row.toggle();
        } else if (ObjectRowRenderer.isActionAt(row, x, getWidth())) {
            row.act();
        } else {
            row.activate();
        }
    }

    private void setCollapsed(ObjectRow row, boolean collapsed) {
        if (row.isCollapsible() && row.isCollapsed() != collapsed) {
            row.toggle();
        }
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        int index = rowAt(e.getPoint());
        if (index < 0) {
            return null;
        }

        ObjectRow row = getRows().get(index);
        if (ObjectRowRenderer.isToggleAt(row, e.getX())) {
            return row.isCollapsed() ? "Expand" : "Collapse";
        }
        return ObjectRowRenderer.isActionAt(row, e.getX(), getWidth()) ? row.actionTooltip() : row.text();
    }

    int getHoveredIndex() {
        return hoveredIndex;
    }

    private void setHoveredIndex(int index) {
        if (hoveredIndex != index) {
            repaintRow(hoveredIndex);
            hoveredIndex = index;
            repaintRow(index);
        }
    }

    private void repaintRow(int index) {
        Rectangle bounds = index >= 0 ? getCellBounds(index, index) : null;
        if (bounds != null) {
            repaint(bounds);
        }
    }

    @Override
    public void setRows(List<ObjectRow> rows) {
        this.hoveredIndex = -1;
        super.setRows(rows);
    }

    /**
     * Selects a row, scrolls to it, and moves the focus to the list.
     */
    public void select(ObjectRow row) {
        setSelectedValue(row, true);
        requestFocusInWindow();
    }
}
