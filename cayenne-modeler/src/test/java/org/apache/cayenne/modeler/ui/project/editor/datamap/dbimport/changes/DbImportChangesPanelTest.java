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
import org.apache.cayenne.modeler.EventDispatchThreadExtension;
import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.modeler.event.display.EditorPart;
import org.apache.cayenne.modeler.event.model.DataMapEvent;
import org.apache.cayenne.modeler.event.model.DataMapListener;
import org.apache.cayenne.modeler.event.model.DbAttributeListener;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.event.model.DbEntityListener;
import org.apache.cayenne.modeler.event.model.DbRelationshipListener;
import org.apache.cayenne.modeler.event.model.ProcedureListener;
import org.apache.cayenne.modeler.event.model.ProcedureParameterListener;
import org.apache.cayenne.modeler.platform.UIInitializer;
import org.apache.cayenne.modeler.pref.dbconnector.DBConnector;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.rows.RowListMouse;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.runner.ModelerDbImportAction;
import org.apache.cayenne.modeler.undo.CayenneUndoManager;
import org.apache.cayenne.project.Project;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.LookAndFeel;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import java.awt.SecondaryLoop;
import java.awt.Toolkit;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(EventDispatchThreadExtension.class)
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
        return panel.rowList().getRows().get(index);
    }

    // clicks on the checkbox of a row
    private void check(int index) {
        press(index, 8 + 20 * row(index).level() + 16 + 5);
    }

    private void press(int index, int x) {
        DbImportChangesList list = panel.rowList();
        list.setSize(600, 400);
        RowListMouse.press(list, index, x);
    }

    @Test
    public void idle() {
        assertEquals("No changes to review", panel.message());
        assertEquals("", panel.status());
    }

    @Test
    public void selection() {
        show(loaded(addMap("datamap")));

        assertEquals(5, panel.rowList().getRows().size());
        assertEquals("3 changes", panel.status());
        assertTrue(row(MAP).isSelected());

        check(GALLERY_ID);

        assertEquals("1 of 3 changes selected", panel.status());
        assertFalse(row(GALLERY).isSelected());
        assertFalse(row(GALLERY).isEnabled());
        assertEquals("needs column PAINTING.GALLERY_ID", row(GALLERY).reason());
        assertEquals("", row(GALLERY_ID).reason());
        for (int i : new int[]{MAP, PAINTING}) {
            assertTrue(row(i).isPartial());
        }

        check(PRICE);
        assertFalse(panel.applyButton().isEnabled());

        check(MAP);
        assertEquals("3 changes", panel.status());
        assertTrue(panel.applyButton().isEnabled());
        assertTrue(row(GALLERY).isEnabled());
        assertFalse(row(MAP).isPartial());
    }

    @Test
    public void selection_ParentRepainted() {
        show(loaded(addMap("datamap")));

        // everything is off
        check(MAP);
        assertFalse(row(PAINTING).isSelected());
        assertFalse(row(PAINTING).isPartial());

        // some of the changes are on
        check(PRICE);
        assertTrue(row(PAINTING).isPartial());

        // everything is off again
        check(PRICE);
        assertFalse(row(PAINTING).isPartial());
    }

    @Test
    public void collapse() {
        show(loaded(addMap("datamap")));

        press(PAINTING, 8 + 20 + 5);
        assertEquals(2, panel.rowList().getRows().size());
        press(PAINTING, 8 + 20 + 5);
        assertEquals(5, panel.rowList().getRows().size());
        assertEquals("3 changes", panel.status());
    }

    @Test
    public void apply() {
        show(loaded(addMap("datamap")));
        check(PRICE);
        panel.applyButton().doClick();

        assertEquals("2 changes applied to datamap", panel.message());
        assertEquals("1 change skipped", panel.messageDetail());
        assertEquals("", panel.warning());
        assertEquals(project.getDataMaps(), session.displayed);
    }

    @Test
    public void apply_Errors() {
        show(loaded(addMap("datamap"), "table PAINTING is no longer in “datamap”"));
        check(PRICE);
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
        check(MAP);
        panel.applyButton().doClick();

        assertEquals("6 changes applied to b, c", panel.message());
        assertEquals("3 changes skipped", panel.messageDetail());
        assertEquals(List.of(project), session.displayed);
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
        assertEquals(5, panel.rowList().getRows().size());
        assertEquals("Can’t load the database schema for “datamap”: Connection refused.", panel.warning());
    }

    @Test
    public void refresh() {
        DataMap a = addMap("a");
        DataMap b = addMap("b");
        assertFalse(panel.refreshButton().isVisible());

        // the import fails, as the DataMaps have no import settings
        panel.run(Map.of(a, new DBConnector(), b, new DBConnector()));
        waitForImport();
        assertTrue(panel.warning().contains("“a”"), panel.warning());
        assertTrue(panel.warning().contains("“b”"), panel.warning());
        assertFalse(panel.refreshButton().isVisible());

        // only the DataMaps that are still in the project are imported again
        project.getDataMaps().remove(b);
        show(loaded(a));
        assertTrue(panel.refreshButton().isVisible());

        panel.refreshButton().doClick();
        assertEquals("Reading the database schema…", panel.message());
        assertFalse(panel.refreshButton().isVisible());
        waitForImport();
        assertEquals("", panel.warning());
        assertEquals("No DB Import configuration in “a”. See Logs for details.", panel.messageDetail());
    }

    // the import reports its result on the event dispatch thread, so keep processing the events while waiting
    private void waitForImport() {
        SecondaryLoop loop = Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
        long end = System.currentTimeMillis() + 10_000;
        Timer timer = new Timer(20, e -> {
            if (!panel.message().startsWith("Reading") || System.currentTimeMillis() >= end) {
                loop.exit();
            }
        });
        timer.start();
        loop.enter();
        timer.stop();
        assertEquals("Can’t load the database schema", panel.message());
    }

    @Test
    public void editedDataMap() {
        DataMap map = addMap("datamap");
        show(loaded(map));
        assertEquals("", panel.warning());

        session.dbEntityListener.dbEntityChanged(DbEntityEvent.ofChange(map.getDbEntity("GALLERY")));

        assertEquals(
                "“datamap” was edited after this import, so some changes may be out of date.",
                panel.warning());
        assertTrue(panel.applyButton().isEnabled());
        assertTrue(row(MAP).isEnabled());
    }

    @Test
    public void removedDataMap() {
        DataMap a = addMap("a");
        DataMap b = addMap("b");
        show(loaded(a), loaded(b));

        session.dataMapListener.dataMapRemoved(DataMapEvent.ofRemove(a));
        assertEquals("3 changes", panel.status());

        session.dataMapListener.dataMapRemoved(DataMapEvent.ofRemove(b));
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

        final List<Object> displayed = new ArrayList<>();

        private final Project project;
        private DbEntityListener dbEntityListener;
        private DataMapListener dataMapListener;

        TestSession(Application application, Project project) {
            super(application);
            this.project = project;
        }

        @Override
        public DataMap getSelectedDataMap() {
            return null;
        }

        @Override
        public void navigateTo(Object object, EditorPart editorPart, EditorHighlights highlights) {
            displayed.add(object);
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
