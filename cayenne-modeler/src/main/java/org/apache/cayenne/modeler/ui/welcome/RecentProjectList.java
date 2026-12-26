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
package org.apache.cayenne.modeler.ui.welcome;

import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.List;
import java.util.function.Consumer;

/**
 * The list of recent projects. A click on a row or "Enter" opens the project, a click on the "×" of the row or "Delete"
 * removes it from the list. The "×" is shown on hover and on the selected row. The projects that are no longer on disk
 * can only be removed.
 */
class RecentProjectList extends JList<RecentProject> {

    private static final int ROW_HEIGHT = 58;
    private static final int REMOVE_RIGHT_MARGIN = 12;
    private static final int REMOVE_HEIGHT = 20;

    private final Consumer<File> onOpen;
    private final Consumer<File> onRemove;

    private int hoverRow = -1;
    private boolean hoverRemove;

    RecentProjectList(Consumer<File> onOpen, Consumer<File> onRemove) {
        this.onOpen = onOpen;
        this.onRemove = onRemove;

        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        setCellRenderer(new RecentProjectRenderer());
        setFixedCellHeight(ROW_HEIGHT);
        // the rows are as wide as the viewport, and the long paths are truncated to fit
        setFixedCellWidth(1);
        getAccessibleContext().setAccessibleName("Recent Projects");

        initBindings();
    }

    private void initBindings() {
        bindKey(KeyEvent.VK_ENTER, "openProject", this::open);
        bindKey(KeyEvent.VK_DELETE, "removeProject", this::removeWithKey);
        bindKey(KeyEvent.VK_BACK_SPACE, "removeProject", this::removeWithKey);

        MouseAdapter mouse = new MouseAdapter() {

            private int pressedRow = -1;
            private boolean pressedRemove;

            @Override
            public void mouseMoved(MouseEvent e) {
                updateHover(e.getPoint());
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                updateHover(e.getPoint());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                updateHover(null);
            }

            @Override
            public void mousePressed(MouseEvent e) {
                updateHover(e.getPoint());
                pressedRow = SwingUtilities.isLeftMouseButton(e) ? hoverRow : -1;
                pressedRemove = hoverRemove;
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                updateHover(e.getPoint());
                int row = pressedRow;
                pressedRow = -1;

                // same as the buttons, only react if released over the place that was pressed
                if (!SwingUtilities.isLeftMouseButton(e) || row < 0 || row != hoverRow || pressedRemove != hoverRemove) {
                    return;
                }

                if (hoverRemove) {
                    removeProject(row);
                    // another row is under the mouse now
                    updateHover(e.getPoint());
                } else {
                    open(row);
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    private void bindKey(int key, String name, Consumer<Integer> action) {
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key, 0), name);
        getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (getSelectedIndex() >= 0) {
                    action.accept(getSelectedIndex());
                }
            }
        });
    }

    void setProjects(List<RecentProject> projects) {
        hoverRow = -1;
        hoverRemove = false;
        setListData(projects.toArray(new RecentProject[0]));
        // the preferred height of the scroll pane fits all the rows
        setVisibleRowCount(projects.size());
    }

    boolean isHover(int row) {
        return row == hoverRow;
    }

    boolean isHoverRemove(int row) {
        return row == hoverRow && hoverRemove;
    }

    /**
     * Returns the bounds of the "×" within a row of the given width.
     */
    static Rectangle removeBounds(int rowWidth) {
        return new Rectangle(
                rowWidth - REMOVE_RIGHT_MARGIN - GlyphButtons.WIDTH,
                (ROW_HEIGHT - REMOVE_HEIGHT) / 2,
                GlyphButtons.WIDTH,
                REMOVE_HEIGHT);
    }

    // the full path is only shown if it is cut in the row
    @Override
    public String getToolTipText(MouseEvent e) {
        int row = rowAt(e.getPoint());
        if (row < 0 || isRemoveAt(row, e.getPoint())) {
            return null;
        }

        RecentProject project = getModel().getElementAt(row);
        return RecentProjectRenderer.isPathCut(this, project, getCellBounds(row, row).width)
                ? project.file().getAbsolutePath()
                : null;
    }

    private void open(int row) {
        RecentProject project = getModel().getElementAt(row);
        if (project.exists()) {
            onOpen.accept(project.file());
        }
    }

    private void removeProject(int row) {
        onRemove.accept(getModel().getElementAt(row).file());
    }

    private void removeWithKey(int row) {
        removeProject(row);

        // keep the selection in place to go on from the keyboard
        int size = getModel().getSize();
        if (size > 0) {
            setSelectedIndex(Math.min(row, size - 1));
        }
    }

    private void updateHover(Point p) {
        int row = p != null ? rowAt(p) : -1;
        boolean remove = row >= 0 && isRemoveAt(row, p);
        if (row != hoverRow || remove != hoverRemove) {
            hoverRow = row;
            hoverRemove = remove;
            repaint();
        }
    }

    // unlike "locationToIndex", returns -1 for the points outside the rows
    private int rowAt(Point p) {
        int row = locationToIndex(p);
        return row >= 0 && getCellBounds(row, row).contains(p) ? row : -1;
    }

    private boolean isRemoveAt(int row, Point p) {
        Rectangle rowBounds = getCellBounds(row, row);
        return removeBounds(rowBounds.width).contains(p.x - rowBounds.x, p.y - rowBounds.y);
    }
}
