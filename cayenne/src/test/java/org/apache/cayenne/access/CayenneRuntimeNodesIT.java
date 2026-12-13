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
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.event.EventManager;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.TestMappings;
import org.apache.cayenne.query.SQLQuery;
import org.apache.cayenne.query.resolved.ResolvedQueries;
import org.apache.cayenne.query.resolved.ResolvedSQL;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.apache.cayenne.unit.db.TestDatabase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class CayenneRuntimeNodesIT {

    @RegisterExtension
    final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT)
            .withExtraModules(b -> b.bind(DataRowStoreFactory.class).to(ShutdownTrackingRowStoreFactory.class));

    @Test
    public void lookupDatabase() {

        CayenneRuntime domain = env.runtime();

        // an unmapped DataMap falls back to the default database, so drop it to test the "no database" case below
        domain.setDefaultDatabaseName(null);

        Database n1 = TestDatabase.genericDatabase("n1");
        domain.addDatabase(n1, List.of("m1"));

        Database n2 = TestDatabase.genericDatabase("n2");
        domain.addDatabase(n2, List.of("m2"));

        assertSame(n1, domain.lookupDatabase("m1"));
        assertSame(n2, domain.lookupDatabase("m2"));

        assertThrows(CayenneRuntimeException.class, () -> domain.lookupDatabase("m3"));
    }

    @Test
    public void lookupDatabase_Default() {

        CayenneRuntime domain = env.runtime();

        Database n1 = TestDatabase.genericDatabase("n1");
        domain.addDatabase(n1, List.of("m1"));
        domain.setDefaultDatabaseName(n1.getName());

        Database n2 = TestDatabase.genericDatabase("n2");
        domain.addDatabase(n2, List.of("m2"));

        assertSame(n1, domain.lookupDatabase("m1"));
        assertSame(n2, domain.lookupDatabase("m2"));

        // must map to default
        assertSame(n1, domain.lookupDatabase("m3"));
    }

    @Test
    public void lookupDatabaseForQuery() {

        CayenneRuntime domain = env.runtime();
        domain.setDefaultDatabaseName(null);

        DataMap m1 = new DataMap("m1");
        DbEntity e1 = new DbEntity("E1");
        m1.addDbEntity(e1);
        Database n1 = TestDatabase.genericDatabase("n1");
        domain.addDatabase(n1, List.of("m1"));

        Database n2 = TestDatabase.genericDatabase("n2");
        domain.addDatabase(n2, List.of());

        // a query with a root is routed by its DataMap
        CompiledMapping mapping = TestMappings.compile(m1);
        assertSame(n1, domain.lookupDatabase(ResolvedQueries.select(null, mapping.schema().table("E1"))));

        // a rootless SQL statement by its database name, or else to the default database
        assertSame(n2, domain.lookupDatabase(SQLQuery.of("SELECT 1").database("n2").resolve(mapping)));
        assertThrows(CayenneRuntimeException.class,
                () -> domain.lookupDatabase(SQLQuery.of("SELECT 1").database("n3").resolve(mapping)));
        assertThrows(CayenneRuntimeException.class, () -> domain.lookupDatabase(ResolvedSQL.raw("SELECT 1")));

        domain.setDefaultDatabaseName(n1.getName());
        assertSame(n1, domain.lookupDatabase(ResolvedSQL.raw("SELECT 1")));
    }

    @Test
    public void nodes() throws Exception {
        CayenneRuntime domain = env.runtime();
        assertEquals(1, domain.getDatabaseNames().size());
        Database database = TestDatabase.genericDatabase("1");
        domain.addDatabase(database, List.of());
        assertEquals(2, domain.getDatabaseNames().size());
        database = TestDatabase.genericDatabase("2");
        domain.addDatabase(database, List.of());
        assertEquals(3, domain.getDatabaseNames().size());
    }

    @Test
    public void nodeMaps() {
        CayenneRuntime domain = env.runtime();
        domain.setDefaultDatabaseName(null);
        assertThrows(CayenneRuntimeException.class, () -> domain.lookupDatabase("map"));

        Database database = TestDatabase.genericDatabase("1");
        domain.addDatabase(database, List.of("map"));
        assertSame(database, domain.lookupDatabase("map"));
    }

    @Test
    public void addDatabase_Lazy() {
        CayenneRuntime domain = env.runtime();

        AtomicInteger calls = new AtomicInteger();
        Database database = TestDatabase.genericDatabase("lazy");
        domain.addDatabase("lazy", () -> {
            if (calls.incrementAndGet() == 1) {
                throw new CayenneRuntimeException("first call fails");
            }
            return database;
        }, List.of("lazy-map"));

        // listing the Databases doesn't create them
        assertTrue(domain.getDatabaseNames().contains("lazy"));
        assertEquals(0, calls.get());

        // a failure is not remembered, the next access retries
        assertThrows(CayenneRuntimeException.class, () -> domain.getDatabase("lazy"));
        assertSame(database, domain.getDatabase("lazy"));
        assertSame(database, domain.lookupDatabase("lazy-map"));
        assertEquals(2, calls.get());
    }

    @Test
    public void addDatabase_NameMismatch() {
        CayenneRuntime domain = env.runtime();
        domain.addDatabase("a", () -> TestDatabase.genericDatabase("b"), List.of());
        assertThrows(CayenneRuntimeException.class, () -> domain.getDatabase("a"));
    }

    @Test
    public void removeDatabase_Default() {
        CayenneRuntime domain = env.runtime();
        String name = domain.getDefaultDatabaseName();
        assertNotNull(name);

        domain.removeDatabase(name);
        assertNull(domain.getDefaultDatabaseName());
        assertNull(domain.getDatabase(name));
    }

    @Test
    public void setDefaultDatabaseName_Unknown() {
        CayenneRuntime domain = env.runtime();
        assertThrows(IllegalArgumentException.class, () -> domain.setDefaultDatabaseName("nosuchdb"));
    }

    @Test
    public void recompile() {
        CayenneRuntime domain = env.runtime();
        CompiledMapping mapping = domain.getMapping();
        assertNotNull(mapping);
        assertNull(mapping.entity("TestEntity"));

        DataMap map = new DataMap("map");
        ObjEntity entity = new ObjEntity("TestEntity");
        map.addObjEntity(entity);

        domain.recompile(List.of(map));

        // the mapping is immutable, so the domain replaces it with a recompiled one
        assertNotSame(mapping, domain.getMapping());
        assertNotNull(domain.getMapping().entity("TestEntity"));
        assertEquals("TestEntity", domain.getMapping().entity("TestEntity").name());
    }

    @Test
    public void recompileUnroutesMissingMaps() {
        CayenneRuntime domain = env.runtime();
        domain.setDefaultDatabaseName(null);

        Database database = TestDatabase.genericDatabase("n1");
        domain.addDatabase(database, List.of("kept", "dropped"));
        assertSame(database, domain.lookupDatabase("dropped"));

        domain.recompile(List.of(new DataMap("kept")));
        assertSame(database, domain.lookupDatabase("kept"));
        assertThrows(CayenneRuntimeException.class, () -> domain.lookupDatabase("dropped"));
    }

    @Test
    public void shutdownCache() {
        CayenneRuntime domain = env.runtime();

        ShutdownTrackingRowStore cache = (ShutdownTrackingRowStore) domain.getSharedSnapshotCache();
        assertFalse(cache.shutdown);

        domain.shutdown();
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
