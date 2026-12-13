/*****************************************************************
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 * <p/>
 * https://www.apache.org/licenses/LICENSE-2.0
 * <p/>
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 ****************************************************************/
package org.apache.cayenne.db;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.unit.DelegatingDatabase;
import org.apache.cayenne.unit.db.TestDatabase;
import org.apache.cayenne.unit.jdbc.TestConnection;
import org.apache.cayenne.unit.jdbc.TestDataSource;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DatabaseFactoryTest {

    @Test
    public void checkRegistered() {
        DatabaseFactory registry = new DatabaseFactory(
                Map.of("b", new Detector("b", "B"), "a", new Detector("a", "A")),
                Map.of("c", new Detector("c", "C"), "a", new Detector("a", "A")));

        registry.checkRegistered("a");
        registry.checkRegistered("c");

        // the error lists the built-in and the user dialects, sorted
        CayenneRuntimeException e = assertThrows(CayenneRuntimeException.class, () -> registry.checkRegistered("x"));
        assertTrue(e.getMessage().contains("Registered dialects: [a, b, c]"), e.getMessage());
    }

    @Test
    public void createAdapter_Explicit() {
        DatabaseFactory registry = new DatabaseFactory(
                Map.of("a", new Detector("a", "A"), "b", new Detector("b", "B")),
                Map.of());

        // an explicit dialect is created even for a database its detector doesn't support
        assertEquals("a", registry.database("a", null, dataSource("B"), null).getDialect());
    }

    @Test
    public void createAdapter_Explicit_UserDetectorReplacesBuiltIn() {
        Detector builtIn = new Detector("a", "A");
        Detector user = new Detector("a", "A");
        DatabaseFactory registry = new DatabaseFactory(Map.of("a", builtIn), Map.of("a", user));

        assertTrue(user.created(registry.database("a", null, dataSource("A"), null)));
    }

    @Test
    public void createAdapter_Explicit_Unknown() {
        DatabaseFactory registry = new DatabaseFactory(Map.of("a", new Detector("a", "A")), Map.of());
        assertThrows(CayenneRuntimeException.class, () -> registry.database("b", null, dataSource("A"), null));
    }

    @Test
    public void createAdapter_Explicit_DialectMismatch() {
        DatabaseFactory registry = new DatabaseFactory(Map.of("a", new Detector("b", "A")), Map.of());
        assertThrows(CayenneRuntimeException.class, () -> registry.database("a", null, dataSource("A"), null));
    }

    @Test
    public void createAdapter_Detected() {
        DatabaseFactory registry = new DatabaseFactory(
                Map.of("a", new Detector("a", "A"), "b", new Detector("b", "B"), Dialects.GENERIC, new Fallback()),
                Map.of());

        assertEquals("b", registry.database(null, null, dataSource("B"), null).getDialect());
        assertEquals(Dialects.GENERIC,
                registry.database(null, null, dataSource("X"), null).getDialect());
    }

    @Test
    public void createAdapter_Detected_UserDetectorsFirst() {
        Detector builtIn = new Detector("a", "A");
        Detector user = new Detector("u", "A");
        DatabaseFactory registry = new DatabaseFactory(
                Map.of("a", builtIn, Dialects.GENERIC, new Fallback()),
                Map.of("u", user));

        assertTrue(user.created(registry.database(null, null, dataSource("A"), null)));
    }

    @Test
    public void createAdapter_Detected_ReplacedBuiltInSkipped() {
        Detector builtIn = new Detector("a", "A");
        Detector user = new Detector("a", "Z");
        DatabaseFactory registry = new DatabaseFactory(
                Map.of("a", builtIn, Dialects.GENERIC, new Fallback()),
                Map.of("a", user));

        // the database the built-in detector would support goes to the fallback, as the user detector replaced it
        assertEquals(Dialects.GENERIC,
                registry.database(null, null, dataSource("A"), null).getDialect());
    }

    @Test
    public void createAdapter_Detected_NoFallback() {
        DatabaseFactory registry = new DatabaseFactory(Map.of("a", new Detector("a", "A")), Map.of());
        assertThrows(CayenneRuntimeException.class, () -> registry.database(null, null, dataSource("X"), null));
    }

    @Test
    public void createAdapter_Detected_MetadataError() {
        DatabaseDetector failing = new Detector("a", "A") {
            @Override
            public boolean supportsDatabase(DatabaseMetaData md) throws SQLException {
                throw new SQLException("bad metadata");
            }
        };

        DatabaseFactory registry = new DatabaseFactory(Map.of("a", failing), Map.of());
        assertThrows(CayenneRuntimeException.class, () -> registry.database(null, null, dataSource("A"), null));
    }

    private static DataSource dataSource(String productName) {
        TestDataSource dataSource = new TestDataSource();
        dataSource.setupConnection(new TestConnection().databaseProductName(productName));
        return dataSource;
    }

    private static Database databaseOfDialect(String dialect) {
        return new DelegatingDatabase(TestDatabase.genericDatabase()) {

            @Override
            public String getDialect() {
                return dialect;
            }
        };
    }

    // supports the databases with the given product name, creating Databases of the given dialect
    private static class Detector implements DatabaseDetector {

        private final String dialect;
        private final String productName;
        private final Set<Database> created = Collections.newSetFromMap(new IdentityHashMap<>());

        Detector(String dialect, String productName) {
            this.dialect = dialect;
            this.productName = productName;
        }

        @Override
        public boolean supportsDatabase(DatabaseMetaData md) throws SQLException {
            return productName.equals(md.getDatabaseProductName());
        }

        @Override
        public Database database(String name, DataSource dataSource, PkGenerator pk, DatabaseMetaData md) {
            Database database = databaseOfDialect(dialect);
            created.add(database);
            return database;
        }

        boolean created(Database database) {
            return created.contains(database);
        }
    }

    private static class Fallback implements DatabaseDetector {

        @Override
        public boolean supportsDatabase(DatabaseMetaData md) {
            return true;
        }

        @Override
        public Database database(String name, DataSource dataSource, PkGenerator pk, DatabaseMetaData md) {
            return databaseOfDialect(Dialects.GENERIC);
        }
    }
}
