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

import org.apache.cayenne.dbsync.DbSyncModule;
import org.apache.cayenne.dbsync.merge.token.MergerToken;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportAction;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfiguration;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportModule;
import org.apache.cayenne.dbsync.reverse.filters.FiltersConfig;
import org.apache.cayenne.dbsync.reverse.filters.PatternFilter;
import org.apache.cayenne.dbsync.reverse.filters.TableFilter;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.EntityResolver;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.runner.ModelerDbImportAction;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.projecttools.ProjectSaver;
import org.apache.cayenne.projecttools.ProjectToolsModule;
import org.hsqldb.jdbc.JDBCDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DbImportChangesTest {

    private JDBCDataSource dataSource;
    private DataMap map;
    private ModelerDbImportAction importer;
    private DbImportChanges changes;

    @BeforeEach
    public void before() throws Exception {
        dataSource = new JDBCDataSource();
        dataSource.setUrl("jdbc:hsqldb:mem:DbImportChangesTest");
        dataSource.setUser("sa");

        sql("""
                CREATE TABLE ARTIST (ID INT PRIMARY KEY, NAME VARCHAR(100))""", """
                CREATE TABLE GALLERY (ID INT PRIMARY KEY, NAME VARCHAR(100))""", """
                CREATE TABLE PAINTING (ID INT PRIMARY KEY, PRICE INT, OLD_ID INT,
                    CONSTRAINT FK_OLD FOREIGN KEY (OLD_ID) REFERENCES ARTIST (ID))""", """
                CREATE TABLE EXHIBIT (ID INT PRIMARY KEY, GALLERY_ID INT,
                    CONSTRAINT FK_EXHIBIT FOREIGN KEY (GALLERY_ID) REFERENCES GALLERY (ID))""");

        Project project = new Project();
        map = new DataMap("datamap");
        map.setProject(project);
        project.getDataMaps().add(map);
        map.setNamespace(new EntityResolver(List.of(map)));

        load();
        assertEquals(4, changes.all().size());
        assertEquals(Map.of(), importer.apply(changes.takeSelectedTokens()));
        assertEquals(4, map.getDbEntities().size());
    }

    @AfterEach
    public void after() throws SQLException {
        sql("SHUTDOWN");
    }

    private void sql(String... statements) throws SQLException {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            for (String sql : statements) {
                st.execute(sql);
            }
        }
    }

    private void load() throws Exception {
        DbImportConfiguration config = new DbImportConfiguration();
        config.setDriver("org.hsqldb.jdbc.JDBCDriver");
        config.setUrl("jdbc:hsqldb:mem:DbImportChangesTest");
        config.setUsername("sa");
        config.setTableTypes(new String[]{"TABLE"});
        config.getDbLoaderConfig().setFiltersConfig(
                FiltersConfig.create(null, "PUBLIC", TableFilter.everything(), PatternFilter.INCLUDE_NOTHING));

        importer = (ModelerDbImportAction) DIBootstrap.createInjector(
                new ProjectToolsModule(),
                new DbSyncModule(),
                new ToolsModule(LoggerFactory.getLogger(DbImportChangesTest.class)),
                new DbImportModule(),
                b -> {
                    b.bind(DataMap.class).toInstance(map);
                    b.bind(ProjectSaver.class).toInstance(new NoSaver());
                    b.bind(DbImportAction.class).to(ModelerDbImportAction.class);
                }).getInstance(DbImportAction.class);
        importer.execute(config);
        changes = new DbImportChanges(map, importer.getTokens());
    }

    private void changeSchema() throws SQLException {
        sql(
                "ALTER TABLE ARTIST ALTER COLUMN NAME SET DATA TYPE VARCHAR(255)",
                "ALTER TABLE ARTIST ADD COLUMN BIRTH_DATE DATE",
                "ALTER TABLE PAINTING ADD COLUMN GALLERY_ID INT",
                "ALTER TABLE PAINTING ADD CONSTRAINT FK_G FOREIGN KEY (GALLERY_ID) REFERENCES GALLERY (ID)",
                "ALTER TABLE PAINTING ALTER COLUMN PRICE SET NOT NULL",
                "ALTER TABLE PAINTING DROP CONSTRAINT FK_OLD",
                "ALTER TABLE PAINTING DROP COLUMN OLD_ID",
                "DROP TABLE EXHIBIT",
                """
                CREATE TABLE AWARD (ID INT PRIMARY KEY, ARTIST_ID INT,
                    CONSTRAINT FK_AWARD FOREIGN KEY (ARTIST_ID) REFERENCES ARTIST (ID))""");
    }

    private DbImportChange change(String string) {
        return changes.all().stream().filter(c -> c.toString().equals(string)).findFirst().orElseThrow(
                () -> new AssertionError("No '" + string + "' in " + changes.all()));
    }

    private List<String> selected() {
        return changes.all().stream().filter(changes::isSelected).map(DbImportChange::toString).toList();
    }

    @Test
    public void noChanges() throws Exception {
        load();
        assertEquals(List.of(), changes.all());
        assertEquals(List.of(), changes.groups());
    }

    @Test
    public void groups() throws Exception {
        changeSchema();
        load();

        List<String> rows = new ArrayList<>();
        for (DbImportChanges.Group group : changes.groups()) {
            rows.add(group.self() != null ? group.self().toString() : group.name());
            group.children().forEach(c -> rows.add("  " + c.type() + " " + c.name() + " " + c.detail()));
        }

        assertEquals("""
                ARTIST
                  ADD BIRTH_DATE DATE
                  CHANGE NAME VARCHAR(100) → VARCHAR(255)
                  ADD awards to many, ID = AWARD.ARTIST_ID
                  REMOVE paintings to many, ID = PAINTING.OLD_ID
                ADD table AWARD
                REMOVE table EXHIBIT
                GALLERY
                  REMOVE exhibits to many, ID = EXHIBIT.GALLERY_ID
                  ADD paintings to many, ID = PAINTING.GALLERY_ID
                PAINTING
                  ADD GALLERY_ID INTEGER
                  REMOVE OLD_ID INTEGER
                  CHANGE PRICE NULL → NOT NULL
                  ADD gallery to one, GALLERY_ID = GALLERY.ID
                  REMOVE old to one, OLD_ID = ARTIST.ID""", String.join("\n", rows));
    }

    @Test
    public void toggle_ColumnTurnsOffRelationships() throws Exception {
        changeSchema();
        load();

        DbImportChange column = change("ADD column PAINTING.GALLERY_ID");
        DbImportChange toOne = change("ADD relationship PAINTING.gallery");
        DbImportChange toMany = change("ADD relationship GALLERY.paintings");

        changes.toggle(List.of(column));
        assertFalse(changes.isSelected(column));
        assertNull(changes.blocker(column));
        assertFalse(changes.isSelected(toOne));
        assertEquals(column, changes.blocker(toOne));
        assertFalse(changes.isSelected(toMany));
        assertEquals(column, changes.blocker(toMany));

        // a blocked change stays off
        changes.toggle(List.of(toOne));
        assertFalse(changes.isSelected(toOne));
        changes.toggle(List.of(toOne, toMany, column));
        assertEquals(changes.all().size(), changes.selectedCount());
    }

    @Test
    public void toggle_BothSidesOfRelationship() throws Exception {
        changeSchema();
        load();

        DbImportChange toOne = change("ADD relationship PAINTING.gallery");
        DbImportChange toMany = change("ADD relationship GALLERY.paintings");

        changes.toggle(List.of(toOne));
        assertFalse(changes.isSelected(toOne));
        assertNull(changes.blocker(toOne));
        assertFalse(changes.isSelected(toMany));

        changes.toggle(List.of(toOne));
        assertTrue(changes.isSelected(toOne));
        assertTrue(changes.isSelected(toMany));
    }

    @Test
    public void toggle_RemovedNeedsRelationshipRemoved() throws Exception {
        changeSchema();
        load();

        DbImportChange relationship = change("REMOVE relationship PAINTING.old");
        DbImportChange column = change("REMOVE column PAINTING.OLD_ID");
        changes.toggle(List.of(relationship));
        assertFalse(changes.isSelected(column));
        assertNotNull(changes.blocker(column));

        DbImportChange exhibits = change("REMOVE relationship GALLERY.exhibits");
        changes.toggle(List.of(exhibits));
        assertEquals(exhibits, changes.blocker(change("REMOVE table EXHIBIT")));
    }

    @Test
    public void toggle_All() throws Exception {
        changeSchema();
        load();

        changes.toggle(changes.all());
        assertEquals(List.of(), selected());
        changes.toggle(changes.all());
        assertEquals(changes.all().size(), changes.selectedCount());
    }

    @Test
    public void apply_All() throws Exception {
        changeSchema();
        load();

        assertEquals(Map.of(), importer.apply(changes.takeSelectedTokens()));

        assertNull(map.getDbEntity("EXHIBIT"));
        assertNotNull(map.getDbEntity("AWARD"));
        assertEquals(255, map.getDbEntity("ARTIST").getAttribute("NAME").getMaxLength());

        load();
        assertEquals(List.of(), changes.all());
    }

    // whatever is turned off, the rest is applied with no errors, and the next import finds what was turned off
    @Test
    public void apply_WithoutOne() throws Exception {
        changeSchema();
        load();
        int count = changes.all().size();

        for (int i = 0; i < count; i++) {
            after();
            before();
            changeSchema();
            load();

            DbImportChange off = changes.all().get(i);
            changes.toggle(List.of(off));
            Set<String> skipped = Set.copyOf(changes.all().stream()
                    .filter(c -> !changes.isSelected(c))
                    .map(DbImportChange::toString)
                    .toList());

            Map<MergerToken, String> errors = importer.apply(changes.takeSelectedTokens());
            assertEquals(Map.of(), errors, () -> "without " + off);

            for (DbEntity entity : map.getDbEntities()) {
                entity.getRelationships().forEach(r -> {
                    assertNotNull(r.getTargetEntity(), () -> r.getName() + " without " + off);
                    r.getJoins().forEach(j -> {
                        assertNotNull(j.getSource(), () -> r.getName() + " without " + off);
                        assertNotNull(j.getTarget(), () -> r.getName() + " without " + off);
                    });
                });
            }

            load();
            assertTrue(changes.all().stream().map(DbImportChange::toString).toList().containsAll(skipped),
                    () -> "without " + off + ": skipped " + skipped + ", found " + changes.all());
        }
    }

    @Test
    public void apply_EditedDataMap() throws Exception {
        changeSchema();
        load();

        DbEntity artist = map.getDbEntity("ARTIST");
        map.removeDbEntity("PAINTING", true);
        artist.removeAttribute("NAME");

        Set<String> messages = new DbImportRun.Loaded(importer, changes).apply();
        assertTrue(messages.contains(
                "Can’t change column PAINTING.PRICE: table PAINTING is no longer in “datamap”."), messages::toString);
        assertTrue(messages.contains(
                "Can’t change column ARTIST.NAME: column ARTIST.NAME is no longer in “datamap”."), messages::toString);

        // the rest is still applied
        assertNotNull(artist.getAttribute("BIRTH_DATE"));
        assertNotNull(map.getDbEntity("AWARD"));
        assertNull(map.getDbEntity("EXHIBIT"));
    }

    private static class NoSaver implements ProjectSaver {

        @Override
        public void save(Project project) {
        }

        @Override
        public void saveAs(Project project, File file) {
        }
    }
}
