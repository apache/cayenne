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

import org.apache.cayenne.project.DatabaseDescriptor;
import org.apache.cayenne.datasource.CayenneDataSource;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.testdo.testmap.Artist;
import org.apache.cayenne.db.Dialects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.List;
import java.util.Set;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks that Cayenne stack startup is lazy in regard to the DB access: the runtime must start even if the DB is down,
 * and only fail when the first query is run.
 */
public class CayenneRuntimeLazyStartupTest {

    private CayenneRuntime runtime;

    @AfterEach
    public void stopRuntime() {
        if (runtime != null) {
            runtime.shutdown();
        }
    }

    @Test
    public void startup_NoDataSourceAccess() {

        DownDataSource dataSource = new DownDataSource();
        runtime = CayenneRuntime.of().addProject("cayenne-testmap.xml").defaultDatabase(dataSource).build();

        assertEquals(Set.of("cayenne-0"), runtime.getDatabaseNames());
        assertEquals("cayenne-0", runtime.getDefaultDatabaseName());
        assertNotNull(runtime.getMapping().entity(Artist.class));
        assertNotNull(runtime.getMapping().entity("Artist"));

        dataSource.assertNotAccessed();

        // the Database is detected on first access, and that is the first time the DataSource is touched
        assertThrows(CayenneRuntimeException.class, () -> runtime.getDatabase("cayenne-0"));
        assertFalse(dataSource.accessStacks.isEmpty());
    }

    @Test
    public void startup_SchemaUpdateStrategy_NoDataSourceAccess() {

        DownDataSource dataSource = new DownDataSource();
        DatabaseDescriptor node = DatabaseDescriptor.of("n1").dataSource(dataSource).createSchemaIfNeeded().build();
        runtime = CayenneRuntime.of().addProject("cayenne-testmap.xml").defaultDatabase(node).build();

        runtime.newContext();
        dataSource.assertNotAccessed();

        ObjectContext context = runtime.newContext();
        assertThrows(CayenneRuntimeException.class, () -> ObjectSelect.of(Artist.class).select(context));
        assertFalse(dataSource.accessStacks.isEmpty());
    }

    @Test
    public void startup_ExplicitDialect_NoDataSourceAccess() {

        DownDataSource dataSource = new DownDataSource();
        DatabaseDescriptor node = DatabaseDescriptor.of("n1").dataSource(dataSource).dialect(Dialects.H2).build();
        runtime = CayenneRuntime.of().addProject("cayenne-testmap.xml").defaultDatabase(node).build();
        runtime.newContext();

        dataSource.assertNotAccessed();
    }

    @Test
    public void startup_UnknownDialect() {
        DatabaseDescriptor node = DatabaseDescriptor.of("n1")
                .dataSource(new DownDataSource())
                .dialect("nosuchdb")
                .build();
        assertThrows(CayenneRuntimeException.class,
                () -> CayenneRuntime.of().addProject("cayenne-testmap.xml").defaultDatabase(node).build());
    }

    @Test
    public void startup_CayennePool() throws SQLException {

        DownDriver driver = new DownDriver();
        List<Throwable> accessStacks = driver.accessStacks;

        // the pool itself is not lazy - it tries to open "min" connections when created, but it ignores the failures
        DataSource dataSource = CayenneDataSource.of("jdbc:down:db").driver(driver).pool(1, 2).build();
        assertEquals(1, accessStacks.size());

        // ... and the rest of the stack must not go to the pool on startup
        runtime = CayenneRuntime.of().addProject("cayenne-testmap.xml").defaultDatabase(dataSource).build();
        ObjectContext context = runtime.newContext();

        assertEquals(1, accessStacks.size(), () -> "Unexpected Driver access:\n" + accessStacks.stream()
                .skip(1)
                .map(DownDataSource::stackToString)
                .collect(Collectors.joining("\n")));

        assertThrows(CayenneRuntimeException.class, () -> ObjectSelect.of(Artist.class).select(context));
        assertTrue(accessStacks.size() > 1);
    }

    @Test
    public void startup_CayennePool_ZeroMinConnections_NoDriverAccess() throws SQLException {

        DownDriver driver = new DownDriver();
        DataSource dataSource = CayenneDataSource.of("jdbc:down:db").driver(driver).pool(0, 2).build();

        runtime = CayenneRuntime.of().addProject("cayenne-testmap.xml").defaultDatabase(dataSource).build();
        runtime.newContext();

        assertTrue(driver.accessStacks.isEmpty());
    }

    @Test
    public void context_NoDataSourceAccess() {

        DownDataSource dataSource = new DownDataSource();
        runtime = CayenneRuntime.of().addProject("cayenne-testmap.xml").defaultDatabase(dataSource).build();

        ObjectContext context = runtime.newContext();
        Artist artist = context.newObject(Artist.class);
        artist.setArtistName("a1");
        context.rollbackChanges();

        ObjectSelect.of(Artist.class).where(Artist.ARTIST_NAME.eq("a1")).orderBy(Artist.ARTIST_NAME.asc());

        dataSource.assertNotAccessed();
    }

    @Test
    public void firstQuery_Throws() {

        DownDataSource dataSource = new DownDataSource();
        runtime = CayenneRuntime.of().addProject("cayenne-testmap.xml").defaultDatabase(dataSource).build();

        ObjectContext context = runtime.newContext();
        dataSource.assertNotAccessed();

        assertThrows(CayenneRuntimeException.class, () -> ObjectSelect.of(Artist.class).select(context));
        assertFalse(dataSource.accessStacks.isEmpty());
    }

    @Test
    public void firstCommit_Throws() {

        DownDataSource dataSource = new DownDataSource();
        runtime = CayenneRuntime.of().addProject("cayenne-testmap.xml").defaultDatabase(dataSource).build();

        ObjectContext context = runtime.newContext();
        context.newObject(Artist.class).setArtistName("a1");
        dataSource.assertNotAccessed();

        assertThrows(CayenneRuntimeException.class, context::commitChanges);
        assertFalse(dataSource.accessStacks.isEmpty());
    }

    @Test
    public void repeatedQuery_RetriesDataSource() {

        DownDataSource dataSource = new DownDataSource();
        runtime = CayenneRuntime.of().addProject("cayenne-testmap.xml").defaultDatabase(dataSource).build();

        ObjectContext context = runtime.newContext();
        assertThrows(CayenneRuntimeException.class, () -> ObjectSelect.of(Artist.class).select(context));

        // a failure must not leave the stack in a permanently broken state... The second attempt should hit the
        // DataSource again instead of rethrowing some cached startup error
        int accessCount = dataSource.accessStacks.size();
        assertThrows(CayenneRuntimeException.class, () -> ObjectSelect.of(Artist.class).select(context));
        assertTrue(dataSource.accessStacks.size() > accessCount);
    }

    static class DownDataSource implements DataSource {

        final List<Throwable> accessStacks = new CopyOnWriteArrayList<>();

        void assertNotAccessed() {
            assertTrue(accessStacks.isEmpty(), () -> "Unexpected DataSource access:\n" + accessStacks.stream()
                    .map(DownDataSource::stackToString)
                    .collect(Collectors.joining("\n")));
        }

        static String stackToString(Throwable th) {
            StringWriter out = new StringWriter();
            th.printStackTrace(new PrintWriter(out));
            return out.toString();
        }

        @Override
        public Connection getConnection() throws SQLException {
            accessStacks.add(new Throwable("DataSource accessed"));
            throw new SQLException("DB is down");
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            return getConnection();
        }

        @Override
        public PrintWriter getLogWriter() {
            return null;
        }

        @Override
        public void setLogWriter(PrintWriter out) {
        }

        @Override
        public void setLoginTimeout(int seconds) {
        }

        @Override
        public int getLoginTimeout() {
            return 0;
        }

        @Override
        public Logger getParentLogger() throws SQLFeatureNotSupportedException {
            throw new SQLFeatureNotSupportedException();
        }

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            throw new SQLException("Not a wrapper");
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return false;
        }
    }

    /**
     * A driver of a DB that is down, that records the stack of each attempt to connect.
     */
    static class DownDriver implements Driver {

        final List<Throwable> accessStacks = new CopyOnWriteArrayList<>();

        @Override
        public Connection connect(String url, Properties info) throws SQLException {
            accessStacks.add(new Throwable("Driver accessed"));
            throw new SQLException("DB is down");
        }

        @Override
        public boolean acceptsURL(String url) {
            return true;
        }

        @Override
        public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
            return new DriverPropertyInfo[0];
        }

        @Override
        public int getMajorVersion() {
            return 1;
        }

        @Override
        public int getMinorVersion() {
            return 0;
        }

        @Override
        public boolean jdbcCompliant() {
            return false;
        }

        @Override
        public Logger getParentLogger() throws SQLFeatureNotSupportedException {
            throw new SQLFeatureNotSupportedException();
        }
    }
}
