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
package org.apache.cayenne.dbsync.merge;

import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.TypesMapping;
import org.apache.cayenne.dbsync.DbSyncModule;
import org.apache.cayenne.dbsync.merge.context.MergerContext;
import org.apache.cayenne.dbsync.merge.factory.MergerTokenFactory;
import org.apache.cayenne.dbsync.merge.factory.MergerTokenFactoryProvider;
import org.apache.cayenne.dbsync.merge.token.MergerToken;
import org.apache.cayenne.dbsync.merge.token.db.AbstractToDbToken;
import org.apache.cayenne.dbsync.merge.token.db.SetColumnTypeToDb;
import org.apache.cayenne.dbsync.merge.token.db.SetGeneratedFlagToDb;
import org.apache.cayenne.dbsync.naming.DefaultObjectNameGenerator;
import org.apache.cayenne.dbsync.reverse.dbload.DbLoader;
import org.apache.cayenne.dbsync.reverse.dbload.DbLoaderConfiguration;
import org.apache.cayenne.dbsync.reverse.dbload.LoggingDbLoaderDelegate;
import org.apache.cayenne.dbsync.reverse.filters.FiltersConfig;
import org.apache.cayenne.dbsync.reverse.filters.PatternFilter;
import org.apache.cayenne.dbsync.reverse.filters.TableFilter;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbJoin;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.apache.cayenne.unit.db.TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class MergeCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(MergeCase.class);

    // disable auto-clean: we null out ARTGROUP.PARENT_GROUP_ID before cleanup
    // to avoid FK violations on databases with strict FK enforcement (e.g. Postgres)
    @RegisterExtension
    protected static final CayenneTestsEnv env = CayenneTestsEnv
            .forProject(CayenneProjects.TESTMAP_PROJECT)
            .withExtraModules(new DbSyncModule())
            .withoutAutoClean();

    protected Database database;
    protected DataMap map;
    private CayenneRuntime runtime;
    protected TestDatabase testDatabase;

    @BeforeEach
    public void setUp() throws Exception {
        // the merger factories are selected by the Database class, so the test runtime wrapper is unwrapped
        database = env.database();
        runtime = env.runtime();
        testDatabase = env.testDatabase();

        // break circular FK before DBCleaner.clean()
        env.table("ARTGROUP").update().set("PARENT_GROUP_ID", null, Types.INTEGER).execute();
        env.dbCleaner().clean();

        // this map can't be safely modified in this test, as it is reset by DI container on every test
        map = env.project().dataMap("testmap");

        filterDataMap();

        List<MergerToken> tokens = createMergeTokens();
        execute(tokens);

        assertTokensAndExecute(0, 0);
    }

    protected DataMapMerger.Builder merger() {
        return DataMapMerger.builder(mergerFactory());
    }

    protected List<MergerToken> createMergeTokens() {
        return createMergeTokens("ARTIST|GALLERY|PAINTING|NEW_TABLE2?");
    }

    protected List<MergerToken> createMergeTokens(String tableFilterInclude) {

        FiltersConfig filters = FiltersConfig.create(null, null,
                TableFilter.include(tableFilterInclude), PatternFilter.INCLUDE_NOTHING);

        DbLoaderConfiguration loaderConfiguration = new DbLoaderConfiguration();
        loaderConfiguration.setFiltersConfig(filters);

        DataMap dbImport;
        try (Connection conn = database.getDataSource().getConnection();) {
            dbImport = new DbLoader(database, conn,
                    loaderConfiguration,
                    new LoggingDbLoaderDelegate(LoggerFactory.getLogger(DbLoader.class)),
                    new DefaultObjectNameGenerator())
                    .load();

        } catch (SQLException e) {
            throw new CayenneRuntimeException("Can't doLoad dataMap from db.", e);
        }

        List<MergerToken> tokens = merger().filters(filters).build().createMergeTokens(map, dbImport);
        return filter(tokens);
    }

    private List<MergerToken> filter(List<MergerToken> tokens) {
        return filterEmptyTypeChange(filterEmpty(tokens));
    }

    /**
     * Filter out tokens for db attribute type change when types is same for specific DB
     */
    private List<MergerToken> filterEmptyTypeChange(List<MergerToken> tokens) {
        List<MergerToken> tokensOut = new ArrayList<>();
        for(MergerToken token : tokens) {
            if(!(token instanceof SetColumnTypeToDb)) {
                tokensOut.add(token);
                continue;
            }
            SetColumnTypeToDb setColumnToDb = (SetColumnTypeToDb)token;
            int toType = setColumnToDb.getColumnNew().getType();
            int fromType = setColumnToDb.getColumnOriginal().getType();
            // filter out conversions between date/time types
            if(testDatabase.onlyGenericDateType()) {
                if(isDateTimeType(toType) && isDateTimeType(fromType)){
                    continue;
                }
            }
            // filter out conversions between numeric types
            if(testDatabase.onlyGenericNumberType()) {
                if(TypesMapping.isNumeric(toType) && TypesMapping.isNumeric(fromType)) {
                    continue;
                }
            }
            tokensOut.add(token);
        }

        return tokensOut;
    }

    private static boolean isDateTimeType(int type) {
        return type == Types.DATE || type == Types.TIME || type == Types.TIMESTAMP;
    }

    private List<MergerToken> filterEmpty(List<MergerToken> tokens) {
        List<MergerToken> tokensOut = new ArrayList<>();
        for(MergerToken token : tokens) {
            if(!token.isEmpty() && !isUnsupportedGeneratedFlag(token)) {
                tokensOut.add(token);
            }
        }
        return tokensOut;
    }

    // a database without generated keys has no generated flag in the DB, so the flag of the model can't be synced
    private boolean isUnsupportedGeneratedFlag(MergerToken token) {
        return token instanceof SetGeneratedFlagToDb && !database.supportsGeneratedKeys();
    }

    private static final Set<Integer> BINARY_TYPES = Set.of(Types.BINARY, Types.VARBINARY, Types.LONGVARBINARY);

    // a table can't exist on a DB without binary PK support if its own PK is binary, or if one of its FKs references
    // a binary PK (the FK column has the PK type)
    private static boolean hasBinaryKey(DbEntity entity) {
        for (DbAttribute pk : entity.getPrimaryKeys()) {
            if (BINARY_TYPES.contains(pk.getType())) {
                return true;
            }
        }
        for (DbRelationship relationship : entity.getRelationships()) {
            if (!relationship.isForeignKey()) {
                continue;
            }
            for (DbJoin join : relationship.getJoins()) {
                DbAttribute target = join.getTarget();
                if (target != null && BINARY_TYPES.contains(target.getType())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Remote binary pk {@link DbEntity} for {@link Database} not supporting
     * that and so on.
     */
    private void filterDataMap() {
        // copied from AbstractAccessStack.dbEntitiesInInsertOrder
        boolean excludeBinPK = testDatabase.supportsBinaryPK();

        if (!excludeBinPK) {
            return;
        }

        List<DbEntity> entitiesToRemove = new ArrayList<DbEntity>();

        for (DbEntity ent : map.getDbEntities()) {
            if (hasBinaryKey(ent)) {
                entitiesToRemove.add(ent);
            }
        }

        for (DbEntity e : entitiesToRemove) {
            map.removeDbEntity(e.getName(), true);
        }
    }

    protected void execute(List<MergerToken> tokens) {
        MergerContext mergerContext = MergerContext.builder(map).database(database).build();
        for (MergerToken tok : tokens) {
            tok.execute(mergerContext);
        }
        // the "to model" tokens change the authored model, which the runtime sees on recompile
        env.recompile();
    }

    protected MergerContext execute(MergerToken token) throws Exception {
        MergerContext mergerContext = MergerContext.builder(map).database(database).build();
        token.execute(mergerContext);
        env.recompile();
        return mergerContext;
    }

    private void executeSql(String sql) throws Exception {

        try (Connection conn = CayenneTestsEnv.COMMON_SCHEMA.dataSource().getConnection();) {

            try (Statement st = conn.createStatement();) {
                st.execute(sql);
            }
        }
    }

    protected void assertTokens(List<MergerToken> tokens, int expectedToDb, int expectedToModel) {
        int actualToDb = 0;
        int actualToModel = 0;
        for (MergerToken token : tokens) {
            if (token.getDirection().isToDb()) {
                actualToDb++;
            } else if (token.getDirection().isToModel()) {
                actualToModel++;
            }
        }

        assertEquals(expectedToDb, actualToDb, "tokens to db");
        assertEquals(expectedToModel, actualToModel, "tokens to model");
    }

    protected void assertTokensAndExecute(int expectedToDb, int expectedToModel) {
        List<MergerToken> tokens = createMergeTokens();
        assertTokens(tokens, expectedToDb, expectedToModel);
        execute(tokens);
    }

    protected MergerTokenFactory mergerFactory() {
        return runtime.getInjector().getInstance(MergerTokenFactoryProvider.class).get(database);
    }

    protected void dropTableIfPresent(String tableName) throws Exception {

        // must have a dummy datamap for the dummy table for the downstream code
        // to work
        DataMap map = new DataMap("dummy");
        map.setQuotingSQLIdentifiers(map.isQuotingSQLIdentifiers());
        DbEntity entity = new DbEntity(tableName);
        map.addDbEntity(entity);

        AbstractToDbToken t = (AbstractToDbToken) mergerFactory().createDropTableToDb(entity);

        for (String sql : t.createSql(database)) {

            try {
                executeSql(sql);
            } catch (Exception e) {
                LOGGER.info("Exception dropping table {}, probably abscent..", tableName);
            }
        }
    }
}
