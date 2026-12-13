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

import org.apache.cayenne.access.flush.operation.ConditionalSoftDeleteDbRowOpFactory;
import org.apache.cayenne.access.flush.operation.DeleteDbRowOpFactory;
import org.apache.cayenne.access.lifecycle.LifecycleEventsManager;
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypeFactory;
import org.apache.cayenne.access.types.ValueObjectType;
import org.apache.cayenne.commitlog.CommitLogFilter;
import org.apache.cayenne.commitlog.CommitLogListener;
import org.apache.cayenne.commitlog.meta.AnnotationCommitLogEntityFactory;
import org.apache.cayenne.commitlog.meta.CommitLogEntityFactory;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.DatabaseDetector;
import org.apache.cayenne.db.Dialects;
import org.apache.cayenne.db.db2.DB2Detector;
import org.apache.cayenne.db.derby.DerbyDetector;
import org.apache.cayenne.db.firebird.FirebirdDetector;
import org.apache.cayenne.db.frontbase.FrontBaseDetector;
import org.apache.cayenne.db.generic.GenericDetector;
import org.apache.cayenne.db.h2.H2Detector;
import org.apache.cayenne.db.hsqldb.HSQLDBDetector;
import org.apache.cayenne.db.ingres.IngresDetector;
import org.apache.cayenne.db.mysql.MySQLDetector;
import org.apache.cayenne.db.oracle.OracleDetector;
import org.apache.cayenne.db.postgres.PostgresDetector;
import org.apache.cayenne.db.sqlite.SQLiteDetector;
import org.apache.cayenne.db.sqlserver.SQLServerDetector;
import org.apache.cayenne.db.sybase.SybaseDetector;
import org.apache.cayenne.di.Binder;
import org.apache.cayenne.di.ListBuilder;
import org.apache.cayenne.di.MapBuilder;
import org.apache.cayenne.graph.GraphChangeHandler;
import org.apache.cayenne.project.ProjectLoadingMode;
import org.apache.cayenne.tx.TransactionFilter;

import java.util.function.Consumer;

/**
 * A builder of extensions for {@link CoreModule}.
 *
 * @see CoreModule#extend(Binder)
 * @since 5.0
 */
public class CoreModuleExtender {

    private final Binder binder;

    private MapBuilder<String> properties;
    private MapBuilder<DatabaseDetector> builtInDatabaseDetectors;
    private MapBuilder<DatabaseDetector> adapterDetectors;
    private ListBuilder<DataChannelQueryFilter> queryFilters;
    private ListBuilder<DataChannelSyncFilter> syncFilters;
    private ListBuilder<Consumer<LifecycleEventsManager>> listeners;
    private ListBuilder<ExtendedType> defaultExtendedTypes;
    private ListBuilder<ExtendedType> userExtendedTypes;
    private ListBuilder<ExtendedTypeFactory> extendedTypeFactories;
    private ListBuilder<ValueObjectType> valueObjectTypes;
    private ListBuilder<CommitLogListener> commitLogListeners;
    private boolean commitLogFilterRegistered;

    protected CoreModuleExtender(Binder binder) {
        this.binder = binder;
    }

    protected CoreModuleExtender initAllExtensions() {
        contributeProperties();
        contributeBuiltInDatabaseDetectors();
        contributeDatabaseDetectors();
        contributeQueryFilters();
        contributeSyncFilters();
        contributeListeners();
        contributeDefaultExtendedTypes();
        contributeUserExtendedTypes();
        contributeExtendedTypeFactories();
        contributeValueObjectTypes();
        contributeCommitLogListeners();
        return this;
    }

    /**
     * Sets Cayenne runtime property. Property names known to Cayenne are defined in the {@link Constants} interface.
     */
    public CoreModuleExtender setProperty(String key, Object value) {
        contributeProperties().put(key, value != null ? value.toString() : null);
        return this;
    }

    /**
     * Configures the stack to synchronize data between ObjectContexts. This is false by default.
     */
    public CoreModuleExtender syncContexts() {
        contributeProperties().put(RuntimeProperties.CONTEXTS_SYNC_PROPERTY, "true");
        return this;
    }

    /**
     * Sets transaction management to either external. By default, transactions are internally managed by Cayenne.
     */
    public CoreModuleExtender externalTransactions() {
        contributeProperties().put(RuntimeProperties.EXTERNAL_TX_PROPERTY, "true");
        return this;
    }

    /**
     * Enables "soft delete" for entities whose tables contain a BOOLEAN column with the given name. Instead of a SQL
     * DELETE, such entities are deleted by an {@code UPDATE ... SET <columnName> = true}, so the row physically stays
     * in the table. Tables that have no column with the given name (or whose column of that name is not BOOLEAN) are
     * unaffected and are deleted with a regular SQL DELETE. A NULL value in the column is treated as "not deleted".
     *
     * <p>This setting only affects the delete path. Hiding soft-deleted rows from queries remains the responsibility
     * of the mapping, e.g. a DbEntity qualifier like {@code DELETED = false or DELETED = null}.
     *
     * @param columnName the name of the BOOLEAN column marking soft-deleted rows
     * @since 5.0
     */
    public CoreModuleExtender softDeleteIfColumnPresent(String columnName) {
        binder.bind(DeleteDbRowOpFactory.class).toInstance(new ConditionalSoftDeleteDbRowOpFactory(columnName));
        return this;
    }

    /**
     * Sets max size of snapshot cache.
     *
     * @param size max size of snapshot cache
     */
    public CoreModuleExtender snapshotCacheSize(int size) {
        contributeProperties().put(RuntimeProperties.SNAPSHOT_CACHE_SIZE_PROPERTY, Integer.toString(size));
        return this;
    }

    /**
     * Sets the maximum number of object IDs to match in a single query for queries that select objects based on a
     * collection of ObjectIds, such as paginated queries and DISJOINT_BY_ID prefetches. Zero or negative value means
     * no limit.
     *
     * @param size max number of IDs per generated query
     * @since 5.0
     */
    public CoreModuleExtender maxIdQualifierSize(int size) {
        contributeProperties().put(RuntimeProperties.MAX_ID_QUALIFIER_SIZE_PROPERTY, Integer.toString(size));
        return this;
    }

    /**
     * Configures the stack to load the full project model, including comments, cgen and DB import pieces. Those are not
     * used in runtime and are skipped by default.
     *
     * @since 6.0
     */
    public CoreModuleExtender loadFullProjectModel() {
        binder.bind(ProjectLoadingMode.class).toInstance(ProjectLoadingMode.FULL);
        return this;
    }

    /**
     * Adds a custom query filter to the end of the existing filter list
     */
    public CoreModuleExtender addQueryFilter(DataChannelQueryFilter queryFilter) {
        contributeQueryFilters().add(queryFilter);
        return this;
    }

    /**
     * Adds a custom query filter to the end of the existing filter list
     */
    public CoreModuleExtender addQueryFilter(Class<? extends DataChannelQueryFilter> queryFilterType) {
        contributeQueryFilters().add(queryFilterType);
        return this;
    }

    /**
     * Adds a custom sync filter.
     */
    public CoreModuleExtender addSyncFilter(DataChannelSyncFilter syncFilter) {
        contributeSyncFilters().add(syncFilter);
        return this;
    }

    /**
     * Adds a custom sync filter.
     */
    public CoreModuleExtender addSyncFilter(Class<? extends DataChannelSyncFilter> syncFilterType) {
        contributeSyncFilters().add(syncFilterType);
        return this;
    }

    /**
     * Adds a custom sync filter. Depending on the "includeInTransaction" parameter value it is added either
     * before or after the {@link TransactionFilter}.
     */
    public CoreModuleExtender addSyncFilter(DataChannelSyncFilter syncFilter, boolean includeInTransaction) {
        if (includeInTransaction) {
            contributeSyncFilters().insertBefore(syncFilter, TransactionFilter.class);
        } else {
            contributeSyncFilters().addAfter(syncFilter, TransactionFilter.class);
        }

        return this;
    }

    /**
     * Adds a custom sync filter. Depending on the "includeInTransaction" parameter value it is added either
     * before or after the {@link TransactionFilter}.
     */
    public CoreModuleExtender addSyncFilter(Class<? extends DataChannelSyncFilter> syncFilterType, boolean includeInTransaction) {
        if (includeInTransaction) {
            contributeSyncFilters().insertBefore(syncFilterType, TransactionFilter.class);
        } else {
            contributeSyncFilters().addAfter(syncFilterType, TransactionFilter.class);
        }

        return this;
    }

    /**
     * Registers a listener of the events fired right after a new object is created inside
     * {@code ObjectContext.newObject()}, for the given entities and their subclasses, or for all entities if no entity
     * classes are given. The listener is typically a method reference, e.g.
     * {@code addPostAddListener(auditor::artistAdded, Artist.class)}.
     *
     * @since 6.0
     */
    @SafeVarargs
    public final <T extends Persistent> CoreModuleExtender addPostAddListener(
            Consumer<? super T> listener,
            Class<? extends T>... entityClasses) {
        contributeListeners().add(manager -> manager.postAdd().addListener(listener, entityClasses));
        return this;
    }

    /**
     * Registers a listener of the events fired right before a new object is committed, for the given
     * entities and their subclasses, or for all entities if no entity classes are given. The listener is typically a
     * method reference, e.g.
     * {@code addPrePersistListener(auditor::artistAdded, Artist.class)}.
     *
     * @since 6.0
     */
    @SafeVarargs
    public final <T extends Persistent> CoreModuleExtender addPrePersistListener(
            Consumer<? super T> listener,
            Class<? extends T>... entityClasses) {
        contributeListeners().add(manager -> manager.prePersist().addListener(listener, entityClasses));
        return this;
    }

    /**
     * Registers a listener of the events fired right after a commit of a new object is done, for the given
     * entities and their subclasses, or for all entities if no entity classes are given. The listener is typically a
     * method reference, e.g.
     * {@code addPostPersistListener(auditor::artistAdded, Artist.class)}.
     *
     * @since 6.0
     */
    @SafeVarargs
    public final <T extends Persistent> CoreModuleExtender addPostPersistListener(
            Consumer<? super T> listener,
            Class<? extends T>... entityClasses) {
        contributeListeners().add(manager -> manager.postPersist().addListener(listener, entityClasses));
        return this;
    }

    /**
     * Registers a listener of the events fired right before a modified object is committed, for the given
     * entities and their subclasses, or for all entities if no entity classes are given. The listener is typically a
     * method reference, e.g.
     * {@code addPreUpdateListener(auditor::artistAdded, Artist.class)}.
     *
     * @since 6.0
     */
    @SafeVarargs
    public final <T extends Persistent> CoreModuleExtender addPreUpdateListener(
            Consumer<? super T> listener,
            Class<? extends T>... entityClasses) {
        contributeListeners().add(manager -> manager.preUpdate().addListener(listener, entityClasses));
        return this;
    }

    /**
     * Registers a listener of the events fired right after a commit of a modified object is done, for the given
     * entities and their subclasses, or for all entities if no entity classes are given. The listener is typically a
     * method reference, e.g.
     * {@code addPostUpdateListener(auditor::artistAdded, Artist.class)}.
     *
     * @since 6.0
     */
    @SafeVarargs
    public final <T extends Persistent> CoreModuleExtender addPostUpdateListener(
            Consumer<? super T> listener,
            Class<? extends T>... entityClasses) {
        contributeListeners().add(manager -> manager.postUpdate().addListener(listener, entityClasses));
        return this;
    }

    /**
     * Registers a listener of the events fired right before an object is deleted inside
     * {@code ObjectContext.deleteObjects()}, for the given entities and their subclasses, or for all entities if no
     * entity classes are given. The listener is typically a method reference, e.g.
     * {@code addPreRemoveListener(auditor::artistAdded, Artist.class)}.
     *
     * @since 6.0
     */
    @SafeVarargs
    public final <T extends Persistent> CoreModuleExtender addPreRemoveListener(
            Consumer<? super T> listener,
            Class<? extends T>... entityClasses) {
        contributeListeners().add(manager -> manager.preRemove().addListener(listener, entityClasses));
        return this;
    }

    /**
     * Registers a listener of the events fired right after a commit of a deleted object is done, for the given
     * entities and their subclasses, or for all entities if no entity classes are given. The listener is typically a
     * method reference, e.g.
     * {@code addPostRemoveListener(auditor::artistAdded, Artist.class)}.
     *
     * @since 6.0
     */
    @SafeVarargs
    public final <T extends Persistent> CoreModuleExtender addPostRemoveListener(
            Consumer<? super T> listener,
            Class<? extends T>... entityClasses) {
        contributeListeners().add(manager -> manager.postRemove().addListener(listener, entityClasses));
        return this;
    }

    /**
     * Registers a listener of the events fired after an object is fetched, reverted or resolved from a fault, for the
     * given entities and their subclasses, or for all entities if no entity classes are given. The listener is
     * typically a method reference, e.g.
     * {@code addPostLoadListener(auditor::artistAdded, Artist.class)}.
     *
     * @since 6.0
     */
    @SafeVarargs
    public final <T extends Persistent> CoreModuleExtender addPostLoadListener(
            Consumer<? super T> listener,
            Class<? extends T>... entityClasses) {
        contributeListeners().add(manager -> manager.postLoad().addListener(listener, entityClasses));
        return this;
    }

    /**
     * Registers a DatabaseDetector for a SQL dialect. The detector creates the Database when the dialect is
     * configured explicitly, and recognizes the databases of the dialect when it is not. A detector registered under
     * the name of a built-in dialect replaces the built-in detector. The Databases created by the detector must
     * report the same name from {@link Database#getDialect()}.
     *
     * @see org.apache.cayenne.db.Dialects
     * @since 6.0
     */
    public CoreModuleExtender addDatabaseDetector(String dialect, DatabaseDetector detector) {
        contributeDatabaseDetectors().put(Dialects.checkName(dialect), detector);
        return this;
    }

    /**
     * Registers a DatabaseDetector for a SQL dialect. The detector creates the Database when the dialect is
     * configured explicitly, and recognizes the databases of the dialect when it is not. A detector registered under
     * the name of a built-in dialect replaces the built-in detector. The Databases created by the detector must
     * report the same name from {@link Database#getDialect()}.
     *
     * @see org.apache.cayenne.db.Dialects
     * @since 6.0
     */
    public CoreModuleExtender addDatabaseDetector(String dialect, Class<? extends DatabaseDetector> detectorType) {
        contributeDatabaseDetectors().put(Dialects.checkName(dialect), detectorType);
        return this;
    }

    // the detectors of the dialects built into Cayenne. Kept apart from the user detectors, that take precedence
    protected CoreModuleExtender addBuiltInDatabaseDetectors() {
        contributeBuiltInDatabaseDetectors()
                .put(Dialects.GENERIC, GenericDetector.class)
                .put(Dialects.DB2, DB2Detector.class)
                .put(Dialects.DERBY, DerbyDetector.class)
                .put(Dialects.FIREBIRD, FirebirdDetector.class)
                .put(Dialects.FRONTBASE, FrontBaseDetector.class)
                .put(Dialects.H2, H2Detector.class)
                .put(Dialects.HSQLDB, HSQLDBDetector.class)
                .put(Dialects.INGRES, IngresDetector.class)
                .put(Dialects.MYSQL, MySQLDetector.class)
                .put(Dialects.ORACLE, OracleDetector.class)
                .put(Dialects.POSTGRES, PostgresDetector.class)
                .put(Dialects.SQLITE, SQLiteDetector.class)
                .put(Dialects.SQLSERVER, SQLServerDetector.class)
                .put(Dialects.SYBASE, SybaseDetector.class);
        return this;
    }

    /**
     * Adds a default Database-agnostic ExtendedType. "Default" types are loaded before database-provided or "user"
     * types, so they may be overridden by those.
     */
    public CoreModuleExtender addDefaultExtendedType(ExtendedType<?> type) {
        contributeDefaultExtendedTypes().add(type);
        return this;
    }

    /**
     * Adds a default Database-agnostic ExtendedType. "Default" types are loaded before database-provided or "user"
     * types, so they may be overridden by those.
     */
    public CoreModuleExtender addDefaultExtendedType(Class<? extends ExtendedType<?>> type) {
        contributeDefaultExtendedTypes().add(type);
        return this;
    }

    /**
     * Adds a Database-agnostic ExtendedType. "User" types are loaded after default and database-provided types and
     * can override those.
     */
    public CoreModuleExtender addUserExtendedType(ExtendedType<?> type) {
        contributeUserExtendedTypes().add(type);
        return this;
    }

    /**
     * Adds a Database-agnostic ExtendedType. "User" types are loaded after default and database-provided types and
     * can override those.
     */
    public CoreModuleExtender addUserExtendedType(Class<? extends ExtendedType<?>> type) {
        contributeUserExtendedTypes().add(type);
        return this;
    }

    /**
     * Adds an ExtendedTypeFactory used for dynamic extended type creation.
     */
    public CoreModuleExtender addExtendedTypeFactory(ExtendedTypeFactory factory) {
        contributeExtendedTypeFactories().add(factory);
        return this;
    }

    /**
     * Adds an ExtendedTypeFactory used for dynamic extended type creation.
     */
    public CoreModuleExtender addExtendedTypeFactory(Class<? extends ExtendedTypeFactory> factoryType) {
        contributeExtendedTypeFactories().add(factoryType);
        return this;
    }

    /**
     * Adds a custom {@link ValueObjectType}.
     */
    public CoreModuleExtender addValueObjectType(ValueObjectType<?, ?> type) {
        contributeValueObjectTypes().add(type);
        return this;
    }

    /**
     * Adds a custom {@link ValueObjectType}.
     */
    public CoreModuleExtender addValueObjectType(Class<? extends ValueObjectType<?, ?>> type) {
        contributeValueObjectTypes().add(type);
        return this;
    }

    /**
     * Registers a commit log listener that receives post-commit change notifications.
     *
     * @since 5.0
     */
    public CoreModuleExtender addCommitLogListener(CommitLogListener listener) {
        contributeCommitLogListeners().add(listener);
        ensureCommitLogFilterRegistered(true);
        return this;
    }

    /**
     * Registers a commit log listener type that receives post-commit change notifications.
     *
     * @since 5.0
     */
    public CoreModuleExtender addCommitLogListener(Class<? extends CommitLogListener> listenerType) {
        contributeCommitLogListeners().add(listenerType);
        ensureCommitLogFilterRegistered(true);
        return this;
    }

    /**
     * Restricts commit log auditing to entities annotated with {@link org.apache.cayenne.annotation.CommitLog}.
     * By default all entities are audited.
     *
     * @since 5.0
     */
    public CoreModuleExtender commitLogAnnotationEntitiesOnly() {
        binder.bind(CommitLogEntityFactory.class).to(AnnotationCommitLogEntityFactory.class);
        return this;
    }

    /**
     * Installs a custom factory for commit log entity metadata.
     *
     * @since 5.0
     */
    public CoreModuleExtender commitLogEntityFactory(Class<? extends CommitLogEntityFactory> factoryType) {
        binder.bind(CommitLogEntityFactory.class).to(factoryType);
        return this;
    }

    /**
     * Configures commit log listeners to be notified outside the database transaction. By default listeners are called
     * within the transaction, allowing them to participate in the same commit. Use this option when listeners may
     * themselves write to the database and you want to avoid nested transactions.
     *
     * @since 5.0
     */
    public CoreModuleExtender excludeCommitLogFromTransaction() {
        GraphChangeHandler noopHandler = new GraphChangeHandler() {};
        DataChannelSyncFilter diffInitFilter = (originatingContext, changes, syncType, filterChain) -> {
            changes.apply(noopHandler);
            return filterChain.onSync(originatingContext, changes, syncType);
        };
        contributeSyncFilters().insertBefore(diffInitFilter, TransactionFilter.class);
        ensureCommitLogFilterRegistered(false);
        return this;
    }

    private void ensureCommitLogFilterRegistered(boolean inTx) {
        if (!commitLogFilterRegistered) {
            if (inTx) {
                contributeSyncFilters().insertBefore(CommitLogFilter.class, TransactionFilter.class);
            } else {
                contributeSyncFilters().addAfter(CommitLogFilter.class, TransactionFilter.class);
            }
            commitLogFilterRegistered = true;
        }
    }

    private ListBuilder<CommitLogListener> contributeCommitLogListeners() {
        if (commitLogListeners == null) {
            commitLogListeners = binder.bindList(CommitLogListener.class);
        }
        return commitLogListeners;
    }

    private MapBuilder<String> contributeProperties() {
        if (properties == null) {
            properties = binder.bindMap(String.class, CoreModule.PROPERTIES_MAP);
        }
        return properties;
    }

    private ListBuilder<DataChannelQueryFilter> contributeQueryFilters() {
        if (queryFilters == null) {
            queryFilters = binder.bindList(DataChannelQueryFilter.class);
        }
        return queryFilters;
    }

    private ListBuilder<DataChannelSyncFilter> contributeSyncFilters() {
        if (syncFilters == null) {
            syncFilters = binder.bindList(DataChannelSyncFilter.class);
        }
        return syncFilters;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private ListBuilder<Consumer<LifecycleEventsManager>> contributeListeners() {
        if (listeners == null) {
            // the list holds Consumer<LifecycleEventsManager> lambdas, but DI keys are not parameterized
            listeners = (ListBuilder) binder.bindList(Consumer.class, CoreModule.DOMAIN_LISTENERS_LIST);
        }
        return listeners;
    }

    private MapBuilder<DatabaseDetector> contributeBuiltInDatabaseDetectors() {
        if (builtInDatabaseDetectors == null) {
            builtInDatabaseDetectors = binder.bindMap(DatabaseDetector.class,
                    CoreModule.BUILT_IN_DATABASE_DETECTORS_MAP);
        }
        return builtInDatabaseDetectors;
    }

    private MapBuilder<DatabaseDetector> contributeDatabaseDetectors() {
        if (adapterDetectors == null) {
            adapterDetectors = binder.bindMap(DatabaseDetector.class, CoreModule.DATABASE_DETECTORS_MAP);
        }
        return adapterDetectors;
    }

    private ListBuilder<ExtendedType> contributeDefaultExtendedTypes() {
        if (defaultExtendedTypes == null) {
            defaultExtendedTypes = binder.bindList(ExtendedType.class,
                                                   CoreModule.DEFAULT_TYPES_LIST);
        }
        return defaultExtendedTypes;
    }

    private ListBuilder<ExtendedType> contributeUserExtendedTypes() {
        if (userExtendedTypes == null) {
            userExtendedTypes = binder.bindList(ExtendedType.class,
                                                CoreModule.USER_TYPES_LIST);
        }
        return userExtendedTypes;
    }

    private ListBuilder<ExtendedTypeFactory> contributeExtendedTypeFactories() {
        if (extendedTypeFactories == null) {
            extendedTypeFactories = binder.bindList(ExtendedTypeFactory.class,
                                                    CoreModule.TYPE_FACTORIES_LIST);
        }
        return extendedTypeFactories;
    }

    private ListBuilder<ValueObjectType> contributeValueObjectTypes() {
        if (valueObjectTypes == null) {
            valueObjectTypes = binder.bindList(ValueObjectType.class);
        }
        return valueObjectTypes;
    }
}
