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

import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.AbstractListModel;
import javax.swing.JList;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

/**
 * A list of rows of the same height, that react to the clicks on their parts, such as an arrow or a checkbox. The rows
 * are drawn by a renderer, and have no components of their own, so there may be tens of thousands of them. The list
 * fills the width of a scroll pane and scrolls vertically.
 */
public abstract class RowList<R> extends JList<R> {

    private List<R> rows;

    protected RowList(ListCellRenderer<R> renderer, int rowHeight) {
        this.rows = List.of();

        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        setCellRenderer(renderer);

        // a fixed size saves measuring every row. The rows are as wide as the list, whatever their width here is
        setFixedCellHeight(rowHeight);
        setFixedCellWidth(1);

        addMouseListener(new MouseAdapter() {

            // called after the row was selected by the look and feel
            @Override
            public void mousePressed(MouseEvent e) {
                int index = rowAt(e.getPoint());
                if (index >= 0 && SwingUtilities.isLeftMouseButton(e)) {
                    pressed(getRows().get(index), e.getX());
                }
            }
        });

        addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                if (isSelectionEmpty() && !getRows().isEmpty()) {
                    setSelectedIndex(0);
                }
            }
        });
    }

    /**
     * Returns the object that identifies the row when the rows of the list are replaced.
     */
    protected abstract Object keyOf(R row);

    /**
     * Called when the mouse is pressed on a row.
     */
    protected abstract void pressed(R row, int x);

    /**
     * Binds a key to an action on the selected row.
     */
    protected void bindKey(int keyCode, String name, Consumer<R> action) {
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(keyCode, 0), name);
        getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (getSelectedValue() != null) {
                    action.accept(getSelectedValue());
                }
            }
        });
    }

    /**
     * Returns the index of the row at the point, or -1. Unlike "locationToIndex", finds no row for a point under the
     * last one.
     */
    protected int rowAt(Point point) {
        int index = locationToIndex(point);
        return index >= 0 && getCellBounds(index, index).contains(point) ? index : -1;
    }

    // a click under the last row selects nothing
    @Override
    protected void processMouseEvent(MouseEvent e) {
        if (e.getID() != MouseEvent.MOUSE_PRESSED || rowAt(e.getPoint()) >= 0) {
            super.processMouseEvent(e);
        }
    }

    // dragging the mouse doesn't change the selection, as a row reacts when it is pressed
    @Override
    protected void processMouseMotionEvent(MouseEvent e) {
        if (e.getID() != MouseEvent.MOUSE_DRAGGED) {
            super.processMouseMotionEvent(e);
        }
    }

    public List<R> getRows() {
        return rows;
    }

    /**
     * Replaces the rows. A row with the key of the selected one becomes selected.
     */
    public void setRows(List<R> rows) {
        Object selectedKey = getSelectedValue() != null ? keyOf(getSelectedValue()) : null;

        this.rows = rows;
        setModel(new AbstractListModel<>() {
            @Override
            public int getSize() {
                return rows.size();
            }

            @Override
            public R getElementAt(int index) {
                return rows.get(index);
            }
        });

        for (int i = 0; selectedKey != null && i < rows.size(); i++) {
            if (selectedKey.equals(keyOf(rows.get(i)))) {
                setSelectedIndex(i);
                break;
            }
        }
    }
}
