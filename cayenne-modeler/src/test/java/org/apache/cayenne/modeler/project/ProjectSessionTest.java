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

import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.CliArgs;
import org.apache.cayenne.modeler.event.display.DbAttributeDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.DisplayEvent;
import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.modeler.event.display.EditorPart;
import org.apache.cayenne.modeler.platform.UIInitializer;
import org.apache.cayenne.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ProjectSessionTest {

    private Project project;
    private DataMap map;
    private DbEntity entity;
    private DbAttribute attribute;
    private Object selected;
    private List<DisplayEvent> events;
    private ProjectSession session;

    @BeforeEach
    public void before() {
        project = new Project();
        map = new DataMap("gallery");
        project.getDataMaps().add(map);

        entity = new DbEntity("ARTIST");
        attribute = new DbAttribute("NAME", Types.VARCHAR, entity);
        entity.addAttribute(attribute);
        map.addDbEntity(entity);

        events = new ArrayList<>();
        Application app = new Application(DIBootstrap.createInjector(binder -> {
        }), new UIInitializer() {
        }, CliArgs.parse(new String[0]));

        session = new ProjectSession(app) {
            @Override
            public Project project() {
                return project;
            }

            @Override
            public Object getSelectedObject() {
                return selected;
            }

            @Override
            public DataMap getSelectedDataMap() {
                return map;
            }

            @Override
            void display(DisplayEvent e) {
                events.add(e);
            }
        };
    }

    @Test
    public void goTo_Member() {
        session.goTo(attribute);

        // the owner goes first
        assertEquals(2, events.size());
        assertInstanceOf(DbEntityDisplayEvent.class, events.get(0));
        assertTrue(events.get(0).revealing());
        assertNull(events.get(0).editorPart());
        assertInstanceOf(DbAttributeDisplayEvent.class, events.get(1));
        assertTrue(events.get(1).revealing());
        assertNull(events.get(1).editorPart());
    }

    @Test
    public void goTo_EditorPart() {
        session.goTo(attribute, EditorPart.TYPE, EditorHighlights.NONE);
        assertEquals(EditorPart.TYPE, events.get(1).editorPart());
    }

    @Test
    public void goTo_Removed() {
        project.getDataMaps().remove(map);
        session.goTo(attribute);
        session.goTo(entity);
        session.goTo(null);
        assertEquals(List.of(), events);
    }

    @Test
    public void goTo_RemovedEntity() {
        map.removeDbEntity("ARTIST");
        session.goTo(attribute);
        session.goTo(entity);
        assertEquals(List.of(), events);
    }

    @Test
    public void goTo_RemovedMember() {
        entity.removeAttribute("NAME");
        session.goTo(attribute);
        assertEquals(List.of(), events);
    }

    @Test
    public void goTo_ReplacedMember() {
        DbAttribute edited = new DbAttribute("NAME", Types.CHAR, entity);
        entity.removeAttribute("NAME");
        entity.addAttribute(edited);

        session.goTo(attribute);
        assertSame(edited, ((DbAttributeDisplayEvent) events.get(1)).attributes()[0]);
    }

    @Test
    public void leaveRemoved() {
        DbEntity other = new DbEntity("PAINTING");
        selected = other;
        session.leaveRemoved(map, other);
        assertSame(entity, ((DbEntityDisplayEvent) events.getFirst()).entity());
    }

    @Test
    public void leaveRemoved_NotOpen() {
        DbEntity other = new DbEntity("PAINTING");
        selected = entity;
        session.leaveRemoved(map, other);
        assertEquals(List.of(), events);
    }

    @Test
    public void goToNew() {
        session.goToNew(entity);
        assertEquals(1, events.size());
        assertTrue(((DbEntityDisplayEvent) events.getFirst()).mainTabFocus());
    }

    @Test
    public void goToAll_Members() {
        DbAttribute other = new DbAttribute("DOB", Types.DATE, entity);
        entity.addAttribute(other);

        session.goToAll(entity, List.of(attribute, other));

        // the owner goes first, and then all the members at once
        assertEquals(2, events.size());
        assertInstanceOf(DbEntityDisplayEvent.class, events.get(0));
        assertArrayEquals(
                new DbAttribute[]{attribute, other},
                ((DbAttributeDisplayEvent) events.get(1)).attributes());
    }

    @Test
    public void goToAll_AllRemoved() {
        entity.removeAttribute("NAME");
        session.goToAll(entity, List.of(attribute));
        assertEquals(1, events.size());
        assertSame(entity, ((DbEntityDisplayEvent) events.getFirst()).entity());
    }

    @Test
    public void memberSelectionChanged() {
        session.memberSelectionChanged(entity, new DbAttribute[]{attribute});
        assertEquals(1, events.size());
        assertFalse(events.getFirst().revealing());
    }

    @Test
    public void memberSelectionChanged_None() {
        session.memberSelectionChanged(entity, new DbAttribute[0]);
        assertEquals(0, ((DbAttributeDisplayEvent) events.getFirst()).attributes().length);
    }
}
