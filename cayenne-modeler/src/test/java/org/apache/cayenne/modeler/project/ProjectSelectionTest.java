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

package org.apache.cayenne.modeler.project;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.modeler.event.display.DataMapDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbAttributeDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.modeler.event.display.MultipleObjectsDisplayEvent;
import org.apache.cayenne.project.Project;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ProjectSelectionTest {

    private final Project project = new Project();
    private final DataMap map = new DataMap("gallery");
    private final DbEntity artist = new DbEntity("ARTIST");
    private final DbEntity painting = new DbEntity("PAINTING");
    private final DbAttribute name = new DbAttribute("NAME");
    private final ProjectSelection selection = new ProjectSelection();

    @Test
    public void change_Object() {
        assertTrue(selection.change(entity(artist)));
        assertSame(artist, selection.object(DbEntity.class));
        assertNull(selection.object(ObjEntity.class));
        assertSame(map, selection.dataMap);
        assertSame(project, selection.project);

        assertFalse(selection.change(entity(artist)));
    }

    @Test
    public void change_ToDataMapOfObject() {
        selection.change(entity(artist));

        assertTrue(selection.change(new DataMapDisplayEvent(project, map, false, false, null, EditorHighlights.NONE)));
        assertSame(map, selection.object);
        assertNull(selection.object(DbEntity.class));
    }

    @Test
    public void change_Members() {
        selection.change(entity(artist));

        assertTrue(selection.change(attributes(artist, name)));
        assertArrayEquals(new DbAttribute[]{name}, selection.dbAttributes);
        assertFalse(selection.change(attributes(artist, name)));

        // the members stay selected while their owner is open
        assertFalse(selection.change(entity(artist)));
        assertArrayEquals(new DbAttribute[]{name}, selection.dbAttributes);

        selection.change(entity(painting));
        assertEquals(0, selection.dbAttributes.length);
    }

    @Test
    public void change_MembersOfOther() {
        selection.change(entity(painting));

        assertTrue(selection.change(attributes(artist, name)));
        assertSame(artist, selection.object);
        assertArrayEquals(new DbAttribute[]{name}, selection.dbAttributes);
    }

    @Test
    public void change_MultipleObjects() {
        selection.change(entity(artist));

        assertTrue(selection.change(new MultipleObjectsDisplayEvent(map, artist, painting)));
        assertNull(selection.object);
        assertNull(selection.dataMap);
        assertSame(map, selection.parent);
        assertEquals(2, selection.nodes.length);

        assertTrue(selection.change(entity(artist)));
        assertNull(selection.nodes);
    }

    private DbEntityDisplayEvent entity(DbEntity entity) {
        return new DbEntityDisplayEvent(project, map, entity, false, false, false, null, EditorHighlights.NONE);
    }

    private DbAttributeDisplayEvent attributes(DbEntity entity, DbAttribute... attributes) {
        return new DbAttributeDisplayEvent(project, map, entity, false, null, EditorHighlights.NONE, attributes);
    }
}
