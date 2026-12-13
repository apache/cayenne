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
import org.apache.cayenne.access.DomainStoppedException;
import org.apache.cayenne.access.ObjectContextFactory;
import org.apache.cayenne.access.QueryContext;
import org.apache.cayenne.access.flush.RuntimeFlushAction;
import org.apache.cayenne.access.flush.RuntimeFlushActionFactory;
import org.apache.cayenne.access.lifecycle.LifecycleEventsManager;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.cache.NestedQueryCache;
import org.apache.cayenne.cache.QueryCache;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.event.EventManager;
import org.apache.cayenne.graph.CompoundDiff;
import org.apache.cayenne.graph.GraphDiff;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.tx.BaseTransaction;
import org.apache.cayenne.tx.Transaction;
import org.apache.cayenne.tx.TransactionDescriptor;
import org.apache.cayenne.tx.TransactionFactory;
import org.apache.cayenne.tx.TransactionListener;
import org.apache.cayenne.tx.TransactionManager;
import org.apache.cayenne.tx.TransactionalOperation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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

    private static final Logger LOGGER = LoggerFactory.getLogger(CayenneRuntime.class);

    private final Injector injector;
    protected final DataRowStore snapshotCache;
    protected final ObjectContextFactory contextFactory;

    private final TransactionManager transactionManager;
    private final TransactionFactory transactionFactory;
    private final RuntimeFlushActionFactory flushActionFactory;
    private final EventManager eventManager;
    private final QueryCache queryCache;
    private final ValueObjectTypeRegistry valueObjectTypeRegistry;
    private final LifecycleEventsManager lifecycleEventsManager;

    private final CompiledMapping mapping;

    private final Map<String, DatabaseHolder> databases;
    private final Map<String, String> databaseNamesByDataMapName;
    private final String defaultDatabaseName;

    // these collections are final, but contents are changeable via the runtime API
    protected final List<DataChannelQueryFilter> queryFilters;
    protected final List<DataChannelSyncFilter> syncFilters;

    private volatile boolean stopped;

    /**
     * Creates a runtime, taking its services from the injector. The mapping and the Databases of the runtime can not
     * be changed after it is created. Normally the runtime is created by {@link CayenneRuntimeBuilder}.
     *
     * @param databases                  the Databases of the runtime, each created on the first access to it
     * @param databaseNamesByDataMapName the names of the Databases that handle the queries of each DataMap
     * @param defaultDatabaseName        an optional name of the Database for the DataMaps not linked to any Database
     * @param snapshotCache              an optional snapshot cache shared by the contexts of the runtime. The runtime
     *                                   shuts it down on {@link #shutdown()}
     * @param contextFactory             creates the contexts of the runtime
     * @since 6.0
     */
    protected CayenneRuntime(
            Injector injector,
            CompiledMapping mapping,
            List<DatabaseHolder> databases,
            Map<String, String> databaseNamesByDataMapName,
            String defaultDatabaseName,
            DataRowStore snapshotCache,
            ObjectContextFactory contextFactory) {

        this.injector = Objects.requireNonNull(injector);
        this.snapshotCache = snapshotCache;
        this.contextFactory = Objects.requireNonNull(contextFactory);
        this.mapping = Objects.requireNonNull(mapping);

        this.transactionManager = injector.getInstance(TransactionManager.class);
        this.transactionFactory = injector.getInstance(TransactionFactory.class);
        this.flushActionFactory = injector.getInstance(RuntimeFlushActionFactory.class);
        this.eventManager = injector.getInstance(EventManager.class);
        this.queryCache = new NestedQueryCache(injector.getInstance(QueryCache.class));
        this.valueObjectTypeRegistry = injector.getInstance(ValueObjectTypeRegistry.class);
        this.lifecycleEventsManager = new LifecycleEventsManager();

        this.databases = new HashMap<>();
        databases.forEach(holder -> this.databases.put(holder.name, holder));
        if (defaultDatabaseName != null && !this.databases.containsKey(defaultDatabaseName)) {
            throw new IllegalArgumentException("Unknown default Database name: " + defaultDatabaseName);
        }

        this.databaseNamesByDataMapName = databaseNamesByDataMapName;
        this.defaultDatabaseName = defaultDatabaseName;

        this.queryFilters = new CopyOnWriteArrayList<>();
        this.syncFilters = new CopyOnWriteArrayList<>();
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
        return contextFactory.createContext(this);
    }

    /**
     * Returns a new ObjectContext nested in the specified parent context. The nested context selects and commits its
     * objects via the parent.
     *
     * @since 5.0
     */
    public ObjectContext newContext(ObjectContext parentContext) {
        return contextFactory.createContext(parentContext);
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
     * @deprecated use {@link #getDefaultDatabase()} and get the DataSource from the Database
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public DataSource getDataSource() {
        Database database = getDefaultDatabase();
        if (database == null) {
            if (databases.isEmpty()) {
                throw new IllegalStateException("No DataSources configured");
            } else {
                throw new IllegalArgumentException("No default DataSource configured. "
                        + "You can get explicitly named DataSource by using 'getDatabase(String).getDataSource()'");
            }
        }

        return database.getDataSource();
    }

    /**
     * Provides access to the JDBC DataSource of a given Database. A null argument returns the DataSource of the
     * default Database.
     *
     * @deprecated use {@link #getDatabase(String)} and get the DataSource from the Database
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public DataSource getDataSource(String databaseName) {

        if (databaseName == null) {
            return getDataSource();
        }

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
    public void shutdown() {
        if (!stopped) {
            stopped = true;

            if (snapshotCache != null) {
                snapshotCache.shutdown();
            }

            databases.values().forEach(DatabaseHolder::shutdown);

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
     * Returns the shared {@link QueryCache} of this runtime.
     *
     * @since 6.0
     */
    public QueryCache getQueryCache() {
        return queryCache;
    }

    /**
     * Returns the compiled mapping of this runtime.
     *
     * @since 6.0
     */
    @Override
    public CompiledMapping getMapping() {
        return mapping;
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
        DatabaseHolder holder = databases.get(name);
        return holder != null ? holder.getOrCreate() : null;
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
     * Returns the Database that handles the queries of the named DataMap: the Database the map is linked to, or the
     * default Database for a map not linked to any Database. Returns null if there is no such Database.
     *
     * @since 6.0
     */
    public Database getDatabaseForDataMap(String mapName) {
        String name = databaseNamesByDataMapName.getOrDefault(mapName, defaultDatabaseName);
        return name != null ? getDatabase(name) : null;
    }

    /**
     * Adds a new query filter, initializing it with the lifecycle event manager of the runtime. The filters are
     * called in the reverse order of addition, i.e. the last added filter is called first.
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
     * Adds a new sync filter, initializing it with the lifecycle event manager of the runtime. The filters are
     * called in the reverse order of addition, i.e. the last added filter is called first.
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

        // the context's own cache, or the cache it shares with the other contexts
        DataRowStore cache = context.getObjectStore().getDataRowCache();

        if (cache != null) {
            cache.processSnapshotChanges(context.getObjectStore(), Collections.emptyMap(),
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

    /**
     * Holds a named Database of the runtime, that is created on the first access to it, as the creation connects to
     * the DB. Normally created by {@link CayenneRuntimeBuilder}.
     *
     * @since 6.0
     */
    public static final class DatabaseHolder {

        private final String name;
        private final Supplier<Database> supplier;
        private final DataSource ownedDataSource;
        private volatile Database database;

        /**
         * @param supplier        creates the Database on the first access to it. Called again on the next access if
         *                        it throws
         * @param ownedDataSource an optional DataSource that was created for this Database (as opposed to the one
         *                        provided by the caller). It is closed on the runtime shutdown, if it is
         *                        {@link AutoCloseable} (e.g. a connection pool)
         */
        public DatabaseHolder(String name, Supplier<Database> supplier, DataSource ownedDataSource) {
            this.name = Objects.requireNonNull(name);
            this.supplier = Objects.requireNonNull(supplier);
            this.ownedDataSource = ownedDataSource;
        }

        /**
         * Returns the Database, creating it on the first call.
         */
        public Database getOrCreate() {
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

        private void shutdown() {
            if (ownedDataSource instanceof AutoCloseable closeable) {
                try {
                    closeable.close();
                } catch (Exception e) {
                    LOGGER.warn("Error closing the DataSource of Database '{}'", name, e);
                }
            }
        }
    }
}
