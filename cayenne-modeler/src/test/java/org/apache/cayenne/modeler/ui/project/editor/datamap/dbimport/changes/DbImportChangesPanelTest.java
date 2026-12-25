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

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLightLaf;
import org.apache.cayenne.dbsync.merge.token.MergerToken;
import org.apache.cayenne.dbsync.merge.token.model.AddColumnToModel;
import org.apache.cayenne.dbsync.merge.token.model.AddRelationshipToModel;
import org.apache.cayenne.dbsync.merge.token.model.SetNotNullToModel;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbJoin;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.CliArgs;
import org.apache.cayenne.modeler.event.model.DataMapEvent;
import org.apache.cayenne.modeler.event.model.DataMapListener;
import org.apache.cayenne.modeler.event.model.DbAttributeListener;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.event.model.DbEntityListener;
import org.apache.cayenne.modeler.event.model.DbRelationshipListener;
import org.apache.cayenne.modeler.event.model.ProcedureListener;
import org.apache.cayenne.modeler.event.model.ProcedureParameterListener;
import org.apache.cayenne.modeler.platform.UIInitializer;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.runner.ModelerDbImportAction;
import org.apache.cayenne.modeler.undo.CayenneUndoManager;
import org.apache.cayenne.project.Project;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.LookAndFeel;
import javax.swing.RepaintManager;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import java.sql.Types;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DbImportChangesPanelTest {

    // the rows of the test changes
    private static final int MAP = 0;
    private static final int PAINTING = 1;
    private static final int GALLERY_ID = 2;
    private static final int PRICE = 3;
    private static final int GALLERY = 4;

    private static LookAndFeel originalLookAndFeel;

    private Project project;
    private TestSession session;
    private DbImportChangesPanel panel;

    @BeforeAll
    public static void installLookAndFeel() throws UnsupportedLookAndFeelException {
        originalLookAndFeel = UIManager.getLookAndFeel();
        UIManager.setLookAndFeel(new FlatLightLaf());
    }

    @AfterAll
    public static void restoreLookAndFeel() throws UnsupportedLookAndFeelException {
        UIManager.setLookAndFeel(originalLookAndFeel);
    }

    @BeforeEach
    public void before() {
        project = new Project();
        TestApplication application = new TestApplication();
        session = new TestSession(application, project);
        panel = new DbImportChangesPanel(application, session);
    }

    private DataMap addMap(String name) {
        DataMap map = new DataMap(name);
        DbEntity painting = new DbEntity("PAINTING");
        painting.addAttribute(new DbAttribute("PRICE", Types.INTEGER, painting));
        map.addDbEntity(painting);
        map.addDbEntity(new DbEntity("GALLERY"));
        project.getDataMaps().add(map);
        return map;
    }

    // a new column, a relationship that needs it, and a changed column
    private DbImportRun.Loaded loaded(DataMap map, String... errors) {
        DbEntity painting = map.getDbEntity("PAINTING");
        DbAttribute column = new DbAttribute("GALLERY_ID", Types.INTEGER, painting);

        DbRelationship gallery = new DbRelationship("gallery");
        gallery.setSourceEntity(painting);
        gallery.setTargetEntityName("GALLERY");
        gallery.addJoin(new DbJoin(gallery, "GALLERY_ID", "ID"));

        List<MergerToken> tokens = List.of(
                new AddColumnToModel(painting, column),
                new SetNotNullToModel(painting, painting.getAttribute("PRICE")),
                new AddRelationshipToModel(painting, gallery));
        return new DbImportRun.Loaded(new TestImporter(map, errors), new DbImportChanges(map, tokens));
    }

    private void show(DbImportRun.Loaded... loaded) {
        panel.showResult(new DbImportRun.Result(List.of(loaded), List.of()));
    }

    private DbImportChangesRow row(int index) {
        return panel.rows().get(index);
    }

    @Test
    public void idle() {
        assertEquals("No changes to review", panel.message());
        assertEquals("", panel.status());
    }

    @Test
    public void selection() {
        show(loaded(addMap("datamap")));

        assertEquals(5, panel.rows().size());
        assertEquals("3 changes", panel.status());
        assertTrue(row(MAP).checkBox().isSelected());

        row(GALLERY_ID).checkBox().doClick();

        assertEquals("1 of 3 changes selected", panel.status());
        assertFalse(row(GALLERY).checkBox().isSelected());
        assertFalse(row(GALLERY).checkBox().isEnabled());
        assertEquals("needs column PAINTING.GALLERY_ID", row(GALLERY).reason());
        assertEquals("", row(GALLERY_ID).reason());
        for (int i : new int[]{MAP, PAINTING}) {
            assertEquals(
                    FlatClientProperties.SELECTED_STATE_INDETERMINATE,
                    row(i).checkBox().getClientProperty(FlatClientProperties.SELECTED_STATE));
        }

        row(PRICE).checkBox().doClick();
        assertFalse(panel.applyButton().isEnabled());

        row(MAP).checkBox().doClick();
        assertEquals("3 changes", panel.status());
        assertTrue(panel.applyButton().isEnabled());
        assertTrue(row(GALLERY).checkBox().isEnabled());
        assertNull(row(MAP).checkBox().getClientProperty(FlatClientProperties.SELECTED_STATE));
    }

    @Test
    public void selection_ParentRepainted() {
        show(loaded(addMap("datamap")));

        // everything is off
        row(MAP).checkBox().doClick();
        assertFalse(row(PAINTING).checkBox().isSelected());
        assertNull(row(PAINTING).checkBox().getClientProperty(FlatClientProperties.SELECTED_STATE));

        // some of the changes are on
        assertParentsRepainted(() -> row(PRICE).checkBox().doClick());
        assertEquals(
                FlatClientProperties.SELECTED_STATE_INDETERMINATE,
                row(PAINTING).checkBox().getClientProperty(FlatClientProperties.SELECTED_STATE));

        // everything is off again
        assertParentsRepainted(() -> row(PRICE).checkBox().doClick());
        assertNull(row(PAINTING).checkBox().getClientProperty(FlatClientProperties.SELECTED_STATE));
    }

    private void assertParentsRepainted(Runnable action) {
        Set<JComponent> repainted = new HashSet<>();
        RepaintManager originalManager = RepaintManager.currentManager(panel);
        RepaintManager.setCurrentManager(new RepaintManager() {
            @Override
            public void addDirtyRegion(JComponent c, int x, int y, int w, int h) {
                repainted.add(c);
            }
        });

        try {
            action.run();
        } finally {
            RepaintManager.setCurrentManager(originalManager);
        }

        assertTrue(repainted.contains(row(MAP).checkBox()));
        assertTrue(repainted.contains(row(PAINTING).checkBox()));
    }

    @Test
    public void apply() {
        show(loaded(addMap("datamap")));
        row(PRICE).checkBox().doClick();
        panel.applyButton().doClick();

        assertEquals("2 changes applied to datamap", panel.message());
        assertEquals("1 change skipped", panel.messageDetail());
        assertEquals("", panel.warning());
    }

    @Test
    public void apply_Errors() {
        show(loaded(addMap("datamap"), "table PAINTING is no longer in “datamap”"));
        row(PRICE).checkBox().doClick();
        panel.applyButton().doClick();

        assertEquals("1 change applied to datamap", panel.message());
        assertEquals("1 change skipped", panel.messageDetail());
        assertEquals(
                "Can’t add column PAINTING.GALLERY_ID: table PAINTING is no longer in “datamap”.",
                panel.warning());
    }

    @Test
    public void apply_ManyDataMaps() {
        show(loaded(addMap("a")), loaded(addMap("b")), loaded(addMap("c")));
        assertEquals("9 changes", panel.status());

        // all changes of "a"
        row(MAP).checkBox().doClick();
        panel.applyButton().doClick();

        assertEquals("6 changes applied to b, c", panel.message());
        assertEquals("3 changes skipped", panel.messageDetail());
    }

    @Test
    public void noChanges() {
        DataMap map = addMap("datamap");
        show(new DbImportRun.Loaded(new TestImporter(map), new DbImportChanges(map, List.of())));

        assertEquals("No changes", panel.message());
        assertEquals("“datamap” already matches the database.", panel.messageDetail());
    }

    @Test
    public void failed() {
        DataMap map = addMap("datamap");
        DbImportRun.Failure failure = new DbImportRun.Failure(map, "Connection refused.");

        panel.showResult(new DbImportRun.Result(List.of(), List.of(failure)));
        assertEquals("Can’t load the database schema", panel.message());
        assertEquals("Connection refused. See Logs for details.", panel.messageDetail());

        panel.showResult(new DbImportRun.Result(List.of(loaded(addMap("other"))), List.of(failure)));
        assertEquals(5, panel.rows().size());
        assertEquals("Can’t load the database schema for “datamap”: Connection refused.", panel.warning());
    }

    @Test
    public void editedDataMap() {
        DataMap map = addMap("datamap");
        show(loaded(map));
        assertEquals("", panel.warning());

        session.dbEntityListener.dbEntityChanged(DbEntityEvent.ofChange(this, map.getDbEntity("GALLERY")));

        assertEquals(
                "“datamap” was edited after this import, so some changes may be out of date.",
                panel.warning());
        assertTrue(panel.applyButton().isEnabled());
        assertTrue(row(MAP).checkBox().isEnabled());
    }

    @Test
    public void removedDataMap() {
        DataMap a = addMap("a");
        DataMap b = addMap("b");
        show(loaded(a), loaded(b));

        session.dataMapListener.dataMapRemoved(DataMapEvent.ofRemove(this, a));
        assertEquals("3 changes", panel.status());

        session.dataMapListener.dataMapRemoved(DataMapEvent.ofRemove(this, b));
        assertEquals("No changes to review", panel.message());
    }

    /**
     * Applies nothing, and reports the errors for the first tokens.
     */
    private static class TestImporter extends ModelerDbImportAction {

        private final String[] errors;

        TestImporter(DataMap map, String... errors) {
            super(map, null, null, null, null, null);
            this.errors = errors;
        }

        @Override
        public Map<MergerToken, String> apply(Collection<MergerToken> tokens) {
            return errors.length > 0 ? Map.of(tokens.iterator().next(), errors[0]) : Map.of();
        }
    }

    private static class TestApplication extends Application {

        private final CayenneUndoManager undoManager;

        TestApplication() {
            super(DIBootstrap.createInjector(binder -> {
                    }),
                    new UIInitializer() {
                    },
                    CliArgs.parse(new String[0]));
            this.undoManager = new CayenneUndoManager(this) {
                @Override
                public synchronized void discardAllEdits() {
                }
            };
        }

        @Override
        public CayenneUndoManager getUndoManager() {
            return undoManager;
        }
    }

    /**
     * A session over a given project, that only keeps the listeners the test calls.
     */
    private static class TestSession extends ProjectSession {

        private final Project project;
        private DbEntityListener dbEntityListener;
        private DataMapListener dataMapListener;

        TestSession(Application application, Project project) {
            super(application);
            this.project = project;
        }

        @Override
        public Project project() {
            return project;
        }

        @Override
        public void addDataMapListener(DataMapListener listener) {
            this.dataMapListener = listener;
        }

        @Override
        public void addDbEntityListener(DbEntityListener listener) {
            this.dbEntityListener = listener;
        }

        @Override
        public void addDbAttributeListener(DbAttributeListener listener) {
        }

        @Override
        public void addDbRelationshipListener(DbRelationshipListener listener) {
        }

        @Override
        public void addProcedureListener(ProcedureListener listener) {
        }

        @Override
        public void addProcedureParameterListener(ProcedureParameterListener listener) {
        }
    }
}
