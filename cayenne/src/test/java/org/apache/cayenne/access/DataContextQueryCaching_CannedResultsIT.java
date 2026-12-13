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
import org.apache.cayenne.CoreModule;
import org.apache.cayenne.DataRow;
import org.apache.cayenne.DataRowLayout;
import org.apache.cayenne.Persistent;
import org.apache.cayenne.SelectResult;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.DatabaseFactory;
import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.query.QueryCacheStrategy;
import org.apache.cayenne.query.resolved.ResolvedQuery;
import org.apache.cayenne.testdo.testmap.Artist;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.apache.cayenne.unit.DelegatingDatabase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The query caching tests that run on preset rows instead of the DB. The runtime has a Database of its own, created
 * by a factory that wraps it to return the canned results.
 */
public class DataContextQueryCaching_CannedResultsIT {

    private CayenneRuntime runtime;
    private DataContext context;
    private CannedResultsDatabase database;

    @BeforeEach
    public void startRuntime() {
        runtime = CayenneRuntime.of()
                .addProject(CayenneProjects.TESTMAP_PROJECT)
                .defaultDatabase(CayenneTestsEnv.COMMON_SCHEMA.dataSource())
                .addModule(b -> b.bind(DatabaseFactories.class).to(CannedResultsDatabaseFactories.class))
                .build();
        context = (DataContext) runtime.newContext();
        database = (CannedResultsDatabase) runtime.getDefaultDatabase();
    }

    @AfterEach
    public void stopRuntime() {
        runtime.shutdown();
    }

    @Test
    public void localCacheDataRowsRefresh() throws Exception {
        ObjectSelect<DataRow> select = ObjectSelect.of(Artist.class).fetchDataRows().localCache();

        // first run, no cache yet
        List<?> rows1 = mockupDataRows(2);
        database.respondWith(rows1);
        List<?> resultRows = context.select(select);
        assertEquals(1, database.getRunCount());
        assertEquals(rows1, resultRows);

        ResolvedQuery resolved = select.resolve(context.getMapping());
        assertNull(context.getChannel().getRuntime().getQueryCache()
                .get(cacheKey(resolved), resolved.cacheGroup()));

        assertEquals(rows1, context.getQueryCache().get(cacheKey(resolved), resolved.cacheGroup()));

        // second run, must refresh the cache
        List<?> rows2 = mockupDataRows(4);
        database.respondWith(rows2);
        select.cacheStrategy(QueryCacheStrategy.LOCAL_CACHE_REFRESH);
        List<?> freshResultRows = context.select(select);
        assertEquals(1, database.getRunCount());
        assertEquals(rows2, freshResultRows);
        assertNull(context.getChannel().getRuntime().getQueryCache()
                .get(cacheKey(resolved), resolved.cacheGroup()));
        assertEquals(rows2, context.getQueryCache().get(cacheKey(resolved), resolved.cacheGroup()));
    }

    @Test
    public void sharedCacheDataRowsRefresh() throws Exception {
        ObjectSelect<DataRow> select = ObjectSelect.of(Artist.class).fetchDataRows().sharedCache();

        // first run, no cache yet
        List<?> rows1 = mockupDataRows(2);
        database.respondWith(rows1);
        List<?> resultRows = context.select(select);
        assertEquals(1, database.getRunCount());
        assertEquals(rows1, resultRows);

        ResolvedQuery resolved = select.resolve(context.getMapping());

        assertEquals(rows1, context.getChannel().getRuntime().getQueryCache()
                .get(cacheKey(resolved), resolved.cacheGroup()));

        assertNull(context.getQueryCache().get(cacheKey(resolved), resolved.cacheGroup()));

        // second run, must refresh the cache
        List<?> rows2 = mockupDataRows(5);
        database.respondWith(rows2);
        select.cacheStrategy(QueryCacheStrategy.SHARED_CACHE_REFRESH);
        List<?> freshResultRows = context.select(select);
        assertEquals(1, database.getRunCount());
        assertEquals(rows2, freshResultRows);
        assertEquals(rows2, context.getChannel().getRuntime().getQueryCache()
                .get(cacheKey(resolved), resolved.cacheGroup()));
        assertNull(context.getQueryCache().get(cacheKey(resolved), resolved.cacheGroup()));
    }

    @Test
    public void localCachePersistentObjectsRefresh() throws Exception {
        ObjectSelect<Artist> select = ObjectSelect.of(Artist.class).localCache();

        // first run, no cache yet
        List<?> rows1 = mockupDataRows(2);
        database.respondWith(rows1);
        List<?> resultRows = context.select(select);
        assertEquals(1, database.getRunCount());
        assertEquals(2, resultRows.size());
        assertTrue(resultRows.get(0) instanceof Persistent);
        ResolvedQuery resolved = select.resolve(context.getMapping());
        assertNull(context.getChannel().getRuntime().getQueryCache()
                .get(cacheKey(resolved), resolved.cacheGroup()));

        assertEquals(resultRows, context.getQueryCache().get(cacheKey(resolved), resolved.cacheGroup()));

        // second run, must refresh the cache
        List<?> rows2 = mockupDataRows(4);
        database.respondWith(rows2);
        select.cacheStrategy(QueryCacheStrategy.LOCAL_CACHE_REFRESH);
        List<?> freshResultRows = context.select(select);

        assertEquals(1, database.getRunCount());
        assertEquals(4, freshResultRows.size());
        assertTrue(resultRows.get(0) instanceof Persistent);
        assertNull(context.getChannel().getRuntime().getQueryCache()
                .get(cacheKey(resolved), resolved.cacheGroup()));
        assertEquals(freshResultRows, context.getQueryCache().get(cacheKey(resolved), resolved.cacheGroup()));
    }

    private List<?> mockupDataRows(int len) {
        List<Object> rows = new ArrayList<>(len);

        for (int i = 0; i < len; i++) {
            DataRow a = DataRow.of("Artist", DataRowLayout.of("ARTIST_ID", "ARTIST_NAME"),
                    new Object[]{i + 1, "A-" + (i + 1)}, SnapshotVersion.next());
            rows.add(a);
        }

        return rows;
    }

    private String cacheKey(ResolvedQuery resolved) {
        return resolved.cacheKey(runtime.getInjector().getInstance(ValueObjectTypeRegistry.class));
    }

    public static class CannedResultsDatabaseFactories extends DatabaseFactories {

        public CannedResultsDatabaseFactories(
                @Inject(CoreModule.BUILT_IN_DATABASE_FACTORIES_MAP) Map<String, DatabaseFactory> builtInFactories,
                @Inject(CoreModule.DATABASE_FACTORIES_MAP) Map<String, DatabaseFactory> userFactories) {
            super(builtInFactories, userFactories);
        }

        @Override
        public Database database(String dialect, String name, DataSource dataSource, PkGenerator pkGenerator) {
            return new CannedResultsDatabase(super.database(dialect, name, dataSource, pkGenerator));
        }
    }

    /**
     * A Database returning the preset rows for every statement instead of running it.
     */
    private static class CannedResultsDatabase extends DelegatingDatabase {

        private List<?> rows;
        private int runCount;

        private CannedResultsDatabase(Database delegate) {
            super(delegate);
        }

        // sets the rows to return, and resets the statement count
        void respondWith(List<?> rows) {
            this.rows = rows;
            this.runCount = 0;
        }

        int getRunCount() {
            return runCount;
        }

        @Override
        public void execute(List<StatementContext> contexts) {
            runCount += contexts.size();
            for (StatementContext context : contexts) {
                context.addResult(new SelectResult<>(rows));
            }
        }
    }
}
