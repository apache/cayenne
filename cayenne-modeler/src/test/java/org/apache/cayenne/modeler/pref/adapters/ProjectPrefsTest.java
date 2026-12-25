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

package org.apache.cayenne.modeler.pref.adapters;

import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.CliArgs;
import org.apache.cayenne.modeler.platform.UIInitializer;
import org.apache.cayenne.modeler.pref.InMemoryPreferences;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ProjectPrefsTest {

    private Project project;
    private DataMap map;
    private DbEntity artist;
    private DbEntity painting;
    private Preferences node;

    @BeforeEach
    public void before() {
        project = new Project();
        map = new DataMap("gallery");
        project.getDataMaps().add(map);

        artist = new DbEntity("ARTIST");
        artist.addAttribute(new DbAttribute("ID", Types.INTEGER, artist));
        artist.addAttribute(new DbAttribute("NAME", Types.VARCHAR, artist));
        artist.addRelationship(new DbRelationship("paintings"));
        map.addDbEntity(artist);

        painting = new DbEntity("PAINTING");
        map.addDbEntity(painting);

        node = new InMemoryPreferences();
    }

    @Test
    public void project() {
        assertEquals(List.of(project), restored("domain"));
    }

    @Test
    public void dataMap() {
        node.put("dataMap", "gallery");
        assertEquals(List.of(map), restored("dataMap"));
    }

    @Test
    public void dataMap_Missing() {
        node.put("dataMap", "other");
        assertEquals(List.of(), restored("dataMap"));
    }

    @Test
    public void entity() {
        node.put("dataMap", "gallery");
        node.put("dbEntity", "ARTIST");
        assertEquals(List.of(artist), restored("dbEntity"));
    }

    @Test
    public void entity_Missing() {
        node.put("dataMap", "gallery");
        node.put("dbEntity", "OTHER");
        assertEquals(List.of(), restored("dbEntity"));
        assertEquals(List.of(), restored("dbAttributes"));
    }

    @Test
    public void attributes() {
        node.put("dataMap", "gallery");
        node.put("dbEntity", "ARTIST");
        node.put("dbAttrs", "ID,OTHER,NAME,");
        assertEquals(
                List.of(artist, artist.getAttribute("ID"), artist.getAttribute("NAME")),
                restored("dbAttributes"));
    }

    @Test
    public void relationships() {
        node.put("dataMap", "gallery");
        node.put("dbEntity", "ARTIST");
        node.put("dbRels", "paintings,");
        assertEquals(List.of(artist, artist.getRelationship("paintings")), restored("joins"));
    }

    @Test
    public void multipleObjects() {
        node.put("parentObject", "gallery");
        node.put("multipleObjects", "ARTIST,PAINTING,");
        assertEquals(List.of(map, artist, painting), restored("multipleObjects"));
    }

    // the parent followed by its selected children
    private List<Object> restored(String event) {
        node.put("event", event);

        List<Object> restored = new ArrayList<>();
        Application app = new Application(DIBootstrap.createInjector(binder -> {
        }), new UIInitializer() {
        }, CliArgs.parse(new String[0]));

        new ProjectPrefs(node).load(new ProjectSession(app) {
            @Override
            public Project project() {
                return project;
            }

            @Override
            public void navigateTo(Object object) {
                if (object != null) {
                    restored.add(object);
                }
            }

            @Override
            public void navigateToAll(Object parent, List<?> objects) {
                restored.add(parent);
                restored.addAll(objects);
            }
        });
        return restored;
    }
}
