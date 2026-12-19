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

import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.CayenneRuntimeBuilder;
import org.apache.cayenne.CoreModule;
import org.apache.cayenne.RuntimeProperties;
import org.apache.cayenne.access.DataContext;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.types.ValueObjectTypes;
import org.apache.cayenne.datasource.CayenneDataSource;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.generic.GenericDatabase;
import org.apache.cayenne.di.AdhocObjectFactory;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.di.Key;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.project.DataSourceDescriptor;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.query.resolved.ResolvedBatch;
import org.apache.cayenne.test.jdbc.DbHelper;
import org.apache.cayenne.test.jdbc.TableHelper;
import org.apache.cayenne.unit.datasource.DataSourceConfigLoader;
import org.apache.cayenne.unit.db.TestDatabase;
import org.apache.cayenne.unit.telemetry.TelemetricDatabaseFactories;
import org.apache.cayenne.unit.telemetry.TestTelemetry;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import javax.sql.DataSource;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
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
        return new CayenneTestsEnv(projects, new Module[0], b -> {}, true, "soft");
    }

    private final String[] projects;
    private final Module[] extraModules;
    private final Consumer<CayenneRuntimeBuilder> builderConfig;
    private final boolean autoClean;
    private final String retainStrategy;

    // created in beforeEach, discarded in afterEach
    private TestScope scope;

    private CayenneTestsEnv(
            String[] projects,
            Module[] extraModules,
            Consumer<CayenneRuntimeBuilder> builderConfig,
            boolean autoClean,
            String retainStrategy) {
        this.projects = Objects.requireNonNull(projects);
        this.extraModules = extraModules;
        this.builderConfig = builderConfig;
        this.autoClean = autoClean;
        this.retainStrategy = retainStrategy;
    }
    
    public CayenneTestsEnv withExtraModules(Module... modules) {
        return new CayenneTestsEnv(projects, modules, builderConfig, autoClean, retainStrategy);
    }

    /**
     * Applies extra settings to the runtime builder, e.g. {@link CayenneRuntimeBuilder#disableSharedCache()}.
     */
    public CayenneTestsEnv withBuilder(Consumer<CayenneRuntimeBuilder> builderConfig) {
        return new CayenneTestsEnv(projects, extraModules, builderConfig, autoClean, retainStrategy);
    }

    public CayenneTestsEnv withoutAutoClean() {
        return new CayenneTestsEnv(projects, extraModules, builderConfig, false, retainStrategy);
    }

    public CayenneTestsEnv withWeakReferences() {
        return new CayenneTestsEnv(projects, extraModules, builderConfig, autoClean, "weak");
    }

    /**
     * Makes ObjectStores retain registered objects with hard references, for tests that check on objects they hold no
     * reference to, e.g. phantom prefetch results.
     */
    public CayenneTestsEnv withHardReferences() {
        return new CayenneTestsEnv(projects, extraModules, builderConfig, autoClean, "hard");
    }

    @Override
    public void beforeEach(ExtensionContext ctx) {
        this.scope = createScope(new TestProject(CayenneTestsEnv::tweakProcedures));

        if (autoClean) {
            scope.clean();
        }
    }

    private TestScope createScope(TestProject project) {
        CayenneRuntime runtime = buildRuntime(project);
        DataContext context = (DataContext) runtime.newContext();

        Database firstDatabase = runtime.getDefaultDatabase();
        TestDatabase testDatabase = TestDatabase.of(firstDatabase);

        CompiledTable firstTable = context.getMapping().schema().tables().iterator().next();
        IdentifierQuotes identifierQuotes = firstTable.map().quotingSQLIdentifiers()
                ? firstDatabase.getIdentifierQuotes()
                : IdentifierQuotes.NONE;

        DbHelper dbHelper = new FlavorAwareDbHelper(COMMON_SCHEMA.dataSource(), identifierQuotes);

        DbCleaner dbCleaner = new DbCleaner(
                COMMON_SCHEMA,
                dbHelper,
                context.getMapping().schema().maps().stream().map(CompiledDataMap::name).collect(Collectors.toSet()));

        return new TestScope(project, runtime, context, testDatabase, dbHelper, dbCleaner);
    }

    @Override
    public void afterEach(ExtensionContext ctx) {
        if (scope != null) {
            scope.shutdown();
            this.scope = null;
        }
    }

    private CayenneRuntime buildRuntime(TestProject project) {

        List<Module> modules = new ArrayList<>();
        modules.add(b -> CoreModule.extend(b)
                .setProperty(RuntimeProperties.OBJECT_RETAIN_STRATEGY_PROPERTY, retainStrategy));
        modules.add(b -> b.bind(DatabaseFactories.class).to(TelemetricDatabaseFactories.class));
        modules.add(TestProject.module(project));
        Collections.addAll(modules, extraModules);

        CayenneRuntimeBuilder builder = CayenneRuntime.of()
                .addProjects(projects)
                .addModules(modules)
                .defaultDatabase(COMMON_SCHEMA.dataSource());
        builderConfig.accept(builder);
        return builder.build();
    }

    private static void tweakProcedures(Project project) {
        for (DataMap dataMap : project.getDataMaps()) {
            for (Procedure proc : dataMap.getProcedures()) {
                COMMON_SCHEMA.testDatabase().tweakProcedure(proc);
            }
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

    public TestDatabase testDatabase() {
        return scope.testDatabase();
    }

    /**
     * Returns the compiled mapping of the test runtime. The runtime is replaced on {@link #recompile()}, so do not
     * cache the mapping across such changes.
     */
    public CompiledMapping mapping() {
        return scope.runtime().getMapping();
    }

    /**
     * Returns the authored project of the test runtime, for the tests that change the model: change it, then call
     * {@link #recompile()} for the runtime to see the change.
     */
    public TestProject project() {
        return scope.project();
    }

    /**
     * Replaces the test runtime with a new one, compiled from the changed authored project. The context, the runtime
     * and the mapping obtained before this call belong to the old runtime, that is shut down, so they must be
     * obtained again. The DB data is preserved.
     */
    public void recompile() {
        TestScope old = scope;
        old.shutdown();
        this.scope = createScope(old.project());
    }

    /**
     * Returns the value object types of the test runtime, needed to compute the cache key of a resolved query.
     */
    public ValueObjectTypes valueObjectTypes() {
        return scope.runtime().getInjector().getInstance(ValueObjectTypes.class);
    }

    public Database database() {
        CayenneRuntime channel = scope.runtime();
        return channel.getDefaultDatabase();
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

    /**
     * Creates a Database of the given type with no DataSource, wired with the services of the test runtime. Its
     * ExtendedTypes is that of the default Database of the test runtime.
     *
     * @param dialectArgs the trailing database-specific arguments of the full constructor of the type, e.g. the
     *                    IdentifierQuotes of a GenericDatabase
     */
    @SuppressWarnings("unchecked")
    public <T extends GenericDatabase> T newDatabase(Class<T> type, Object... dialectArgs) {
        Injector injector = scope.runtime().getInjector();

        List<Object> args = new ArrayList<>(List.of(
                "test",
                injector.getInstance(SQLLogger.class),
                injector.getInstance(SelectTranslator.class),
                injector.getInstance(ProcedureTranslator.class),
                injector.getInstance(SQLTranslator.class),
                injector.getInstance(Key.get(BatchTranslator.class, BatchTranslator.INSERT)),
                injector.getInstance(Key.get(BatchTranslator.class, BatchTranslator.UPDATE)),
                injector.getInstance(Key.get(BatchTranslator.class, BatchTranslator.DELETE)),
                scope.runtime().getDefaultDatabase().getExtendedTypes(),
                injector.getInstance(RowReaderFactory.class)));

        // no DataSource and no custom PkGenerator (List.of(..) doesn't take nulls)
        args.add(1, null);
        args.add(2, null);
        args.addAll(Arrays.asList(dialectArgs));

        Constructor<?> constructor = Arrays.stream(type.getConstructors())
                .filter(c -> c.getParameterCount() == args.size())
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No full constructor in " + type.getName()));
        try {
            return (T) constructor.newInstance(args.toArray());
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Error creating " + type.getName(), e);
        }
    }

    public DbCleaner dbCleaner() {
        return scope.dbCleaner();
    }

    private record TestScope(
            TestProject project,
            CayenneRuntime runtime,
            DataContext context,
            TestDatabase testDatabase,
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
