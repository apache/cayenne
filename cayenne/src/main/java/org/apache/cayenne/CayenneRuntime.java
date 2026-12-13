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

import org.apache.cayenne.access.DataContext;
import org.apache.cayenne.access.DataDomain;
import org.apache.cayenne.access.RuntimeIdQueryAction;
import org.apache.cayenne.access.RuntimeQueryAction;
import org.apache.cayenne.access.RuntimeRelationshipAction;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.access.DataRowStore;
import org.apache.cayenne.access.DataRowStoreFactory;
import org.apache.cayenne.access.DomainStoppedException;
import org.apache.cayenne.access.ObjectContextFactory;
import org.apache.cayenne.access.QueryContext;
import org.apache.cayenne.access.flush.RuntimeFlushAction;
import org.apache.cayenne.access.flush.RuntimeFlushActionFactory;
import org.apache.cayenne.access.lifecycle.LifecycleEventsManager;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.cache.NestedQueryCache;
import org.apache.cayenne.cache.QueryCache;
import org.apache.cayenne.di.BeforeScopeEnd;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.event.EventManager;
import org.apache.cayenne.graph.CompoundDiff;
import org.apache.cayenne.graph.GraphDiff;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.MappingCompiler;
import org.apache.cayenne.query.resolved.ResolvedQuery;
import org.apache.cayenne.tx.BaseTransaction;
import org.apache.cayenne.tx.Transaction;
import org.apache.cayenne.tx.TransactionDescriptor;
import org.apache.cayenne.tx.TransactionFactory;
import org.apache.cayenne.tx.TransactionListener;
import org.apache.cayenne.tx.TransactionManager;
import org.apache.cayenne.tx.TransactionalOperation;

import javax.sql.DataSource;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * Object representing Cayenne stack. Serves as an entry point to Cayenne for user applications and a factory of
 * ObjectContexts. It is the root {@link DataChannel} of the contexts it creates, holding the compiled mapping and
 * routing the queries and commits to the Databases. The services it is assembled from are provided by a built-in
 * dependency injection (DI) container that can be customized with modules. To create CayenneRuntime use builder
 * available with one of the {@link #of()} methods:
 * <pre>
 * {@code
 * CayenneRuntime cayenneRuntime = CayenneRuntime.of()
 *         .addProject("cayenne-project.xml")
 *         .build();
 * }
 * </pre>
 *
 * @since 5.0
 */
public class CayenneRuntime implements DataChannel {

    private final Injector injector;

    private final TransactionManager transactionManager;
    private final TransactionFactory transactionFactory;
    private final RuntimeFlushActionFactory flushActionFactory;
    private final EventManager eventManager;
    private final QueryCache queryCache;
    private final ValueObjectTypeRegistry valueObjectTypeRegistry;
    private final DataRowStore sharedSnapshotCache;
    private final LifecycleEventsManager lifecycleEventsManager;

    private final MappingCompiler mappingCompiler;
    private volatile CompiledMapping mapping;
    private final boolean validatingObjectsOnCommit;

    // these collections are final, but contents are changeable via the runtime API
    private final List<DataChannelQueryFilter> queryFilters;
    private final List<DataChannelSyncFilter> syncFilters;
    private final Map<String, DatabaseSlot> databases;
    private final Map<String, String> databaseNamesByDataMapName;
    private volatile String defaultDatabaseName;

    private volatile boolean stopped;

    /**
     * Creates a runtime with no mapping and no Databases, taking its services from the injector. The mapping is
     * compiled with {@link #recompile(Collection)}, and the Databases are added with
     * {@link #addDatabase(String, Supplier, Collection)}. Normally the runtime is created by
     * {@link CayenneRuntimeBuilder}, that does both.
     *
     * @param sharedCacheEnabled        whether the contexts of the runtime share a snapshot cache
     * @param validatingObjectsOnCommit whether the contexts of the runtime validate objects before commit
     * @since 6.0
     */
    protected CayenneRuntime(Injector injector, boolean sharedCacheEnabled, boolean validatingObjectsOnCommit) {

        this.injector = Objects.requireNonNull(injector);

        this.transactionManager = injector.getInstance(TransactionManager.class);
        this.transactionFactory = injector.getInstance(TransactionFactory.class);
        this.flushActionFactory = injector.getInstance(RuntimeFlushActionFactory.class);
        this.eventManager = injector.getInstance(EventManager.class);
        this.queryCache = new NestedQueryCache(injector.getInstance(QueryCache.class));
        this.valueObjectTypeRegistry = injector.getInstance(ValueObjectTypeRegistry.class);
        this.sharedSnapshotCache = sharedCacheEnabled
                ? injector.getInstance(DataRowStoreFactory.class).createDataRowStore()
                : null;
        this.lifecycleEventsManager = new LifecycleEventsManager();

        this.mappingCompiler = injector.getInstance(MappingCompiler.class);
        this.mapping = mappingCompiler.compile(List.of());
        this.validatingObjectsOnCommit = validatingObjectsOnCommit;

        this.queryFilters = new CopyOnWriteArrayList<>();
        this.syncFilters = new CopyOnWriteArrayList<>();
        this.databaseNamesByDataMapName = new ConcurrentHashMap<>();
        this.databases = new ConcurrentHashMap<>();
    }

    /**
     * Creates a builder of CayenneRuntime.
     *
     * @return a builder of CayenneRuntime.
     * @since 5.0
     */
    public static CayenneRuntimeBuilder of() {
        return new CayenneRuntimeBuilder();
    }

    /**
     * Returns a new ObjectContext instance rooted in this runtime.
     *
     * @since 4.0
     */
    public ObjectContext newContext() {
        return injector.getInstance(ObjectContextFactory.class).createContext(this);
    }

    /**
     * Returns a new ObjectContext nested in the specified parent context. The nested context selects and commits its
     * objects via the parent.
     *
     * @since 5.0
     */
    public ObjectContext newContext(ObjectContext parentContext) {
        return injector.getInstance(ObjectContextFactory.class).createContext(parentContext);
    }

    /**
     * Runs provided operation wrapped in a single transaction. Transaction
     * handling delegated to the internal {@link TransactionManager}. Nested
     * calls to 'performInTransaction' are safe and attached to the same
     * in-progress transaction. TransactionalOperation can be some arbitrary
     * user code, which most often than not will consist of multiple Cayenne
     * operations.
     *
     * @since 4.0
     */
    public <T> T performInTransaction(TransactionalOperation<T> op) {
        return transactionManager.performInTransaction(op);
    }

    /**
     * Runs provided operation wrapped in a single transaction. Transaction
     * handling delegated to the internal {@link TransactionManager}. Nested
     * calls to 'performInTransaction' are safe and attached to the same
     * in-progress transaction. TransactionalOperation can be some arbitrary
     * user code, which most often than not will consist of multiple Cayenne
     * operations.
     *
     * @since 4.0
     */
    public <T> T performInTransaction(TransactionalOperation<T> op, TransactionListener callback) {
        return transactionManager.performInTransaction(op, callback);
    }

    /**
     * Runs provided operation wrapped in a single transaction. Transaction
     * handling delegated to the internal {@link TransactionManager}. Nested
     * calls to 'performInTransaction' are safe and attached to the same
     * in-progress transaction. TransactionalOperation can be some arbitrary
     * user code, which most often than not will consist of multiple Cayenne
     * operations.
     *
     * @param op         an operation to perform within the transaction.
     * @param descriptor describes additional transaction parameters
     * @param <T>        result type
     * @return a value returned by the "op" operation.
     * @since 4.2
     */
    public <T> T performInTransaction(TransactionalOperation<T> op, TransactionDescriptor descriptor) {
        return transactionManager.performInTransaction(op, descriptor);
    }

    /**
     * Runs provided operation wrapped in a single transaction. Transaction
     * handling delegated to the internal {@link TransactionManager}. Nested
     * calls to 'performInTransaction' are safe and attached to the same
     * in-progress transaction. TransactionalOperation can be some arbitrary
     * user code, which most often than not will consist of multiple Cayenne
     * operations.
     *
     * @param op         an operation to perform within the transaction.
     * @param callback   a callback to notify as transaction progresses through stages.
     * @param descriptor describes additional transaction parameters
     * @param <T>        returned value type
     * @return a value returned by the "op" operation.
     * @since 4.2
     */
    public <T> T performInTransaction(
            TransactionalOperation<T> op,
            TransactionListener callback,
            TransactionDescriptor descriptor) {
        return transactionManager.performInTransaction(op, callback, descriptor);
    }

    /**
     * Returns this runtime as a DataDomain.
     *
     * @deprecated the runtime is the DataDomain now; call the former DataDomain methods on the runtime directly
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public DataDomain getDataDomain() {
        return (DataDomain) this;
    }

    /**
     * Returns the DataSource of the default Database. If there's no default Database, an exception is thrown.
     *
     * @since 4.0
     */
    public DataSource getDataSource() {
        String name = this.defaultDatabaseName;
        if (name == null) {
            if (databases.isEmpty()) {
                throw new IllegalStateException("No DataSources configured");
            } else {
                throw new IllegalArgumentException("No default DataSource configured. "
                        + "You can get explicitly named DataSource by using 'getDataSource(String)'");
            }
        }

        return getDataSource(name);
    }

    /**
     * Provides access to the JDBC DataSource of a given Database. A null argument returns the DataSource of the
     * default Database.
     * <p>
     * Normally Cayenne applications don't need to access DataSource or any other JDBC code directly, however in some
     * unusual conditions it may be needed, and this method provides a shortcut to raw JDBC.
     */
    public DataSource getDataSource(String databaseName) {

        if (databaseName == null) {
            return getDataSource();
        }

        // getting the Database initializes it (detection, schema update), so that the raw JDBC callers see the same
        // DB state as the Cayenne queries
        Database database = getDatabase(databaseName);
        if (database == null) {
            throw new IllegalArgumentException("Unknown Database name: " + databaseName);
        }

        return database.getDataSource();
    }

    /**
     * Returns DI injector used by this runtime.
     */
    public Injector getInjector() {
        return injector;
    }

    /**
     * Shuts down the runtime and its DI injector, giving all services that need to release some resources a chance
     * to do that. The runtime can no longer be used to access the database after that.
     */
    // the following annotation is for environments that manage CayenneRuntimes
    // within another DI registry (e.g. unit tests)
    @BeforeScopeEnd
    public void shutdown() {
        if (!stopped) {
            stopped = true;

            if (sharedSnapshotCache != null) {
                sharedSnapshotCache.shutdown();
            }

            injector.shutdown();
        }
    }

    /**
     * Throws DomainStoppedException if the runtime was previously shut down.
     *
     * @since 6.0
     */
    protected void checkStopped() throws DomainStoppedException {
        if (stopped) {
            throw new DomainStoppedException("Runtime was shutdown and can no longer be used to access the database");
        }
    }

    /**
     * Returns EventManager used by this runtime.
     *
     * @since 6.0
     */
    @Override
    public EventManager getEventManager() {
        return eventManager;
    }

    /**
     * Returns <code>true</code> if the contexts produced by this runtime are using a shared DataRowStore. Returns
     * <code>false</code> if each DataContext would work with its own DataRowStore. Note that this setting can be
     * overwritten per DataContext.
     *
     * @since 6.0
     */
    public boolean isSharedCacheEnabled() {
        return sharedSnapshotCache != null;
    }

    /**
     * Returns whether the contexts of this runtime validate objects before commit by default.
     *
     * @since 6.0
     */
    public boolean isValidatingObjectsOnCommit() {
        return validatingObjectsOnCommit;
    }

    /**
     * Returns the snapshots cache shared by the DataContexts of this runtime, or null if the runtime runs with
     * per-DataContext caches.
     *
     * @since 6.0
     */
    public DataRowStore getSharedSnapshotCache() {
        return sharedSnapshotCache;
    }

    /**
     * Returns the shared {@link QueryCache} of this runtime.
     *
     * @since 6.0
     */
    public QueryCache getQueryCache() {
        return queryCache;
    }

    /**
     * Returns the compiled mapping of this runtime. The mapping is replaced as a whole by {@link #recompile}.
     *
     * @since 6.0
     */
    @Override
    public CompiledMapping getMapping() {
        return mapping;
    }

    /**
     * Compiles the DataMaps into the mapping of the runtime, replacing the current one. A new runtime starts with an
     * empty mapping. The runtime does not keep the authored DataMaps, so the code that changes the authored model of a
     * running runtime, which the runtime does not notice otherwise, keeps its own maps and passes them here. Contexts
     * and Databases see the new mapping on their next access to it. The maps that are no longer in the mapping are no
     * longer routed to a Database.
     *
     * @since 6.0
     */
    public void recompile(Collection<DataMap> dataMaps) {
        CompiledMapping compiled = mappingCompiler.compile(dataMaps);
        this.mapping = compiled;
        databaseNamesByDataMapName.keySet().removeIf(name -> compiled.schema().map(name) == null);
    }

    /**
     * @since 6.0
     */
    @Override
    public LifecycleEventsManager getLifecycleEventsManager() {
        return lifecycleEventsManager;
    }

    /**
     * Returns the names of the Databases of this runtime. Unlike the methods returning the Databases, it doesn't
     * connect to the databases.
     *
     * @since 6.0
     */
    public Set<String> getDatabaseNames() {
        return Collections.unmodifiableSet(databases.keySet());
    }

    /**
     * Returns the Database with the given name, or null if there is no such Database. A Database is created on the
     * first access to it, that connects to the DB to detect its type, and possibly updates its schema.
     *
     * @since 6.0
     */
    public Database getDatabase(String name) {
        DatabaseSlot slot = databases.get(name);
        return slot != null ? slot.get() : null;
    }

    /**
     * @deprecated DataNode is merged into {@link Database}; use {@link #getDatabase(String)}
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public Database getDataNode(String nodeName) {
        return getDatabase(nodeName);
    }

    /**
     * @deprecated DataNode is merged into {@link Database}; use {@link #getDatabaseNames()} and
     * {@link #getDatabase(String)}. Unlike {@link #getDatabaseNames()}, this method connects to every database.
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public Collection<Database> getDataNodes() {
        return databases.keySet().stream().map(this::getDatabase).toList();
    }

    /**
     * @deprecated DataNode is merged into {@link Database}; use {@link #getDefaultDatabase()}
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public Database getDefaultNode() {
        return getDefaultDatabase();
    }

    /**
     * Adds a Database, routing the queries of the named DataMaps to it.
     *
     * @since 6.0
     */
    public void addDatabase(Database database, Collection<String> mapNames) {
        addDatabase(database.getName(), () -> database, mapNames);
    }

    /**
     * Adds a Database that is created by the supplier on the first access to it, routing the queries of the named
     * DataMaps to it. The supplier is not called again once it returns a Database, but is called again on the next
     * access if it throws.
     *
     * @since 6.0
     */
    public void addDatabase(String name, Supplier<Database> database, Collection<String> mapNames) {
        Objects.requireNonNull(name, "Null Database name");
        databases.put(name, new DatabaseSlot(name, database));

        for (String mapName : mapNames) {
            databaseNamesByDataMapName.put(mapName, name);
        }
    }

    /**
     * Removes a Database. The maps previously routed to this Database are not routed to any Database. If it is the
     * default Database, the runtime is left without one.
     *
     * @since 6.0
     */
    public void removeDatabase(String name) {
        if (databases.remove(name) != null) {
            databaseNamesByDataMapName.values().removeIf(name::equals);
            if (name.equals(defaultDatabaseName)) {
                defaultDatabaseName = null;
            }
        }
    }

    /**
     * Returns the name of an optional Database that is used for DataMaps that are not linked to a Database explicitly.
     *
     * @since 6.0
     */
    public String getDefaultDatabaseName() {
        return defaultDatabaseName;
    }

    /**
     * Returns an optional Database that is used for DataMaps that are not linked to a Database explicitly, or null if
     * there's none.
     *
     * @since 6.0
     */
    public Database getDefaultDatabase() {
        String name = this.defaultDatabaseName;
        return name != null ? getDatabase(name) : null;
    }

    /**
     * Sets the name of an optional Database that is used for DataMaps that are not linked to a Database explicitly. A
     * null name unsets the default Database.
     *
     * @since 6.0
     */
    public void setDefaultDatabaseName(String name) {
        if (name != null && !databases.containsKey(name)) {
            throw new IllegalArgumentException("Unknown Database name: " + name);
        }
        this.defaultDatabaseName = name;
    }

    /**
     * Returns the Database that should handle a resolved query: the Database of its DataMap (see
     * {@link #lookupDatabase(CompiledDataMap)}), or, for a raw SQL statement without a root, the Database it names, or
     * else the default Database. Fails if the named Database does not exist, or if there is no default Database to
     * fall back on.
     *
     * @since 6.0
     */
    public Database lookupDatabase(ResolvedQuery query) {
        CompiledDataMap map = query.dataMap();
        if (map != null) {
            return lookupDatabase(map);
        }

        // a raw SQL statement without a root is routed by its Database name, or to the default Database
        String name = query.databaseName();
        if (name != null) {
            Database database = getDatabase(name);
            if (database == null) {
                throw new CayenneRuntimeException("No Database exists for name %s", name);
            }
            return database;
        }

        Database database = getDefaultDatabase();
        if (database == null) {
            throw new CayenneRuntimeException("No default Database exists.");
        }
        return database;
    }

    /**
     * Returns a Database that should handle queries for all entities in a DataMap: the Database the map was added
     * with, or the default Database for a map not linked to any Database.
     *
     * @since 6.0
     */
    public Database lookupDatabase(CompiledDataMap map) {
        return lookupDatabase(map.name());
    }

    /**
     * Returns a Database that should handle queries for all entities in the named DataMap.
     *
     * @since 6.0
     */
    public Database lookupDatabase(String mapName) {
        String name = databaseNamesByDataMapName.get(mapName);
        if (name == null) {
            name = this.defaultDatabaseName;
            if (name == null) {
                throw new CayenneRuntimeException("No Database configured for DataMap '%s'"
                        + " and no default Database set", mapName);
            }
            databaseNamesByDataMapName.put(mapName, name);
        }

        Database database = getDatabase(name);
        if (database == null) {
            throw new CayenneRuntimeException("No Database exists for name %s", name);
        }
        return database;
    }

    /**
     * Returns an unmodifiable list of query filters registered with this runtime.
     * <p>
     * Filter ordering note: filters are applied in reverse order of their occurrence in the filter list. I.e. the last
     * filter in the list called first in the chain.
     *
     * @since 6.0
     */
    public List<DataChannelQueryFilter> getQueryFilters() {
        return Collections.unmodifiableList(queryFilters);
    }

    /**
     * Returns an unmodifiable list of sync filters registered with this runtime.
     * <p>
     * Filter ordering note: filters are applied in reverse order of their occurrence in the filter list. I.e. the last
     * filter in the list called first in the chain.
     *
     * @since 6.0
     */
    public List<DataChannelSyncFilter> getSyncFilters() {
        return Collections.unmodifiableList(syncFilters);
    }

    /**
     * Adds a new query filter, initializing it with the lifecycle event manager of the runtime.
     *
     * @since 6.0
     */
    public void addQueryFilter(DataChannelQueryFilter filter) {
        // init once, if the filter is already in the sync filters list
        if (!syncFilters.contains(filter)) {
            filter.init(lifecycleEventsManager);
        }
        queryFilters.add(filter);
    }

    /**
     * Adds a new sync filter, initializing it with the lifecycle event manager of the runtime.
     *
     * @since 6.0
     */
    public void addSyncFilter(DataChannelSyncFilter filter) {
        // init once, if the filter is already in the query filters list
        if (!queryFilters.contains(filter)) {
            filter.init(lifecycleEventsManager);
        }
        syncFilters.add(filter);
    }

    /**
     * Removes a query filter from the filter chain.
     *
     * @since 6.0
     */
    public void removeQueryFilter(DataChannelQueryFilter filter) {
        queryFilters.remove(filter);
    }

    /**
     * Removes a sync filter from the filter chain.
     *
     * @since 6.0
     */
    public void removeSyncFilter(DataChannelSyncFilter filter) {
        syncFilters.remove(filter);
    }

    /**
     * Returns null, as the runtime is the root of the DataChannel stack.
     *
     * @since 6.0
     */
    @Override
    public DataChannel getParent() {
        return null;
    }

    /**
     * Runs a query, returning all of its results as a list of {@link QueryResult}s.
     *
     * @since 6.0
     */
    @Override
    public List<QueryResult> onQuery(QueryContext context) {
        checkStopped();
        return new QueryFilterChain().onQuery(context);
    }

    /**
     * Evicts snapshots of the given objects from the snapshot cache, notifying all contexts that share it.
     *
     * @since 6.0
     */
    @Override
    public void onInvalidate(ObjectContext originatingContext, Collection<ObjectId> objectIds) {
        checkStopped();

        if (objectIds.isEmpty()) {
            return;
        }

        if (!(originatingContext instanceof DataContext context)) {
            throw new IllegalArgumentException("CayenneRuntime can only work with DataContext. "
                    + "Unsupported context type: " + originatingContext);
        }

        // a context either shares the runtime snapshot cache, or has its own
        DataRowStore snapshotCache = sharedSnapshotCache != null
                ? sharedSnapshotCache
                : context.getObjectStore().getDataRowCache();

        if (snapshotCache != null) {
            snapshotCache.processSnapshotChanges(context.getObjectStore(), Collections.emptyMap(),
                    Collections.emptyList(), objectIds, Collections.emptyList());
        }
    }

    /**
     * Resolves an object from the snapshot cache, or from the database if the cache lookup fails.
     *
     * @since 6.0
     */
    @Override
    public Persistent onIdQuery(ObjectContext context, ObjectId id) {
        checkStopped();
        return new RuntimeIdQueryAction(this, context, id).execute();
    }

    /**
     * Resolves a relationship from the snapshot cache, or from the database if the cache lookup fails.
     *
     * @since 6.0
     */
    @Override
    public List<Persistent> onRelationshipQuery(ObjectContext context, ObjectId sourceId, String relationshipName) {
        checkStopped();
        return new RuntimeRelationshipAction(this, context, sourceId, relationshipName).execute();
    }

    /**
     * Only handles commit-type synchronization, ignoring any other type.
     *
     * @since 6.0
     */
    @Override
    public GraphDiff onSync(ObjectContext context, GraphDiff changes, int syncType) {
        checkStopped();
        return new SyncFilterChain().onSync(context, changes, syncType);
    }

    private List<QueryResult> onQueryNoFilters(QueryContext context) {
        // transaction note: we don't wrap this code in transaction to reduce transaction scope to just the DB
        // operation for better performance ... query action will start a transaction itself when and if needed
        return new RuntimeQueryAction(this, transactionManager, transactionFactory, valueObjectTypeRegistry, context)
                .execute();
    }

    private GraphDiff onSyncNoFilters(ObjectContext originatingContext, GraphDiff changes, int syncType) {
        return switch (syncType) {
            case DataChannel.ROLLBACK_CASCADE_SYNC -> onSyncRollback();
            // "cascade" and "no_cascade" are the same from the runtime perspective
            case DataChannel.FLUSH_NOCASCADE_SYNC, DataChannel.FLUSH_CASCADE_SYNC ->
                    onSyncFlush(originatingContext, changes);
            default -> throw new CayenneRuntimeException("Invalid synchronization type: %d", syncType);
        };
    }

    private GraphDiff onSyncRollback() {
        // if there is a transaction in progress, roll it back
        Transaction transaction = BaseTransaction.getThreadTransaction();
        if (transaction != null) {
            transaction.setRollbackOnly();
        }

        return new CompoundDiff();
    }

    private GraphDiff onSyncFlush(ObjectContext originatingContext, GraphDiff childChanges) {

        if (!(originatingContext instanceof DataContext context)) {
            throw new CayenneRuntimeException("No support for committing ObjectContexts that are not DataContexts yet. "
                    + "Unsupported context: %s", originatingContext);
        }

        RuntimeFlushAction action = flushActionFactory.createFlushAction(this);
        return action.flush(context, childChanges);
    }

    private final class QueryFilterChain implements DataChannelQueryFilterChain {

        private int idx;

        QueryFilterChain() {
            idx = queryFilters.size();
        }

        @Override
        public List<QueryResult> onQuery(QueryContext context) {
            return --idx >= 0
                    ? queryFilters.get(idx).onQuery(context, this)
                    : onQueryNoFilters(context);
        }
    }

    private final class SyncFilterChain implements DataChannelSyncFilterChain {

        private int idx;

        SyncFilterChain() {
            idx = syncFilters.size();
        }

        @Override
        public GraphDiff onSync(ObjectContext originatingContext, GraphDiff changes, int syncType) {
            return --idx >= 0
                    ? syncFilters.get(idx).onSync(originatingContext, changes, syncType, this)
                    : onSyncNoFilters(originatingContext, changes, syncType);
        }
    }

    // holds a Database created on the first access to it
    private static final class DatabaseSlot {

        private final String name;
        private final Supplier<Database> supplier;
        private volatile Database database;

        DatabaseSlot(String name, Supplier<Database> supplier) {
            this.name = name;
            this.supplier = supplier;
        }

        Database get() {
            Database database = this.database;
            if (database == null) {
                synchronized (this) {
                    database = this.database;
                    if (database == null) {
                        database = supplier.get();
                        if (!name.equals(database.getName())) {
                            throw new CayenneRuntimeException(
                                    "Database added as '%s' is named '%s'", name, database.getName());
                        }
                        this.database = database;
                    }
                }
            }
            return database;
        }
    }
}
