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

package org.apache.cayenne.access;

import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.CayenneRuntime.DatabaseHolder;
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.event.EventManager;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.TestMappings;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.query.SQLQuery;
import org.apache.cayenne.query.resolved.ResolvedQueries;
import org.apache.cayenne.query.resolved.ResolvedSQL;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.apache.cayenne.unit.db.TestDatabase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

public class CayenneRuntimeDatabasesIT {

    @RegisterExtension
    final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT)
            .withExtraModules(b -> b.bind(DataRowStoreFactory.class).to(ShutdownTrackingRowStoreFactory.class));

    // a runtime with the given Databases, sharing the services and the mapping of the test runtime
    private CayenneRuntime runtime(
            Map<String, Supplier<Database>> databases,
            Map<String, String> databaseNamesByDataMapName,
            String defaultDatabaseName) {

        Injector injector = env.runtime().getInjector();
        return new CayenneRuntime(
                injector,
                env.mapping(),
                databases.entrySet().stream().map(e -> new DatabaseHolder(e.getKey(), e.getValue(), () -> {})).toList(),
                databaseNamesByDataMapName,
                defaultDatabaseName,
                null,
                injector.getInstance(ObjectContextFactoryFactory.class).create(new Project(), null)) {
        };
    }

    @Test
    public void getDatabaseForDataMap() {
        Database n1 = TestDatabase.genericDatabase("n1");
        Database n2 = TestDatabase.genericDatabase("n2");
        CayenneRuntime runtime = runtime(
                Map.of("n1", () -> n1, "n2", () -> n2),
                Map.of("m1", "n1", "m2", "n2"),
                null);

        assertSame(n1, runtime.getDatabaseForDataMap("m1"));
        assertSame(n2, runtime.getDatabaseForDataMap("m2"));
        assertNull(runtime.getDatabaseForDataMap("m3"));
    }

    @Test
    public void getDatabaseForDataMap_Default() {
        Database n1 = TestDatabase.genericDatabase("n1");
        Database n2 = TestDatabase.genericDatabase("n2");
        CayenneRuntime runtime = runtime(
                Map.of("n1", () -> n1, "n2", () -> n2),
                Map.of("m1", "n1", "m2", "n2"),
                "n1");

        assertSame(n1, runtime.getDatabaseForDataMap("m1"));
        assertSame(n2, runtime.getDatabaseForDataMap("m2"));

        // must map to default
        assertSame(n1, runtime.getDatabaseForDataMap("m3"));
    }

    @Test
    public void databaseForQuery() {

        DataMap m1 = new DataMap("m1");
        DbEntity e1 = new DbEntity("E1");
        m1.addDbEntity(e1);
        CompiledMapping mapping = TestMappings.compile(m1);

        Database n1 = TestDatabase.genericDatabase("n1");
        Database n2 = TestDatabase.genericDatabase("n2");
        Map<String, Supplier<Database>> databases = Map.of("n1", () -> n1, "n2", () -> n2);
        CayenneRuntime runtime = runtime(databases, Map.of("m1", "n1"), null);

        // a query with a root is routed by its DataMap, failing if the map has no Database
        assertSame(n1, RuntimeQueryAction.database(
                runtime,
                ResolvedQueries.select(null, mapping.schema().table("E1"))));
        CayenneRuntime unrouted = runtime(databases, Map.of(), null);
        assertThrows(CayenneRuntimeException.class, () -> RuntimeQueryAction.database(
                unrouted,
                ResolvedQueries.select(null, mapping.schema().table("E1"))));

        // a rootless SQL statement by its database name, or else to the default database
        assertSame(n2, RuntimeQueryAction.database(
                runtime,
                SQLQuery.of("SELECT 1").database("n2").resolve(mapping)));
        assertThrows(CayenneRuntimeException.class, () -> RuntimeQueryAction.database(
                runtime,
                SQLQuery.of("SELECT 1").database("n3").resolve(mapping)));
        assertThrows(CayenneRuntimeException.class,
                () -> RuntimeQueryAction.database(runtime, ResolvedSQL.raw("SELECT 1")));

        CayenneRuntime runtimeWithDefault = runtime(databases, Map.of("m1", "n1"), "n1");
        assertSame(n1, RuntimeQueryAction.database(runtimeWithDefault, ResolvedSQL.raw("SELECT 1")));
    }

    @Test
    public void database_Lazy() {
        AtomicInteger calls = new AtomicInteger();
        Database database = TestDatabase.genericDatabase("lazy");
        CayenneRuntime runtime = runtime(Map.of("lazy", () -> {
            if (calls.incrementAndGet() == 1) {
                throw new CayenneRuntimeException("first call fails");
            }
            return database;
        }), Map.of("lazy-map", "lazy"), null);

        // listing the Databases doesn't create them
        assertEquals(Set.of("lazy"), runtime.getDatabaseNames());
        assertEquals(0, calls.get());

        // a failure is not remembered, the next access retries
        assertThrows(CayenneRuntimeException.class, () -> runtime.getDatabase("lazy"));
        assertSame(database, runtime.getDatabase("lazy"));
        assertSame(database, runtime.getDatabaseForDataMap("lazy-map"));
        assertEquals(2, calls.get());
    }

    @Test
    public void database_NameMismatch() {
        CayenneRuntime runtime = runtime(Map.of("a", () -> TestDatabase.genericDatabase("b")), Map.of(), null);
        assertThrows(CayenneRuntimeException.class, () -> runtime.getDatabase("a"));
    }

    @Test
    public void defaultDatabaseName_Unknown() {
        assertThrows(IllegalArgumentException.class, () -> runtime(Map.of(), Map.of(), "nosuchdb"));
    }

    @Test
    public void shutdownCache() {
        CayenneRuntime runtime = env.runtime();

        ShutdownTrackingRowStore cache = (ShutdownTrackingRowStore) env.context().getObjectStore().getDataRowCache();
        assertFalse(cache.shutdown);

        runtime.shutdown();
        assertTrue(cache.shutdown);
    }

    public static class ShutdownTrackingRowStoreFactory implements DataRowStoreFactory {

        private final EventManager eventManager;

        public ShutdownTrackingRowStoreFactory(@Inject EventManager eventManager) {
            this.eventManager = eventManager;
        }

        @Override
        public DataRowStore createDataRowStore() {
            return new ShutdownTrackingRowStore(eventManager);
        }
    }

    public static class ShutdownTrackingRowStore extends DataRowStore {

        boolean shutdown;

        public ShutdownTrackingRowStore(EventManager eventManager) {
            super(DefaultDataRowStoreFactory.SNAPSHOT_CACHE_SIZE_DEFAULT, eventManager);
        }

        @Override
        public void shutdown() {
            shutdown = true;
            super.shutdown();
        }
    }
}
