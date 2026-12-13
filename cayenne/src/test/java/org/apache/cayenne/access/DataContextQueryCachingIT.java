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
import org.apache.cayenne.DataRow;
import org.apache.cayenne.DataRowLayout;
import org.apache.cayenne.Persistent;
import org.apache.cayenne.SelectResult;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.query.QueryCacheStrategy;
import org.apache.cayenne.query.resolved.ResolvedQuery;
import org.apache.cayenne.test.jdbc.TableHelper;
import org.apache.cayenne.testdo.testmap.Artist;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.apache.cayenne.unit.DelegatingDatabase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class DataContextQueryCachingIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT);

    protected TableHelper tArtist;
    protected TableHelper tPainting;

    protected DataContext context;
    protected CayenneRuntime domain;

    @BeforeEach
    public void setUp() throws Exception {
        context = env.context();
        tArtist = env.table("ARTIST", "ARTIST_ID", "ARTIST_NAME");

        tPainting = env.table("PAINTING", "PAINTING_ID",
                "PAINTING_TITLE",
                "ARTIST_ID",
                "ESTIMATED_PRICE");

        domain = context.getChannel().getRuntime();
    }

    protected void createInsertDataSet() throws Exception {
        tArtist.insert(33001, "aaa");
        tPainting.insert(33001, "P", 33001, 4000);
    }

    protected void createUpdateDataSet1() throws Exception {
        tArtist.update().set("ARTIST_NAME", "bbb").where("ARTIST_ID", 33001).execute();
    }

    protected void createUpdateDataSet2() throws Exception {
        tArtist.update().set("ARTIST_NAME", "ccc").where("ARTIST_ID", 33001).execute();
    }

    /**
     * The tests that run on preset rows instead of the DB.
     */
    @Nested
    public class CannedResults {

        private CannedResultsDatabase database;

        @BeforeEach
        public void installDatabase() {
            database = CannedResultsDatabase.install(domain);
        }

        @AfterEach
        public void uninstallDatabase() {
            database.uninstall();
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

        /**
         * Replaces the default Database of the runtime, returning the preset rows for every statement instead of
         * running it.
         */
        private static class CannedResultsDatabase extends DelegatingDatabase {

            private final CayenneRuntime runtime;
            private final List<String> dataMaps;
            private List<?> rows;
            private int runCount;

            private CannedResultsDatabase(CayenneRuntime runtime, Database delegate, List<String> dataMaps) {
                super(delegate);
                this.runtime = runtime;
                this.dataMaps = dataMaps;
            }

            static CannedResultsDatabase install(CayenneRuntime runtime) {
                Database database = runtime.getDefaultDatabase();
                List<String> dataMaps = runtime.getMapping().schema().maps().stream()
                        .map(CompiledDataMap::name)
                        .filter(m -> runtime.lookupDatabase(m) == database)
                        .toList();

                CannedResultsDatabase canned = new CannedResultsDatabase(runtime, database, dataMaps);
                runtime.removeDatabase(database.getName());
                runtime.addDatabase(canned, dataMaps);
                runtime.setDefaultDatabaseName(canned.getName());
                return canned;
            }

            void uninstall() {
                runtime.removeDatabase(getName());
                runtime.addDatabase(delegate, dataMaps);
                runtime.setDefaultDatabaseName(delegate.getName());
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

    @Test
    public void localCacheRefreshObjectsRefresh() throws Exception {
        createInsertDataSet();

        ObjectSelect<Artist> query = ObjectSelect.of(Artist.class)
                .cacheStrategy(QueryCacheStrategy.LOCAL_CACHE_REFRESH);

        // no cache yet...

        List<Artist> objects1 = query.select(context);
        assertEquals(1, objects1.size());
        Artist a1 = objects1.get(0);
        assertEquals("aaa", a1.getArtistName());

        // cache, but force refresh

        createUpdateDataSet1();

        List<?> objects2 = query.select(context);
        assertEquals(1, objects2.size());
        Artist a2 = (Artist) objects2.get(0);
        assertSame(a1, a2);
        assertEquals("bbb", a2.getArtistName());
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

    private static String cacheKey(ResolvedQuery resolved) {
        return resolved.cacheKey(env.valueObjectTypes());
    }
}
