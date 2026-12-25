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
package org.apache.cayenne.dbsync.reverse.dbimport;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.dbsync.DbSyncModule;
import org.apache.cayenne.dbsync.merge.builders.DataMapBuilder;
import org.apache.cayenne.dbsync.merge.factory.DefaultMergerTokenFactory;
import org.apache.cayenne.dbsync.merge.factory.MergerTokenFactoryProvider;
import org.apache.cayenne.dbsync.merge.token.MergerToken;
import org.apache.cayenne.dbsync.merge.token.db.CreateTableToDb;
import org.apache.cayenne.dbsync.merge.token.model.AddColumnToModel;
import org.apache.cayenne.dbsync.merge.token.model.AddRelationshipToModel;
import org.apache.cayenne.dbsync.merge.token.model.CreateTableToModel;
import org.apache.cayenne.dbsync.naming.DefaultObjectNameGenerator;
import org.apache.cayenne.dbsync.naming.ObjectNameGenerator;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.dbsync.reverse.dbload.DbLoader;
import org.apache.cayenne.dbsync.reverse.dbload.DbLoaderDelegate;
import org.apache.cayenne.dbsync.reverse.dbload.DefaultDbLoaderDelegate;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.project.dbimport.ExcludeTable;
import org.apache.cayenne.project.dbimport.Schema;
import org.apache.cayenne.projecttools.FileProjectSaver;
import org.apache.cayenne.unit.db.TestDatabase;
import org.apache.cayenne.unit.jdbc.TestConnection;
import org.apache.cayenne.unit.jdbc.TestDataSource;
import org.apache.cayenne.util.Util;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.Marker;
import org.slf4j.event.Level;
import org.slf4j.helpers.LegacyAbstractLogger;
import org.slf4j.helpers.MessageFormatter;
import org.slf4j.helpers.NOPLogger;

import javax.sql.DataSource;
import java.io.File;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static java.util.Arrays.asList;
import static org.apache.cayenne.dbsync.merge.builders.ObjectMother.*;
import static org.junit.jupiter.api.Assertions.*;

public class DefaultDbImportActionTest {

    public static final File FILE_STUB = new File("cayenne-stub.xml") {
        @Override
        public boolean exists() {
            return true;
        }

        @Override
        public boolean canRead() {
            return true;
        }
    };

    @TempDir
    public File tempDir;

    private Database database;
    private Connection connection;
    private DbLoaderDelegate loaderDelegate;
    private ObjectNameGenerator nameGenerator;
    private RecordingLogger logger;

    @BeforeEach
    public void before() {
        database = TestDatabase.genericDatabase();
        logger = new RecordingLogger();
        connection = new TestConnection();
        loaderDelegate = new DefaultDbLoaderDelegate();
        nameGenerator = new DefaultObjectNameGenerator();
    }

    @Test
    public void newDataMapImport() throws Exception {

        DbImportConfiguration config = new TestDbImportConfiguration();
        config.setCayenneProject(new File(tempDir, "cayenne-xyz.xml"));
        config.setDataMapName("xyz");

        DbLoader dbLoader = new DbLoader(database, connection, config.getDbLoaderConfig(), loaderDelegate,
                nameGenerator) {
            @Override
            public DataMap load() {
                DataMap map = new DataMap();
                new DataMapBuilder(map).withDbEntities(2).build();
                return map;
            }
        };

        final boolean[] haveWeTriedToSave = {false};
        DefaultDbImportAction action = buildDbImportAction(new FileProjectSaver() {
            @Override
            public void save(Project project) {
                haveWeTriedToSave[0] = true;

                // Validation phase
                DataMap dataMap = project.getDataMap("xyz");
                assertNotNull(dataMap);
                assertSame(project, dataMap.getProject());
                assertEquals(2, dataMap.getDbEntities().size());
            }
        }, null, dbLoader);

        action.execute(config);

        assertTrue(haveWeTriedToSave[0], "We should try to save.");
    }

    @Test
    public void importWithFieldChanged() throws Exception {

        DbImportConfiguration config = new TestDbImportConfiguration();
        config.setCayenneProject(FILE_STUB);

        DbLoader dbLoader = new DbLoader(database, connection, config.getDbLoaderConfig(), loaderDelegate,
                nameGenerator) {
            @Override
            public DataMap load() {
                DataMap dataMap = new DataMap();
                new DataMapBuilder(dataMap).with(
                        dbEntity("ARTGROUP").attributes(
                                dbAttr("GROUP_ID").typeInt().primaryKey(),
                                dbAttr("NAME").typeVarchar(100).mandatory(),
                                dbAttr("NAME_01").typeVarchar(100).mandatory(),
                                dbAttr("PARENT_GROUP_ID").typeInt()
                        )).with(
                        objEntity("org.apache.cayenne.testdo.testmap", "ArtGroup", "ARTGROUP").attributes(
                                objAttr("name").type(String.class).dbPath("NAME")
                        ));
                return dataMap;
            }
        };

        final boolean[] haveWeTriedToSave = {false};
        DefaultDbImportAction action = buildDbImportAction(
            new FileProjectSaver() {
                @Override
                public void save(Project project) {
                    haveWeTriedToSave[0] = true;

                    // Validation phase
                    DataMap rootNode = project.getDataMap("map");
                    assertEquals(1, rootNode.getObjEntities().size());
                    assertEquals(1, rootNode.getDbEntityMap().size());

                    DbEntity entity = rootNode.getDbEntity("ARTGROUP");
                    assertNotNull(entity);
                    assertEquals(4, entity.getAttributes().size());
                    assertNotNull(entity.getAttribute("NAME_01"));
                }
            },

            source -> projectWith(new DataMapBuilder(new DataMap("map"))
                    .with(
                        dbEntity("ARTGROUP").attributes(
                                dbAttr("GROUP_ID").typeInt().primaryKey(),
                                dbAttr("NAME").typeVarchar(100).mandatory(),
                                dbAttr("PARENT_GROUP_ID").typeInt()
                        ))
                    .with(
                        objEntity("org.apache.cayenne.testdo.testmap", "ArtGroup", "ARTGROUP").attributes(
                                objAttr("name").type(String.class).dbPath("NAME")
                        ))
                    .build())
                , dbLoader
        );

        action.execute(config);

        assertTrue(haveWeTriedToSave[0], "We should try to save.");
    }

    @Test
    public void importWithoutChanges() throws Exception {
        DbImportConfiguration config = new TestDbImportConfiguration();
        config.setCayenneProject(FILE_STUB);

        DbLoader dbLoader = new DbLoader(database, connection, config.getDbLoaderConfig(), loaderDelegate,
                nameGenerator) {
            @Override
            public DataMap load() {
                DataMap dataMap = new DataMap();
                new DataMapBuilder(dataMap).with(
                        dbEntity("ARTGROUP").attributes(
                                dbAttr("NAME").typeVarchar(100).mandatory()
                        ));
                return dataMap;
            }
        };

        RecordingProjectSaver projectSaver = new RecordingProjectSaver();

        AtomicInteger projectLoads = new AtomicInteger();
        ProjectLoader projectLoader = source -> {
            projectLoads.incrementAndGet();
            return projectWith(new DataMapBuilder(new DataMap("map")).with(
                    dbEntity("ARTGROUP").attributes(
                            dbAttr("NAME").typeVarchar(100).mandatory()
                    )).build());
        };

        DefaultDbImportAction action = buildDbImportAction(projectSaver, projectLoader, dbLoader);

        action.execute(config);

        // no changes - nothing is saved, but the existing map is still loaded to compare against
        assertEquals(0, projectSaver.saves);
        assertEquals(1, projectLoads.get());
        assertEquals("map", config.getDataMapName());
    }

    @Test
    public void importWithDbError() throws Exception {
        DbImportConfiguration params = new TestDbImportConfiguration();
        params.setCayenneProject(new File(tempDir, "cayenne-xyz.xml"));
        params.setDataMapName("xyz");

        DbLoader dbLoader = new DbLoader(database, connection, params.getDbLoaderConfig(), loaderDelegate,
                nameGenerator) {
            @Override
            public DataMap load() throws SQLException {
                throw new SQLException();
            }
        };

        RecordingProjectSaver projectSaver = new RecordingProjectSaver();

        DefaultDbImportAction action = buildDbImportAction(projectSaver, null, dbLoader);

        assertThrows(SQLException.class, () -> action.execute(params));

        assertEquals(0, projectSaver.saves);
    }

    @Test
    public void dataMapDbImport() throws Exception {
        DataMap map = new DataMap("map");
        map.setDbImport(dbImport());
        DbImportConfiguration config = new DbImportConfiguration();
        config.setUseDataMapDbImport(true);
        config.setNamingStrategy("org.example.NameGenerator");

        DefaultDbImportAction action = buildDbImportAction(null, null, null);
        action.applyDataMapDbImport(map, config, null, null);

        assertEquals("org.example", config.getDefaultPackage());
        assertEquals("ARTIST", config.getMeaningfulPkTables());
        // not a part of the DataMap settings
        assertEquals("org.example.NameGenerator", config.getNamingStrategy());
        assertTrue(config.getDbLoaderConfig().isSkipPrimaryKeyLoading());
        assertArrayEquals(new String[]{"TABLE"}, config.getDbLoaderConfig().getTableTypes());
        assertEquals("SCHEMA_01", config.getDbLoaderConfig().getFiltersConfig().getCatalogs()[0].schemas[0].name);
        assertEquals(List.of(), logger.warnings);

        // building the filters doesn't change the settings of the DataMap
        assertEquals(1, map.getDbImport().getExcludeTables().size());
    }

    @Test
    public void dataMapDbImportSkipped() throws Exception {
        DataMap map = new DataMap("map");
        map.setDbImport(dbImport());
        DbImportConfiguration config = new DbImportConfiguration();

        DefaultDbImportAction action = buildDbImportAction(null, null, null);
        action.applyDataMapDbImport(map, config, null, null);

        assertNull(config.getDefaultPackage());
        assertFalse(config.getDbLoaderConfig().isSkipPrimaryKeyLoading());
        assertEquals(List.of("Found several dbimport configs. DataMap dbimport config was skipped. "
                + "Configuration selected from build file"), logger.warnings);
    }

    @Test
    public void dataMapDbImportMissing() throws Exception {
        DbImportConfiguration config = new DbImportConfiguration();
        config.setUseDataMapDbImport(true);

        DefaultDbImportAction action = buildDbImportAction(null, null, null);
        action.applyDataMapDbImport(new DataMap("map"), config, null, null);

        // no target DataMap yet
        action.applyDataMapDbImport(null, config, null, null);

        assertNull(config.getDefaultPackage());
        String missing = "Missing dbimport config. Database is imported completely.";
        assertEquals(List.of(missing, missing), logger.warnings);
    }

    @Test
    public void targetDataMapNameNotSet() throws Exception {
        DbImportConfiguration config = new DbImportConfiguration();
        config.setCayenneProject(FILE_STUB);

        DataMap map = new DataMap("map");
        DefaultDbImportAction action = buildDbImportAction(null, source -> projectWith(map), null);

        assertSame(map, action.existingTargetMap(config));
        assertEquals("map", config.getDataMapName());
    }

    @Test
    public void targetDataMapNameNotSetAmbiguous() throws Exception {
        DbImportConfiguration config = new DbImportConfiguration();
        config.setCayenneProject(FILE_STUB);

        DefaultDbImportAction action = buildDbImportAction(null,
                source -> projectWith(new DataMap("map2"), new DataMap("map1")), null);

        CayenneRuntimeException e = assertThrows(CayenneRuntimeException.class,
                () -> action.existingTargetMap(config));
        assertTrue(e.getMessage().contains("[map1, map2]"), e.getMessage());
    }

    @Test
    public void targetDataMapNameNotSetNoProject() throws Exception {
        DbImportConfiguration config = new DbImportConfiguration();
        config.setCayenneProject(new File(tempDir, "cayenne-xyz.xml"));

        DefaultDbImportAction action = buildDbImportAction(null, null, null);

        CayenneRuntimeException e = assertThrows(CayenneRuntimeException.class,
                () -> action.existingTargetMap(config));
        assertTrue(e.getMessage().contains("does not exist"), e.getMessage());
    }

    @Test
    public void targetDataMapNotInProject() throws Exception {
        DbImportConfiguration config = new DbImportConfiguration();
        config.setCayenneProject(FILE_STUB);
        config.setDataMapName("other");

        DefaultDbImportAction action = buildDbImportAction(null, source -> projectWith(new DataMap("map")), null);

        assertNull(action.existingTargetMap(config));
    }

    @Test
    public void projectNotSet() throws Exception {
        DbImportConfiguration config = new DbImportConfiguration();
        config.setDataMapName("map");

        DefaultDbImportAction action = buildDbImportAction(null, null, null);
        assertThrows(CayenneRuntimeException.class, () -> action.existingTargetMap(config));
    }

    private static Project projectWith(DataMap... dataMaps) {
        Project project = new Project();
        for (DataMap dataMap : dataMaps) {
            dataMap.setProject(project);
            project.getDataMaps().add(dataMap);
        }
        return project;
    }

    private static DbImport dbImport() {
        DbImport dbImport = new DbImport();
        dbImport.setDefaultPackage("org.example");
        dbImport.setMeaningfulPkTables("ARTIST");
        dbImport.setSkipPrimaryKeyLoading(true);
        dbImport.addTableType("TABLE");
        dbImport.addSchema(new Schema("SCHEMA_01"));
        dbImport.addExcludeTable(new ExcludeTable("TMP_.*"));
        return dbImport;
    }

    private DefaultDbImportAction buildDbImportAction(FileProjectSaver projectSaver, ProjectLoader projectLoader,
                                                      DbLoader dbLoader) {

        MergerTokenFactoryProvider mergerTokenFactoryProvider =
                new MergerTokenFactoryProvider(Map.of(), new DefaultMergerTokenFactory());

        // no loader - no Cayenne project to load
        ProjectLoader loader = projectLoader != null ? projectLoader : source -> {
            throw new UnsupportedOperationException("Unexpected project load: " + source);
        };

        DatabaseFactories databaseFactories = new DatabaseFactories(Map.of(), Map.of());
        return new DefaultDbImportAction(logger, projectSaver, databaseFactories, mergerTokenFactoryProvider, loader) {

            @Override
            protected Database database(String dialect, DataSource dataSource) {
                return database;
            }

            protected DbLoader createDbLoader(Database database,
                                               Connection connection,
                                               DbImportConfiguration config) {
                return dbLoader;
            }
        };
    }

    @Test
    public void saveLoadedNewProject() throws Exception {
        File projectFile = new File(tempDir, "cayenne-testProject2.xml");
        DbImportConfiguration params = new DbImportConfiguration();
        params.setCayenneProject(projectFile);

        createDbImportAction().saveLoaded(new DataMap("testSaveLoaded2"), params);

        // the DataMap is saved in the project file
        assertEquals(List.of("cayenne-testProject2.xml"), List.of(tempDir.list()));
        String projectContents = Files.readString(projectFile.toPath());
        assertTrue(projectContents.contains("http://cayenne.apache.org/schema/15/"), "Has no project version saved");
        assertTrue(projectContents.contains("<dataMap name=\"testSaveLoaded2\""), projectContents);
    }

    @Test
    public void saveLoadedWithNonEmptyProject() throws Exception {
        File projectFile = new File(tempDir, "cayenne-testProject3.xml");
        Files.writeString(projectFile.toPath(), """
                <?xml version="1.0" encoding="utf-8"?>
                <project xmlns="http://cayenne.apache.org/schema/15/project">
                	<dataMap name="other"/>
                </project>
                """);

        DbImportConfiguration params = new DbImportConfiguration();
        params.setCayenneProject(projectFile);

        createDbImportAction().saveLoaded(new DataMap("testSaveLoaded3"), params);

        assertEquals(List.of("cayenne-testProject3.xml"), List.of(tempDir.list()));
        String projectContents = Files.readString(projectFile.toPath());
        assertTrue(projectContents.contains("<dataMap name=\"other\""), projectContents);
        assertTrue(projectContents.contains("<dataMap name=\"testSaveLoaded3\""), projectContents);
    }

    @Test
    public void saveLoadedReplacesDataMap() throws Exception {
        File projectFile = new File(tempDir, "cayenne-testProject4.xml");
        Files.writeString(projectFile.toPath(), """
                <?xml version="1.0" encoding="utf-8"?>
                <project xmlns="http://cayenne.apache.org/schema/15/project">
                	<dataMap name="testSaveLoaded4">
                		<dbEntity name="test">
                			<dbAttribute name="test" type="INTEGER"/>
                		</dbEntity>
                	</dataMap>
                </project>
                """);

        DbImportConfiguration params = new DbImportConfiguration();
        params.setCayenneProject(projectFile);

        createDbImportAction().saveLoaded(new DataMap("testSaveLoaded4"), params);

        String projectContents = Files.readString(projectFile.toPath());
        assertEquals(1, Util.countMatches(projectContents, "<dataMap name=\"testSaveLoaded4\""), projectContents);
        assertFalse(projectContents.contains("<dbEntity"), projectContents);
    }

    private static DefaultDbImportAction createDbImportAction() {
        Logger log = NOPLogger.NOP_LOGGER;
        Injector i = DIBootstrap.createInjector(new DbSyncModule(), new ToolsModule(log), new DbImportModule());
        return (DefaultDbImportAction) i.getInstance(DbImportAction.class);
    }

    @Test
    public void mergeTokensSorting() {
        LinkedList<MergerToken> tokens = new LinkedList<>();
        tokens.add(new AddColumnToModel(null, null));
        tokens.add(new AddRelationshipToModel(null, null));
        tokens.add(new CreateTableToDb(null));
        tokens.add(new CreateTableToModel(null));

        assertEquals(asList("CreateTableToDb", "CreateTableToModel", "AddColumnToModel", "AddRelationshipToModel"),
                toClasses(DefaultDbImportAction.sort(tokens)));
    }

    private List<String> toClasses(List<MergerToken> sort) {
        LinkedList<String> res = new LinkedList<>();
        for (MergerToken mergerToken : sort) {
            res.add(mergerToken.getClass().getSimpleName());
        }
        return res;
    }

    /**
     * A configuration whose DataSource hands out an in-memory connection stub.
     */
    static class TestDbImportConfiguration extends DbImportConfiguration {

        @Override
        public DataSource createDataSource() {
            return new TestDataSource();
        }
    }

    /**
     * A saver that counts the saves, instead of writing the files.
     */
    static class RecordingProjectSaver extends FileProjectSaver {

        int saves;

        @Override
        public void save(Project project) {
            saves++;
        }
    }

    /**
     * A logger that keeps the WARN messages, and drops the rest.
     */
    static class RecordingLogger extends LegacyAbstractLogger {

        final List<String> warnings = new ArrayList<>();

        @Override
        protected String getFullyQualifiedCallerName() {
            return null;
        }

        @Override
        protected void handleNormalizedLoggingCall(Level level, Marker marker, String messagePattern,
                                                   Object[] arguments, Throwable throwable) {
            if (level == Level.WARN) {
                warnings.add(MessageFormatter.basicArrayFormat(messagePattern, arguments));
            }
        }

        @Override
        public boolean isTraceEnabled() {
            return false;
        }

        @Override
        public boolean isDebugEnabled() {
            return false;
        }

        @Override
        public boolean isInfoEnabled() {
            return false;
        }

        @Override
        public boolean isWarnEnabled() {
            return true;
        }

        @Override
        public boolean isErrorEnabled() {
            return false;
        }
    }
}
