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
import org.apache.cayenne.modeler.event.display.DataMapDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.DisplayEvent;
import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.modeler.event.model.DbAttributeEvent;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.platform.UIInitializer;
import org.apache.cayenne.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ProjectNavigationHistoryTest {

    private DbEntity artist;
    private DbEntity painting;
    private DisplayEvent artistEvent;
    private DisplayEvent paintingEvent;
    private DisplayEvent mapEvent;
    private List<DisplayEvent> displayed;
    private ProjectSession session;
    private ProjectNavigationHistory history;

    @BeforeEach
    public void before() {
        Project project = new Project();
        DataMap map = new DataMap("gallery");
        artist = new DbEntity("ARTIST");
        painting = new DbEntity("PAINTING");

        artistEvent = displayEvent(project, map, artist);
        paintingEvent = displayEvent(project, map, painting);
        mapEvent = new DataMapDisplayEvent(project, map, false, false, null, EditorHighlights.NONE);

        displayed = new ArrayList<>();
        Application app = new Application(DIBootstrap.createInjector(binder -> {
        }), new UIInitializer() {
        }, CliArgs.parse(new String[0]));

        session = new ProjectSession(app) {
            @Override
            void display(DisplayEvent e) {
                displayed.add(e);
            }
        };

        history = new ProjectNavigationHistory();
        history.recordEvent(artistEvent);
        history.recordEvent(paintingEvent);
        history.recordEvent(mapEvent);
    }

    @Test
    public void forgetObject_Back() {
        history.forgetObject(DbEntityEvent.ofRemove(painting));

        history.replayLastEvent(session);
        history.replayLastEvent(session);
        assertEquals(List.of(artistEvent), displayed);
    }

    @Test
    public void forgetObject_Forward() {
        history.replayLastEvent(session);
        history.replayLastEvent(session);
        displayed.clear();

        history.forgetObject(DbEntityEvent.ofRemove(painting));

        history.replayNextEvent(session);
        assertEquals(List.of(mapEvent), displayed);
    }

    @Test
    public void forgetObject_Member() {
        history.forgetObject(DbAttributeEvent.ofRemove(new DbAttribute("NAME"), painting));

        history.replayLastEvent(session);
        history.replayLastEvent(session);
        assertEquals(List.of(paintingEvent, artistEvent), displayed);
    }

    private static DisplayEvent displayEvent(Project project, DataMap map, DbEntity entity) {
        return new DbEntityDisplayEvent(project, map, entity, false, false, false, null, EditorHighlights.NONE);
    }
}
