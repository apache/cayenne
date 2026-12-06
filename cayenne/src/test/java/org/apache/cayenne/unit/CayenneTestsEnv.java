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
package org.apache.cayenne.unit;

import java.util.Collection;
import org.apache.cayenne.RuntimeProperties;
import org.apache.cayenne.access.DataContext;
import org.apache.cayenne.access.DataDomain;
import org.apache.cayenne.access.DataNode;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.project.DataSourceDescriptor;
import org.apache.cayenne.query.resolved.ResolvedBatch;
import org.apache.cayenne.CoreModule;
import org.apache.cayenne.access.DataNodeFactory;
import org.apache.cayenne.datasource.CayenneDataSource;
import org.apache.cayenne.dba.DbAdapter;
import org.apache.cayenne.dba.QuotingStrategy;
import org.apache.cayenne.di.AdhocObjectFactory;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.test.jdbc.DbHelper;
import org.apache.cayenne.test.jdbc.TableHelper;
import org.apache.cayenne.unit.datasource.DataSourceConfigLoader;
import org.apache.cayenne.unit.dba.TestDbAdapter;
import org.apache.cayenne.unit.telemetry.TelemetricDataNodeFactory;
import org.apache.cayenne.unit.telemetry.TestTelemetry;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * JUnit 5 extension that wires a Cayenne test environment.
 */
public class CayenneTestsEnv implements BeforeEachCallback, AfterEachCallback {

    // shared stack parts... use these directly from the tests
    // TODO: we should support multiple physically-isolated schemas for cleaner tests
    public static final DbSchemaManager COMMON_SCHEMA;

    static {
        DataSourceDescriptor dsDescriptor = DataSourceConfigLoader.load();
        DataSource ds = CayenneDataSource
                .of(dsDescriptor.getDataSourceUrl())
                .driverClass(dsDescriptor.getJdbcDriver())
                .userName(dsDescriptor.getUserName())
                .password(dsDescriptor.getPassword())
                .pool(dsDescriptor.getMinConnections(), dsDescriptor.getMaxConnections())
                .build();

        COMMON_SCHEMA = new DbSchemaManager(dsDescriptor, ds, CayenneProjects.ALL_PROJECTS);
        COMMON_SCHEMA.rebuildSchema();
    }

    public static CayenneTestsEnv forProject(String project) {
        return forProjects(project);
    }

    public static CayenneTestsEnv forProjects(String... projects) {
        // Soft refs by default instead of weak — avoids GC-sensitive test flakiness.
        return new CayenneTestsEnv(projects, new Module[0], true, "soft");
    }

    private final String[] projects;
    private final Module[] extraModules;
    private final boolean autoClean;
    private final String retainStrategy;

    // created in beforeEach, discarded in afterEach
    private TestScope scope;

    private CayenneTestsEnv(String[] projects, Module[] extraModules, boolean autoClean, String retainStrategy) {
        this.projects = Objects.requireNonNull(projects);
        this.extraModules = extraModules;
        this.autoClean = autoClean;
        this.retainStrategy = retainStrategy;
    }
    
    public CayenneTestsEnv withExtraModules(Module... modules) {
        return new CayenneTestsEnv(projects, modules, autoClean, retainStrategy);
    }

    public CayenneTestsEnv withoutAutoClean() {
        return new CayenneTestsEnv(projects, extraModules, false, retainStrategy);
    }

    public CayenneTestsEnv withWeakReferences() {
        return new CayenneTestsEnv(projects, extraModules, autoClean, "weak");
    }

    /**
     * Makes ObjectStores retain registered objects with hard references, for tests that check on objects they hold no
     * reference to, e.g. phantom prefetch results.
     */
    public CayenneTestsEnv withHardReferences() {
        return new CayenneTestsEnv(projects, extraModules, autoClean, "hard");
    }

    @Override
    public void beforeEach(ExtensionContext ctx) {
        CayenneRuntime runtime = buildRuntime();
        DataContext context = (DataContext) runtime.newContext();

        DbAdapter firstAdapter = runtime.getDataDomain().getDefaultNode().getAdapter();
        TestDbAdapter testDbAdapter = TestDbAdapter.of(firstAdapter);
        tweakProcedures(runtime, testDbAdapter);

        CompiledTable firstTable = context.getMapping().schema().tables().iterator().next();
        QuotingStrategy quotingStrategy = firstAdapter.getQuotingStrategy(firstTable);

        DbHelper dbHelper = new FlavorAwareDbHelper(COMMON_SCHEMA.dataSource(), quotingStrategy);

        DbCleaner dbCleaner = new DbCleaner(
                COMMON_SCHEMA,
                dbHelper,
                context.getMapping().schema().maps().stream().map(CompiledDataMap::name).collect(Collectors.toSet()));

        this.scope = new TestScope(runtime, context, testDbAdapter, dbHelper, dbCleaner);

        if (autoClean) {
            scope.clean();
        }
    }

    @Override
    public void afterEach(ExtensionContext ctx) {
        if (scope != null) {
            scope.shutdown();
            this.scope = null;
        }
    }

    private CayenneRuntime buildRuntime() {

        List<Module> modules = new ArrayList<>();
        modules.add(b -> CoreModule.extend(b)
                .setProperty(RuntimeProperties.OBJECT_RETAIN_STRATEGY_PROPERTY, retainStrategy));
        modules.add(b -> b.bind(DataNodeFactory.class).to(TelemetricDataNodeFactory.class));
        modules.add(TestProject.module());
        Collections.addAll(modules, extraModules);

        return CayenneRuntime.of()
                .addProjects(projects)
                .addModules(modules)
                .defaultDataNode(COMMON_SCHEMA.dataSource())
                .build();
    }

    // the tweaks change the authored procedures, so the mapping is recompiled for the runtime to see them
    private static void tweakProcedures(CayenneRuntime runtime, TestDbAdapter adapter) {
        Collection<DataMap> dataMaps = TestProject.of(runtime).dataMaps();
        boolean tweaked = false;
        for (DataMap dataMap : dataMaps) {
            for (Procedure proc : dataMap.getProcedures()) {
                adapter.tweakProcedure(proc);
                tweaked = true;
            }
        }
        if (tweaked) {
            runtime.getDataDomain().recompile(dataMaps);
        }
    }

    public DataContext context() {
        return scope.context();
    }

    public TableHelper table(String tableName, String... columns) {
        return new TableHelper(scope.dbHelper(), tableName, columns);
    }

    public CayenneRuntime runtime() {
        return scope.runtime();
    }

    public TestDbAdapter testDbAdapter() {
        return scope.testDbAdapter();
    }

    /**
     * Returns the compiled mapping of the test runtime. The mapping is replaced on {@link #recompile()}, so do not
     * cache it across such changes.
     */
    public CompiledMapping mapping() {
        return scope.runtime().getDataDomain().getMapping();
    }

    /**
     * Returns the authored project of the test runtime, for the tests that change the model: change it, then call
     * {@link #recompile()} for the runtime to see the change.
     */
    public TestProject project() {
        return TestProject.of(scope.runtime());
    }

    /**
     * Recompiles the authored project into the mapping of the test runtime.
     */
    public void recompile() {
        scope.runtime().getDataDomain().recompile(project().dataMaps());
    }

    /**
     * Returns the value object types of the test runtime, needed to compute the cache key of a resolved query.
     */
    public ValueObjectTypeRegistry valueObjectTypes() {
        return scope.runtime().getDataDomain().getValueObjectTypeRegistry();
    }

    public DataNode dataNode() {
        DataDomain channel = scope.runtime().getDataDomain();
        return channel.getDefaultNode();
    }


    public void runWithQueriesBlocked(Runnable task) {
        TestTelemetry.runWithQueriesBlocked(scope.runtime(), task);
    }

    public int runWithQueryCounter(Runnable task) {
        return TestTelemetry.runWithQueryCounter(scope.runtime(), task);
    }

    public List<ResolvedBatch> runWithBatchRecorder(Runnable task) {
        return TestTelemetry.runWithBatchRecorder(scope.runtime(), task);
    }

    public AdhocObjectFactory adhocObjectFactory() {
        return scope.runtime().getInjector().getInstance(AdhocObjectFactory.class);
    }

    public DbCleaner dbCleaner() {
        return scope.dbCleaner();
    }

    private record TestScope(
            CayenneRuntime runtime,
            DataContext context,
            TestDbAdapter testDbAdapter,
            DbHelper dbHelper,
            DbCleaner dbCleaner) {

        void clean() {
            dbCleaner.clean();
        }

        void shutdown() {
            runtime.shutdown();
        }
    }
}
