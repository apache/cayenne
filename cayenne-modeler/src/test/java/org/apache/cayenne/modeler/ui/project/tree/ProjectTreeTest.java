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

package org.apache.cayenne.modeler.ui.project.tree;

import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.CliArgs;
import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.modeler.event.display.EditorPart;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.platform.UIInitializer;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.service.action.GlobalActions;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectNode;
import org.apache.cayenne.projecttools.DefaultProjectNodeParentGetter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ProjectTreeTest {

    private DataMap map;
    private DbEntity artist;
    private ProjectSession session;
    private ProjectTree tree;
    private List<Object> displayed;

    @BeforeEach
    public void before() {
        Project project = new Project();
        map = new DataMap("gallery");
        project.getDataMaps().add(map);

        artist = new DbEntity("ARTIST");

        session = new ProjectSession(new TestApplication());
        session.projectOpened(project);

        // the tree listens to the session, as in the running app
        tree = new ProjectTree(session);

        displayed = new ArrayList<>();
        session.addDataMapDisplayListener(e -> displayed.add(e.dataMap()));
        session.addDbEntityDisplayListener(e -> displayed.add(e.entity()));
    }

    @Test
    public void objectAdded_NoNavigation() {
        map.addDbEntity(artist);
        session.fireDbEntityEvent(DbEntityEvent.ofAdd(artist));

        assertEquals(1, tree.getProjectModel().getNodeForObjectPath(session.project(), map).getChildCount());
        assertEquals(List.of(), displayed);
    }

    @Test
    public void openObjectRemoved_NoNavigation() {
        map.addDbEntity(artist);
        session.fireDbEntityEvent(DbEntityEvent.ofAdd(artist));
        session.navigateTo(artist);
        displayed.clear();

        map.removeDbEntity("ARTIST");
        session.fireDbEntityEvent(DbEntityEvent.ofRemove(artist));
        assertEquals(0, tree.getProjectModel().getNodeForObjectPath(session.project(), map).getChildCount());
        assertEquals(List.of(), displayed);

        session.navigateFromRemoved(map, artist);
        assertEquals(List.of(map), displayed);
    }

    @Test
    public void manySelected_DisplayedOnce() {
        DbEntity painting = new DbEntity("PAINTING");
        for (DbEntity entity : List.of(artist, painting)) {
            map.addDbEntity(entity);
            session.fireDbEntityEvent(DbEntityEvent.ofAdd(entity));
        }

        List<ProjectNode[]> selected = new ArrayList<>();
        session.addMultipleObjectsDisplayListener(e -> selected.add(e.nodes()));

        session.navigateToAll(map, List.of(artist, painting));

        assertEquals(2, tree.getSelectionCount());

        // the event of the navigation, and the one that the tree sends on the change of its selection. The tree ignores
        // the latter
        assertEquals(2, selected.size());
    }

    @Test
    public void sameProject_GoesToEditorPart() {
        session.navigateTo(session.project());

        List<EditorPart> parts = new ArrayList<>();
        session.addProjectDisplayListener(e -> parts.add(e.editorPart()));
        session.navigateTo(session.project(), EditorPart.INSPECTIONS, EditorHighlights.NONE);
        assertEquals(List.of(EditorPart.INSPECTIONS), parts);
    }

    static class TestApplication extends Application {

        private final GlobalActions actions;

        TestApplication() {
            super(DIBootstrap.createInjector(binder -> {
                    }),
                    new UIInitializer() {
                    },
                    CliArgs.parse(new String[0]));
            this.actions = new NoActions(this);
        }

        @Override
        public GlobalActions getActionManager() {
            return actions;
        }
    }

    /**
     * Has no actions, as they can't be created without a display: they need the menu shortcut key and the clipboard.
     */
    static class NoActions extends GlobalActions {

        NoActions(Application application) {
            super(application, new DefaultProjectNodeParentGetter());
        }

        @Override
        protected void registerActions(Application application) {
        }

        @Override
        protected void updateActions(String postfix) {
        }

        @Override
        public void objectsSelected(ProjectNode[] objects) {
        }
    }
}
