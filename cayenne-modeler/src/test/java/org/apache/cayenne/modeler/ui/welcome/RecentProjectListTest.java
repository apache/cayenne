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

import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class RecentProjectListTest {

    private static final int WIDTH = 600;

    @Test
    public void getToolTipText() {
        File shortPath = new File("/a/bookstore.xml");
        File longPath = new File("/a" + "/directory".repeat(20) + "/bookstore.xml");

        RecentProjectList list = new RecentProjectList(f -> {
        }, f -> {
        });
        list.setProjects(List.of(new RecentProject(shortPath, true), new RecentProject(longPath, true)));
        list.setSize(WIDTH, 2 * list.getFixedCellHeight());

        // only a path that is cut has a tooltip
        assertNull(toolTip(list, 0, 100));
        assertEquals(longPath.getAbsolutePath(), toolTip(list, 1, 100));

        Rectangle remove = RecentProjectList.removeBounds(WIDTH);
        assertNull(toolTip(list, 1, remove.x + 1));
    }

    private static String toolTip(RecentProjectList list, int row, int x) {
        int y = row * list.getFixedCellHeight() + list.getFixedCellHeight() / 2;
        return list.getToolTipText(new MouseEvent(list, MouseEvent.MOUSE_MOVED, 0, 0, x, y, 0, false));
    }
}
