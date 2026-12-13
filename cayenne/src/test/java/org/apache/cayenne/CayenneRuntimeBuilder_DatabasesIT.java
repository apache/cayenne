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
package org.apache.cayenne;

import org.apache.cayenne.datasource.CayenneDataSource;
import org.apache.cayenne.datasource.ManagedPoolingDataSource;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.Dialects;
import org.apache.cayenne.db.JdbcPkGenerator;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.db.generic.GenericDatabase;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.apache.cayenne.unit.TestProject;
import org.apache.cayenne.unit.jdbc.TestDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

public class CayenneRuntimeBuilder_DatabasesIT {

    // a DB of our own, unrelated to the shared test DB, to tell apart the DataSource built off the properties
    private static final String PROPS_URL = "jdbc:hsqldb:mem:dnf_props";
    private static final String SHARED_PROPS_URL = "jdbc:hsqldb:mem:dnf_props_shared";
    private static final String SCHEMA_URL = "jdbc:hsqldb:mem:dnf_schema";
    private static final String NO_SCHEMA_URL = "jdbc:hsqldb:mem:dnf_no_schema";
    private static final String PROPS_DRIVER = "org.hsqldb.jdbcDriver";

    private CayenneRuntime runtime;

    @AfterEach
    public void stopRuntime() {
        if (runtime != null) {
            runtime.shutdown();
            runtime = null;
        }
    }

    // a runtime of the test project, with the shared test DB as the default Database, and the given extra Databases
    private CayenneRuntime runtime(Module module, Database.Builder... databases) {
        CayenneRuntimeBuilder builder = CayenneRuntime.of()
                .addProject(CayenneProjects.TESTMAP_PROJECT)
                .addModule(TestProject.module())
                .addModule(module)
                .defaultDatabase(CayenneTestsEnv.COMMON_SCHEMA.dataSource());

        for (Database.Builder database : databases) {
            builder.addDatabase(database);
        }

        runtime = builder.build();
        return runtime;
    }

    private CayenneRuntime runtime(Database.Builder... databases) {
        return runtime(b -> {}, databases);
    }

    // a runtime with the "testmap" DataMap linked to the given Database
    private CayenneRuntime runtimeWithTestmap(Database.Builder database) {
        runtime = CayenneRuntime.of()
                .addProject(CayenneProjects.TESTMAP_PROJECT)
                .addModule(TestProject.module())
                .addDatabase(database, "testmap")
                .build();
        return runtime;
    }

    @Test
    public void name() {
        Database database = runtime(Database.of("n1")
                .dataSource(CayenneTestsEnv.COMMON_SCHEMA.dataSource())).getDatabase("n1");

        assertEquals("n1", database.getName());
    }

    @Test
    public void dataSourceFromBuilder() throws Exception {
        DataSource dataSource = CayenneTestsEnv.COMMON_SCHEMA.dataSource();
        Database database = runtime(Database.of("n1").dataSource(dataSource)).getDatabase("n1");

        assertNotNull(database.getDataSource());
        assertSame(dataSource, database.getDataSource().unwrap(DataSource.class));
    }

    @Test
    public void builderChangedAfterRuntimeBuild() throws Exception {
        DataSource dataSource = CayenneTestsEnv.COMMON_SCHEMA.dataSource();
        Database.Builder builder = Database.of("n1").dataSource(dataSource);
        CayenneRuntime runtime = runtime(builder);

        // the Database is created lazily, but from the settings the builder had when the runtime was built
        builder.dataSource(new TestDataSource().failGetConnection(new SQLException("DB is down")));
        assertSame(dataSource, runtime.getDatabase("n1").getDataSource().unwrap(DataSource.class));
    }

    @Test
    public void dataSourceFromProperties() throws Exception {

        // a dedicated DB, so that the assertions below can't be satisfied by the shared test DataSource. And a
        // builder with no DataSource of its own
        Database database = runtime(b -> CoreModule.extend(b)
                        .setProperty(RuntimeProperties.JDBC_URL_PROPERTY + ".n1", PROPS_URL)
                        .setProperty(RuntimeProperties.JDBC_DRIVER_PROPERTY + ".n1", PROPS_DRIVER)
                        .setProperty(RuntimeProperties.JDBC_USERNAME_PROPERTY + ".n1", "sa")
                        .setProperty(RuntimeProperties.JDBC_PASSWORD_PROPERTY + ".n1", "")
                        .setProperty(RuntimeProperties.JDBC_MIN_CONNECTIONS_PROPERTY + ".n1", "1")
                        .setProperty(RuntimeProperties.JDBC_MAX_CONNECTIONS_PROPERTY + ".n1", "2"),
                Database.of("n1")).getDatabase("n1");

        DataSource dataSource = database.getDataSource().unwrap(DataSource.class);
        assertNotSame(CayenneTestsEnv.COMMON_SCHEMA.dataSource(), dataSource);

        // pooling is only turned on by the connection count properties, so this proves they were read too
        assertInstanceOf(ManagedPoolingDataSource.class, dataSource);

        try (Connection c = database.getDataSource().getConnection()) {
            assertEquals(PROPS_URL, c.getMetaData().getURL());
        }
    }

    @Test
    public void dataSourceFromProperties_ClosedOnShutdown() throws Exception {
        DataSource pool = runtime(b -> CoreModule.extend(b)
                        .setProperty(RuntimeProperties.JDBC_URL_PROPERTY + ".n1", PROPS_URL)
                        .setProperty(RuntimeProperties.JDBC_DRIVER_PROPERTY + ".n1", PROPS_DRIVER)
                        .setProperty(RuntimeProperties.JDBC_USERNAME_PROPERTY + ".n1", "sa")
                        .setProperty(RuntimeProperties.JDBC_PASSWORD_PROPERTY + ".n1", "")
                        .setProperty(RuntimeProperties.JDBC_MIN_CONNECTIONS_PROPERTY + ".n1", "1")
                        .setProperty(RuntimeProperties.JDBC_MAX_CONNECTIONS_PROPERTY + ".n1", "2"),
                Database.of("n1")).getDatabase("n1").getDataSource().unwrap(DataSource.class);

        try (Connection c = pool.getConnection()) {
            assertNotNull(c);
        }

        runtime.shutdown();
        assertThrows(SQLException.class, pool::getConnection);
    }

    @Test
    public void dataSourceFromBuilder_NotClosedOnShutdown() throws Exception {

        // the caller created the pool, so it is the caller's to close
        try (ManagedPoolingDataSource pool = (ManagedPoolingDataSource) CayenneDataSource.of(PROPS_URL)
                .driverClass(PROPS_DRIVER)
                .userName("sa")
                .password("")
                .pool(1, 2)
                .build()) {

            runtime(Database.of("n1").dataSource(pool)).shutdown();

            try (Connection c = pool.getConnection()) {
                assertNotNull(c);
            }
        }
    }

    @Test
    public void dataSourceFromProperties_LegacyRuntimeNameSuffixIgnored() throws Exception {

        // the "<runtime name>.<node name>" keys used before 6.0 are not supported, so the shared ones are used instead
        Database database = runtime(b -> CoreModule.extend(b)
                        .setProperty(RuntimeProperties.JDBC_URL_PROPERTY, SHARED_PROPS_URL)
                        .setProperty(RuntimeProperties.JDBC_URL_PROPERTY + ".channel.n1", PROPS_URL)
                        .setProperty(RuntimeProperties.JDBC_DRIVER_PROPERTY, PROPS_DRIVER)
                        .setProperty(RuntimeProperties.JDBC_USERNAME_PROPERTY, "sa")
                        .setProperty(RuntimeProperties.JDBC_PASSWORD_PROPERTY, ""),
                Database.of("n1")).getDatabase("n1");

        try (Connection c = database.getDataSource().getConnection()) {
            assertEquals(SHARED_PROPS_URL, c.getMetaData().getURL());
        }
    }

    @Test
    public void dataSourceFromProperties_NameSpecificWins() throws Exception {

        // database properties are keyed by the database name, falling back to the unsuffixed shared ones
        CayenneRuntime runtime = runtime(b -> CoreModule.extend(b)
                        .setProperty(RuntimeProperties.JDBC_URL_PROPERTY, SHARED_PROPS_URL)
                        .setProperty(RuntimeProperties.JDBC_URL_PROPERTY + ".n1", PROPS_URL)
                        .setProperty(RuntimeProperties.JDBC_DRIVER_PROPERTY, PROPS_DRIVER)
                        .setProperty(RuntimeProperties.JDBC_USERNAME_PROPERTY, "sa")
                        .setProperty(RuntimeProperties.JDBC_PASSWORD_PROPERTY, ""),
                Database.of("n1"),
                Database.of("n2"));

        try (Connection c = runtime.getDatabase("n1").getDataSource().getConnection()) {
            assertEquals(PROPS_URL, c.getMetaData().getURL());
        }

        // a database with no properties of its own falls back to the shared URL
        try (Connection c = runtime.getDatabase("n2").getDataSource().getConnection()) {
            assertEquals(SHARED_PROPS_URL, c.getMetaData().getURL());
        }
    }

    @Test
    public void dialectFromBuilder() {
        Database database = runtime(Database.of("n1")
                .dataSource(CayenneTestsEnv.COMMON_SCHEMA.dataSource())
                .dialect(Dialects.GENERIC)).getDatabase("n1");

        assertEquals(GenericDatabase.class, database.getClass());
    }

    @Test
    public void unknownDialectFailsOnBuild() {
        Database.Builder database = Database.of("n1")
                .dataSource(new TestDataSource())
                .dialect("no_such_dialect");

        assertThrows(CayenneRuntimeException.class, () -> runtime(database));
    }

    @Test
    public void detectedWhenNoDialectInBuilder() {
        CayenneRuntime runtime = runtime(Database.of("n1")
                .dataSource(CayenneTestsEnv.COMMON_SCHEMA.dataSource()));

        assertSame(runtime.getDefaultDatabase().getClass(), runtime.getDatabase("n1").getClass(),
                "Must detect the test DB");
    }

    @Test
    public void detectionIsLazy() throws SQLException {
        TestDataSource brokenDataSource = new TestDataSource().failGetConnection(new SQLException("DB is down"));

        // the stack must start when the DB is not available...
        CayenneRuntime runtime = runtime(Database.of("n1").dataSource(brokenDataSource));
        assertEquals(0, brokenDataSource.getConnectionRequests());

        // ... and fail only when the Database is actually needed
        assertThrows(CayenneRuntimeException.class, () -> runtime.getDatabase("n1"));
        assertEquals(1, brokenDataSource.getConnectionRequests());
    }

    @Test
    public void schemaUpdateStrategyFromBuilder() throws SQLException {

        // a dedicated empty DB, to see the strategy creating the schema in it
        DataSource dataSource = CayenneDataSource.of(SCHEMA_URL).driverClass(PROPS_DRIVER).userName("sa").build();
        Database.Builder database = Database.of("n1")
                .dataSource(dataSource)
                .createSchemaIfNeeded();
        CayenneRuntime runtime = runtimeWithTestmap(database);

        // the schema of the linked maps is created when the Database is created, not when the runtime is
        assertFalse(tableExists(dataSource, "ARTIST"));
        runtime.getDatabase("n1");
        assertTrue(tableExists(dataSource, "ARTIST"));
    }

    @Test
    public void defaultSchemaUpdateStrategy() throws SQLException {

        DataSource dataSource = CayenneDataSource.of(NO_SCHEMA_URL).driverClass(PROPS_DRIVER).userName("sa").build();
        runtimeWithTestmap(Database.of("n1").dataSource(dataSource)).getDatabase("n1");

        // no strategy in the builder means skipping the schema update
        assertFalse(tableExists(dataSource, "ARTIST"));
    }

    @Test
    public void pkGeneratorFromBuilder() {
        PkGenerator generator = new JdbcPkGenerator();
        Database database = runtime(Database.of("n1")
                .dataSource(CayenneTestsEnv.COMMON_SCHEMA.dataSource())
                .pkGenerator(generator)).getDatabase("n1");

        // the custom generator is used in place of the default one of the Database
        assertSame(generator, database.getPkGenerator());
    }

    private static boolean tableExists(DataSource dataSource, String table) throws SQLException {
        try (Connection c = dataSource.getConnection()) {
            try (ResultSet rs = c.getMetaData().getTables(null, null, table, null)) {
                return rs.next();
            }
        }
    }
}
