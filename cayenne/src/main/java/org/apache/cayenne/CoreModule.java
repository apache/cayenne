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

import org.apache.cayenne.access.DataContextFactoryFactory;
import org.apache.cayenne.access.DataRowStoreFactory;
import org.apache.cayenne.access.DefaultDataRowStoreFactory;
import org.apache.cayenne.access.ObjectContextFactoryFactory;
import org.apache.cayenne.access.flush.RuntimeFlushActionFactory;
import org.apache.cayenne.access.flush.DefaultRuntimeFlushActionFactory;
import org.apache.cayenne.access.flush.operation.DbRowOpPlanner;
import org.apache.cayenne.access.flush.operation.DefaultDbRowOpPlanner;
import org.apache.cayenne.access.flush.operation.DeleteDbRowOpFactory;
import org.apache.cayenne.access.flush.operation.HardDeleteDbRowOpFactory;
import org.apache.cayenne.access.jdbc.reader.DefaultRowReaderFactory;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.translator.batch.DeleteBatchTranslator;
import org.apache.cayenne.access.translator.batch.InsertBatchTranslator;
import org.apache.cayenne.access.translator.batch.UpdateBatchTranslator;
import org.apache.cayenne.access.translator.procedure.DatabaseDelegatedProcedureTranslator;
import org.apache.cayenne.access.translator.select.DatabaseDelegatedSelectTranslator;
import org.apache.cayenne.access.translator.sql.DefaultSQLTranslator;
import org.apache.cayenne.access.translator.sql.DefaultTemplateContextFactory;
import org.apache.cayenne.access.translator.sql.TemplateContextFactory;
import org.apache.cayenne.access.types.*;
import org.apache.cayenne.cache.MapQueryCacheProvider;
import org.apache.cayenne.cache.QueryCache;
import org.apache.cayenne.commitlog.CommitLogFilter;
import org.apache.cayenne.commitlog.meta.CommitLogEntityFactory;
import org.apache.cayenne.commitlog.meta.IncludeAllCommitLogEntityFactory;
import org.apache.cayenne.db.DatabaseFactory;
import org.apache.cayenne.di.AdhocObjectFactory;
import org.apache.cayenne.di.Binder;
import org.apache.cayenne.di.ClassLoaderManager;
import org.apache.cayenne.di.Key;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.di.spi.DefaultAdhocObjectFactory;
import org.apache.cayenne.di.spi.DefaultClassLoaderManager;
import org.apache.cayenne.event.EventBridge;
import org.apache.cayenne.event.EventManager;
import org.apache.cayenne.event.EventManagerProvider;
import org.apache.cayenne.event.NoopEventBridgeProvider;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.log.Slf4jSQLLogger;
import org.apache.cayenne.map.compiled.DefaultMappingCompiler;
import org.apache.cayenne.map.compiled.MappingCompiler;
import org.apache.cayenne.project.DefaultProjectMerger;
import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.project.ProjectLoadingMode;
import org.apache.cayenne.project.ProjectMerger;
import org.apache.cayenne.project.upgrade.ProjectFileUpgrader;
import org.apache.cayenne.project.xml.XMLProjectLoader;
import org.apache.cayenne.project.xml.XMLReaderProvider;
import org.apache.cayenne.reflect.generic.DefaultValueComparisonStrategyFactory;
import org.apache.cayenne.reflect.generic.ValueComparisonStrategyFactory;
import org.apache.cayenne.resource.ClassLoaderResourceLocator;
import org.apache.cayenne.resource.ResourceLocator;
import org.apache.cayenne.tx.DefaultTransactionFactory;
import org.apache.cayenne.tx.DefaultTransactionManager;
import org.apache.cayenne.tx.TransactionFactory;
import org.apache.cayenne.tx.TransactionFilter;
import org.apache.cayenne.tx.TransactionManager;
import org.xml.sax.XMLReader;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.function.Consumer;

/**
 * A DI module containing all Cayenne runtime configuration.
 *
 * @since 5.0
 */
public class CoreModule implements Module {

    /**
     * A DI container key for the Map&lt;String, String&gt; storing properties used by built-in Cayenne service.
     *
     * @see CoreModuleExtender#setProperty(String, Object)
     */
    public static final String PROPERTIES_MAP = "cayenne.properties";

    /**
     * A DI container key for the Map&lt;String, DatabaseDetector&gt; of the detectors of the built-in SQL dialects,
     * keyed by the dialect name.
     *
     * @since 6.0
     */
    public static final String BUILT_IN_DATABASE_DETECTORS_MAP = "cayenne.built_in_database_detectors";

    /**
     * A DI container key for the Map&lt;String, DatabaseDetector&gt; of the user-provided detectors of SQL dialects,
     * keyed by the dialect name. They take precedence over the built-in ones.
     *
     * @see CoreModuleExtender#addDatabaseDetector(String, Class)
     * @since 6.0
     */
    public static final String DATABASE_DETECTORS_MAP = "cayenne.database_detectors";

    /**
     * A DI container key for the List&lt;Consumer&lt;LifecycleEventsManager&gt;&gt; of lifecycle event listener
     * registrations.
     *
     * @see CoreModuleExtender#addPostAddListener(Consumer, Class[])
     */
    public static final String DOMAIN_LISTENERS_LIST = "cayenne.domain_listeners";

    /**
     * A DI container key for the List&lt;ExtendedType&gt; storing default Database-agnostic ExtendedTypes.
     *
     * @see CoreModuleExtender#addDefaultExtendedType(ExtendedType)
     */
    public static final String DEFAULT_TYPES_LIST = "cayenne.default_types";

    /**
     * A DI container key for the List&lt;ExtendedType&gt; storing a user-provided ExtendedTypes.
     *
     * @see CoreModuleExtender#addUserExtendedType(ExtendedType)
     */
    public static final String USER_TYPES_LIST = "cayenne.user_types";

    /**
     * A DI container key for the List&lt;ExtendedTypeFactory&gt; storing default and user-provided
     * ExtendedTypeFactories.
     *
     * @see CoreModuleExtender#addExtendedTypeFactory(Class)
     */
    public static final String TYPE_FACTORIES_LIST = "cayenne.type_factories";

    private static final int DEFAULT_MAX_ID_QUALIFIER_SIZE = 10000;

    /**
     * Returns an extender object that allows the app to customize the CoreModule services.
     *
     * @since 5.0
     */
    public static CoreModuleExtender extend(Binder b) {
        return new CoreModuleExtender(b);
    }

    /**
     * Creates a new {@link CoreModule}.
     *
     * @since 4.0
     */
    public CoreModule() {
    }

    public void configure(Binder binder) {

        extend(binder).initAllExtensions()

                // global stack properties
                .setProperty(RuntimeProperties.MAX_ID_QUALIFIER_SIZE_PROPERTY, DEFAULT_MAX_ID_QUALIFIER_SIZE)
                .setProperty(RuntimeProperties.CONTEXTS_SYNC_PROPERTY, "false")

                .addBuiltInDatabaseDetectors()

                .addSyncFilter(TransactionFilter.class)

                // ExtendedTypes
                .addDefaultExtendedType(new VoidType())
                .addDefaultExtendedType(new BigDecimalType())
                .addDefaultExtendedType(new BooleanType())
                .addDefaultExtendedType(new ByteType(false))
                .addDefaultExtendedType(new CharType(false, true))
                .addDefaultExtendedType(new DoubleType())
                .addDefaultExtendedType(new FloatType())
                .addDefaultExtendedType(new IntegerType())
                .addDefaultExtendedType(new LongType())
                .addDefaultExtendedType(new ShortType(false))
                .addDefaultExtendedType(new ByteArrayType(false, true))
                .addDefaultExtendedType(new DateType())
                .addDefaultExtendedType(new TimeType())
                .addDefaultExtendedType(new TimestampType())
                .addDefaultExtendedType(new DurationType())
                .addDefaultExtendedType(new LocalDateType())
                .addDefaultExtendedType(new LocalTimeType())
                .addDefaultExtendedType(new LocalDateTimeType())
                // TODO: this one should be converted from ExtendedType to ValueType
                .addDefaultExtendedType(new UtilDateType())
                .addDefaultExtendedType(new CalendarType<>(GregorianCalendar.class))
                .addDefaultExtendedType(new CalendarType<>(Calendar.class))
                .addDefaultExtendedType(new UUIDType())
                .addDefaultExtendedType(new GeoJsonType())
                .addDefaultExtendedType(new WktType())

                .addExtendedTypeFactory(new InternalUnsupportedTypeFactory())

                // ValueObjectTypes
                .addValueObjectType(BigIntegerValueType.class)
                .addValueObjectType(BigDecimalValueType.class)
                .addValueObjectType(PeriodValueType.class)
                .addValueObjectType(CharacterValueType.class);

        binder.bind(ValueObjectTypeRegistry.class).to(DefaultValueObjectTypeRegistry.class);
        binder.bind(ValueComparisonStrategyFactory.class).to(DefaultValueComparisonStrategyFactory.class);

        binder.bind(SQLLogger.class).to(Slf4jSQLLogger.class);
        binder.bind(ClassLoaderManager.class).to(DefaultClassLoaderManager.class);
        binder.bind(AdhocObjectFactory.class).to(DefaultAdhocObjectFactory.class);
        binder.bind(EventManager.class).toProvider(EventManagerProvider.class);
        // TODO: the query cache is a stateful object owned by the runtime, not a service. Move it out of DI, and have
        //  CayenneRuntimeBuilder create it and pass it to CayenneRuntime, like the shared snapshot cache
        binder.bind(QueryCache.class).toProvider(MapQueryCacheProvider.class);
        binder.bind(EventBridge.class).toProvider(NoopEventBridgeProvider.class);
        binder.bind(DataRowStoreFactory.class).to(DefaultDataRowStoreFactory.class);

        binder.bind(DatabaseFactory.class).to(DatabaseFactory.class);

        binder.bind(ObjectContextFactoryFactory.class).to(DataContextFactoryFactory.class);
        binder.bind(TransactionFactory.class).to(DefaultTransactionFactory.class);

        // a service to load project XML descriptors
        binder.bind(ProjectLoader.class).to(XMLProjectLoader.class);
        binder.bind(ProjectMerger.class).to(DefaultProjectMerger.class);

        binder.bind(ProjectFileUpgrader.class).to(ProjectFileUpgrader.class);

        binder.bind(ProjectLoadingMode.class).toInstance(ProjectLoadingMode.RUNTIME);

        // a locator of resources, such as XML descriptors
        binder.bind(ResourceLocator.class).to(ClassLoaderResourceLocator.class);

        // a global properties object
        binder.bind(RuntimeProperties.class).to(DefaultRuntimeProperties.class);

        binder.bind(MappingCompiler.class).to(DefaultMappingCompiler.class);

        // translators
        binder.bind(SQLTranslator.class).to(DefaultSQLTranslator.class);
        binder.bind(TemplateContextFactory.class).to(DefaultTemplateContextFactory.class);
        binder.bind(Key.get(BatchTranslator.class, BatchTranslator.INSERT)).to(InsertBatchTranslator.class);
        binder.bind(Key.get(BatchTranslator.class, BatchTranslator.UPDATE)).to(UpdateBatchTranslator.class);
        binder.bind(Key.get(BatchTranslator.class, BatchTranslator.DELETE)).to(DeleteBatchTranslator.class);

        // these two translators are Database-provided by default, but can be overridden by users
        binder.bind(SelectTranslator.class).to(DatabaseDelegatedSelectTranslator.class);
        binder.bind(ProcedureTranslator.class).to(DatabaseDelegatedProcedureTranslator.class);

        binder.bind(TransactionManager.class).to(DefaultTransactionManager.class);
        binder.bind(RowReaderFactory.class).to(DefaultRowReaderFactory.class);

        binder.bind(XMLReader.class).toProviderInstance(new XMLReaderProvider(false)).withoutScope();

        binder.bind(RuntimeFlushActionFactory.class).to(DefaultRuntimeFlushActionFactory.class);
        binder.bind(DbRowOpPlanner.class).to(DefaultDbRowOpPlanner.class);
        binder.bind(DeleteDbRowOpFactory.class).to(HardDeleteDbRowOpFactory.class);

        binder.bind(CommitLogFilter.class).to(CommitLogFilter.class);
        binder.bind(CommitLogEntityFactory.class).to(IncludeAllCommitLogEntityFactory.class);
    }
}
