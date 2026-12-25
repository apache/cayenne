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

import org.apache.cayenne.db.Database;
import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.DataRow;
import org.apache.cayenne.EmbeddableObject;
import org.apache.cayenne.ObjectContext;
import org.apache.cayenne.Persistent;
import org.apache.cayenne.QueryResult;
import org.apache.cayenne.ResultIterator;
import org.apache.cayenne.SelectResult;
import org.apache.cayenne.access.lifecycle.LifecycleEventManager;
import org.apache.cayenne.access.types.ValueObjectTypes;
import org.apache.cayenne.cache.QueryCache;
import org.apache.cayenne.cache.QueryCacheEntryFactory;
import org.apache.cayenne.exp.path.CayennePath;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledEmbeddable;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.query.EmbeddableResultSegment;
import org.apache.cayenne.query.EntityResultSegment;
import org.apache.cayenne.query.PrefetchTreeNode;
import org.apache.cayenne.query.QueryCacheStrategy;
import org.apache.cayenne.query.ResultSegment;
import org.apache.cayenne.query.ResultSegments;
import org.apache.cayenne.query.ScalarResultSegment;
import org.apache.cayenne.query.resolved.ResolvedDelete;
import org.apache.cayenne.query.resolved.ResolvedQuery;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.apache.cayenne.reflect.DefaultConstructor;
import org.apache.cayenne.tx.BaseTransaction;
import org.apache.cayenne.tx.ReadOnlyTransaction;
import org.apache.cayenne.tx.Transaction;
import org.apache.cayenne.tx.TransactionFactory;
import org.apache.cayenne.tx.TransactionManager;
import org.apache.cayenne.util.IdValues;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Performs query routing and execution. Routes the query into {@link StatementContext}s of the
 * {@link QueryContext}, executes them on their nodes, and assembles the response from their results, converting
 * rows to objects.
 * <p>
 * An internal action of {@link CayenneRuntime}, not intended to be used by the applications directly.
 *
 * @since 1.2
 */
public class RuntimeQueryAction {

    private static final Logger LOGGER = LoggerFactory.getLogger(RuntimeQueryAction.class);

    private static final boolean DONE = true;

    private final QueryContext execContext;
    private final DataContext context;
    private final CayenneRuntime runtime;
    private final TransactionManager transactionManager;
    private final TransactionFactory transactionFactory;
    private final ValueObjectTypes valueObjectTypes;
    private final ResolvedQuery resolved;

    private List<QueryResult> response;
    private Map<CayennePath, List<?>> prefetchResultsByPath;
    private ObjectDeleteAction deleteAction;

    // True when using a caching strategy (shared or local cache), indicating lists are immutable and need copying
    private boolean cachedResult;
    // True when results were found in the shared cache (cache hit), false when fetched from the database (cache miss
    // or explicit refresh)
    private boolean cacheHit;

    public RuntimeQueryAction(
            CayenneRuntime runtime,
            TransactionManager transactionManager,
            TransactionFactory transactionFactory,
            ValueObjectTypes valueObjectTypes,
            QueryContext execContext) {
        ObjectContext context = execContext.getContext();
        if (context != null && !(context instanceof DataContext)) {
            throw new IllegalArgumentException("CayenneRuntime can only work with DataContext. "
                    + "Unsupported context type: " + context);
        }

        this.execContext = execContext;
        this.runtime = runtime;
        this.transactionManager = transactionManager;
        this.transactionFactory = transactionFactory;
        this.valueObjectTypes = valueObjectTypes;
        this.resolved = execContext.getResolvedQuery();
        this.context = (DataContext) context;
    }

    public List<QueryResult> execute() {

        // run chain...
        if (interceptIteratedQuery() != DONE) {
            if (interceptSharedCache() != DONE) {
                runQueryInTransaction();
            }
        }

        // process results
        convertToObjectsIfNeeded();
        updateDeletedObjectsIfNeeded();

        return response;
    }

    private boolean interceptIteratedQuery() {
        if (execContext.isIteratedResult()) {
            validateIteratedQuery();
            performIteratedQuery();
            return DONE;
        }
        return !DONE;
    }

    private void validateIteratedQuery() {
        if (resolved instanceof ResolvedDelete) {
            throw new CayenneRuntimeException("Delete is not supported with iterator");
        }
        if (resolved.pageSize() > 0) {
            throw new CayenneRuntimeException("Pagination is not supported with iterator");
        }
        if (resolved.prefetchTree() != null) {
            for (PrefetchTreeNode prefetchTreeNode : resolved.prefetchTree().getChildren()) {
                if (prefetchTreeNode.isDisjointPrefetch()) {
                    throw new CayenneRuntimeException("\"Disjoint\" semantic doesn't work with iterator. Use \"Joint\" instead");
                }
                if (prefetchTreeNode.isDisjointByIdPrefetch()) {
                    LOGGER.warn("A separate select query will be created for each iterated item");
                }
            }
        }
    }

    private void performIteratedQuery() {

        // The transaction is owned by the caller, and is not aligned with the iterator scope
        if (BaseTransaction.getThreadTransaction() != null) {
            runQuery();
            firstIteratorIndex();
        }

        // The transaction will be owned by the iterator, and will outlive the query action
        else {
            Transaction tx = transactionFactory.createTransaction();
            BaseTransaction.bindThreadTransaction(tx);
            try {
                // the transaction is unbound from the thread below, so nothing but the iterator will ever use its
                // connection
                execContext.setExclusiveConnection(true);
                runQuery();
                int index = firstIteratorIndex();
                ResultIterator<?> it = (ResultIterator<?>) response.get(index);
                response.set(index, new TransactionResultIteratorDecorator<>(it, tx));
            } catch (Throwable th) {
                // No iterator will be returned to the caller, so nothing will ever commit this transaction. Mark it
                // for rollback below, so that its connections are not leaked. Note that a Database marks the
                // transaction on its own, but a failure may as well originate outside the node.
                tx.setRollbackOnly();
                throw th;
            } finally {
                BaseTransaction.bindThreadTransaction(null);
                if (tx.isRollbackOnly()) {
                    try {
                        tx.rollback();
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }

    private int firstIteratorIndex() {
        for (int i = 0; i < response.size(); i++) {
            if (response.get(i) instanceof ResultIterator) {
                return i;
            }
        }
        throw new CayenneRuntimeException("Iterator response expected");
    }

    /*
     * Wraps execution in shared cache checks
     */
    private boolean interceptSharedCache() {

        String cacheKey = resolved.cacheKey(valueObjectTypes);
        if (cacheKey == null) {
            return !DONE;
        }

        boolean cache = QueryCacheStrategy.SHARED_CACHE == resolved.cacheStrategy();
        boolean cacheOrCacheRefresh = cache || QueryCacheStrategy.SHARED_CACHE_REFRESH == resolved.cacheStrategy();

        if (!cacheOrCacheRefresh) {
            return !DONE;
        }

        QueryCache queryCache = runtime.getQueryCache();
        QueryCacheEntryFactory factory = getCacheObjectFactory();

        if (cache) {
            List<?> cachedResults = queryCache.get(cacheKey, resolved.cacheGroup(), factory);

            // response may already be initialized by the factory above ...
            // it is null if there was a preexisting cache entry
            cacheHit = (response == null);

            // the cache may hold no list at all if the query produced no select result
            response = new ArrayList<>(1);
            if (cachedResults != null) {
                response.add(new SelectResult<>(cachedResults));
            }

            // Mark as cached result - lists need copying whether hit or miss
            cachedResult = true;

            if (cachedResults instanceof ListWithPrefetches listWithPrefetches) {
                this.prefetchResultsByPath = listWithPrefetches.getPrefetchResultsByPath();
            }
        } else {
            // on cache-refresh request, fetch without blocking and fill the cache
            queryCache.put(cacheKey, resolved.cacheGroup(), factory.createObject());
            cachedResult = true; // Still a cached path, lists need copying
            cacheHit = false; // Not a cache hit, we're refreshing
        }

        return DONE;
    }

    private QueryCacheEntryFactory getCacheObjectFactory() {
        return () -> {
            runQueryInTransaction();

            List<?> list = QueryResults.firstList(response);
            if (list != null) {

                // make an immutable list to make sure callers don't mess it up
                list = Collections.unmodifiableList(list);

                // include prefetches in the cached result
                if (prefetchResultsByPath != null) {
                    list = new ListWithPrefetches(list, prefetchResultsByPath);
                }
            }

            return list;
        };
    }

    /*
     * Gets response from the underlying Databases.
     */
    void runQueryInTransaction() {
        // the factory is only used if there is no transaction in progress to join
        TransactionFactory factory = resolved.readOnly()
                ? descriptor -> new ReadOnlyTransaction()
                : transactionFactory;

        transactionManager.performInTransaction(() -> {
            runQuery();
            return null;
        }, factory);
    }

    // a query with a root is routed by its DataMap, and a raw SQL statement without a root by the Database name it
    // carries, or else to the default Database
    static Database database(CayenneRuntime runtime, ResolvedQuery query) {
        CompiledDataMap map = query.dataMap();
        if (map != null) {
            Database database = runtime.getDatabaseForDataMap(map.name());
            if (database == null) {
                throw new CayenneRuntimeException("No Database configured for DataMap '%s'"
                        + " and no default Database set", map.name());
            }
            return database;
        }

        String name = query.databaseName();
        if (name != null) {
            Database database = runtime.getDatabase(name);
            if (database == null) {
                throw new CayenneRuntimeException("No Database exists for name %s", name);
            }
            return database;
        }

        Database database = runtime.getDefaultDatabase();
        if (database == null) {
            throw new CayenneRuntimeException("No default Database exists.");
        }
        return database;
    }

    private void runQuery() {
        if (resolved instanceof ResolvedDelete delete) {
            // the statements of a delete depend on the results of each other, so they can't be routed upfront
            runDelete(delete);
        } else {
            runStatements();
        }
    }

    private void runDelete(ResolvedDelete delete) {
        this.deleteAction = new ObjectDeleteAction(runtime, delete, execContext.getOriginContext());
        this.response = List.of(deleteAction.execute());
    }

    private void runStatements() {
        // whether this is null or not will driver further decisions on how to process prefetched rows
        this.prefetchResultsByPath = resolved.prefetchTree() != null && !resolved.fetchingDataRows()
                ? new HashMap<>() : null;

        // the operation's own select, and the selects of its disjoint prefetches, if any
        CompiledMapping mapping = runtime.getMapping();
        execContext.addStatementContext(database(runtime, resolved), new StatementContext(resolved, mapping));
        if (resolved instanceof ResolvedSelect select) {
            for (ResolvedSelect prefetch : select.prefetches()) {
                execContext.addStatementContext(database(runtime, prefetch),
                        new StatementContext(prefetch, mapping));
            }
        }

        // run categorized queries
        execContext.getStatementContexts().forEach(Database::execute);

        // assemble the response in the order the statements were routed
        List<QueryResult> results = new ArrayList<>();
        for (List<StatementContext> nodeStatementContexts : execContext.getStatementContexts().values()) {
            for (StatementContext statementContext : nodeStatementContexts) {
                collectResults(statementContext, results);
            }
        }
        this.response = results;
    }

    // rows selected by a prefetch query are filed by their prefetch path instead of being added to the results, to be
    // joined to the main result during object conversion
    private void collectResults(StatementContext statementContext, List<QueryResult> results) {
        for (QueryResult result : statementContext.getResults()) {
            if (prefetchResultsByPath != null
                    && result instanceof SelectResult<?>(List<?> objects)
                    && statementContext.getResolvedQuery() instanceof ResolvedSelect prefetch
                    && prefetch.prefetchPath() != null) {
                prefetchResultsByPath.put(prefetch.prefetchPath(), objects);
            } else {
                results.add(result);
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void convertToObjectsIfNeeded() {
        // no context to register the objects with, or no objects requested, or a paginated result that is converted
        // later, page by page
        if (context == null || resolved.fetchingDataRows() || resolved.pageSize() > 0) {
            return;
        }

        ObjectConversionStrategy<?, ?> converter = getDefaultConverter();
        for (int i = 0; i < response.size(); i++) {
            switch (response.get(i)) {
                case SelectResult<?> select -> {
                    List<?> mainRows = select.objects(); // List<DataRow> or List<Object[]>
                    if (!mainRows.isEmpty()) {
                        List<?> result = converter.convert((List) mainRows);
                        if (result != mainRows) {
                            response.set(i, new SelectResult<>(result));
                        }
                    }
                }
                case ResultIterator<?> iterator -> response.set(i,
                        new ResultIteratorConverterDecorator(iterator, converter));
                default -> {
                }
            }
        }
    }

    // the objects are only changed after the delete succeeded, including the commit of its own transaction
    private void updateDeletedObjectsIfNeeded() {
        if (deleteAction != null) {
            deleteAction.updateObjects();
        }
    }

    private ObjectConversionStrategy<?, ?> getDefaultConverter() {
        ResultSegments rsMapping = resolved.resultSegments();
        if (rsMapping == null) {
            return new SingleObjectConversionStrategy();
        }

        if (rsMapping.array()) {
            return new MixedConversionStrategy();
        }

        return switch (rsMapping.segments().getFirst()) {
            case EntityResultSegment ignored -> new SingleObjectConversionStrategy();
            case EmbeddableResultSegment ignored -> new SingleEmbeddableConversionStrategy();
            case ScalarResultSegment ignored -> new SingleScalarConversionStrategy();
        };
    }

    /**
     * Returns a constructor of the class of an embeddable returned as a result column, which is created without an
     * owner.
     */
    @SuppressWarnings("unchecked")
    private static DefaultConstructor<? extends EmbeddableObject> embeddableConstructor(CompiledEmbeddable embeddable) {
        Class<? extends EmbeddableObject> embeddableClass =
                (Class<? extends EmbeddableObject>) embeddable.objectClass();
        if (embeddableClass == null) {
            throw new CayenneRuntimeException("Embeddable class is not bound: %s", embeddable.name());
        }
        return new DefaultConstructor<>(embeddableClass);
    }

    abstract static class ObjectConversionStrategy<T, R> {
        abstract List<? extends R> convert(List<T> mainRows);

        abstract R convert(T t);
    }

    private PrefetchProcessorNode toResultsTree(CompiledEntity entity, PrefetchTreeNode prefetchTree,
                                                List<DataRow> normalizedRows) {

        // take a shortcut when no prefetches exist...
        if (prefetchTree == null) {
            // When results come from cache (not a refresh operation), don't refresh objects 
            // to avoid clobbering newer in-memory state
            return new ObjectResolver(context, entity, !shouldSkipRefresh())
                    .rootResultNodeFromDataRows(normalizedRows);
        } else {
            // When results come from cache (not a refresh operation), wrap metadata to prevent refreshing objects
            return new HierarchicalObjectResolver(context, execContext.getQuery(), resolved.entity(),
                    !shouldSkipRefresh())
                    .rootResultNodeFromDataRows(prefetchTree, normalizedRows, prefetchResultsByPath);
        }
    }

    private boolean shouldSkipRefresh() {
        // Skip refresh only for cache hits to prevent stale cached data from clobbering newer in-memory state
        // For cache misses (including explicit refresh operations), cacheHit is false, so refresh happens normally
        // Prefetch relationships are resolved independently via connectToParents(), so this doesn't affect prefetch behavior
        return cacheHit;
    }

    private void performPostLoadCallbacks(PrefetchProcessorNode node, LifecycleEventManager postLoad) {

        if (node.hasChildren()) {
            for (PrefetchTreeNode child : node.getChildren()) {
                performPostLoadCallbacks((PrefetchProcessorNode) child, postLoad);
            }
        }

        List<Persistent> objects = node.getObjects();
        if (objects != null) {
            postLoad.onEvent(objects);
        }
    }

    class SingleObjectConversionStrategy extends ObjectConversionStrategy<DataRow, Persistent> {

        @Override
        public List<Persistent> convert(List<DataRow> mainRows) {

            PrefetchProcessorNode node = getPrefetchProcessorNode(mainRows);
            List<Persistent> objects = node.getObjects();

            // apply POST_LOAD callback
            LifecycleEventManager postLoad = runtime.getLifecycleEventsManager().postLoad();
            if (postLoad.hasListeners()) {
                performPostLoadCallbacks(node, postLoad);
            }
            return objects != null ? objects : new ArrayList<>(1);
        }

        @Override
        Persistent convert(DataRow dataRow) {
            PrefetchProcessorNode node = getPrefetchProcessorNode(Collections.singletonList(dataRow));
            return node.getObjects().getFirst();
        }

        private PrefetchProcessorNode getPrefetchProcessorNode(List<DataRow> mainRows) {
            PrefetchTreeNode prefetchTree = resolved.prefetchTree();

            ResultSegments rsMapping = resolved.resultSegments();
            EntityResultSegment resultSegment = null;
            if (rsMapping != null && !rsMapping.segments().isEmpty()) {
                resultSegment = (EntityResultSegment) rsMapping.segments().getFirst();
            }

            CompiledEntity entity = resultSegment == null
                    ? resolved.entity()
                    : resultSegment.entity();

            return toResultsTree(entity, prefetchTree, mainRows);
        }
    }

    static class SingleScalarConversionStrategy extends ObjectConversionStrategy<Object, Object> {

        @Override
        List<Object> convert(List<Object> mainRows) {
            // noop... scalars require no further processing
            return mainRows;
        }

        @Override
        Object convert(Object o) {
            // noop... scalars require no further processing
            return o;
        }
    }

    class SingleEmbeddableConversionStrategy extends ObjectConversionStrategy<DataRow, EmbeddableObject> {

        @Override
        List<EmbeddableObject> convert(List<DataRow> mainRows) {
            EmbeddableResultSegment resultSegment = (EmbeddableResultSegment) resolved.resultSegments().segments().getFirst();
            CompiledEmbeddable embeddable = resultSegment.embeddable();
            DefaultConstructor<? extends EmbeddableObject> constructor = embeddableConstructor(embeddable);
            List<EmbeddableObject> result = new ArrayList<>(mainRows.size());
            mainRows.forEach(dataRow -> {
                EmbeddableObject eo = constructor.newInstance();
                dataRow.forEach(eo::writePropertyDirectly);
                result.add(eo);
            });
            return result;
        }

        @Override
        EmbeddableObject convert(DataRow dataRow) {
            return convert(Collections.singletonList(dataRow)).getFirst();
        }
    }

    class MixedConversionStrategy extends ObjectConversionStrategy<Object[], Object[]> {

        @Override
        List<Object[]> convert(List<Object[]> mainRows) {
            if (mainRows.isEmpty()) {
                // just a sanity check, should not be a valid case
                return mainRows;
            }

            // do we have anything to convert to objects inside mainRows?
            boolean needConversion = needConversion();

            // create result list
            List<Object[]> result = createResultList(mainRows, needConversion);

            // no conversions needed for scalar positions;
            if (needConversion) {
                // reuse Object[]'s to fill them with resolved objects
                List<PrefetchProcessorNode> segmentNodes = doInPlaceConversion(result);

                // invoke callbacks now that all objects are resolved...
                LifecycleEventManager postLoad = runtime.getLifecycleEventsManager().postLoad();
                if (postLoad.hasListeners()) {
                    for (PrefetchProcessorNode node : segmentNodes) {
                        performPostLoadCallbacks(node, postLoad);
                    }
                }
            }

            // distinct filtering
            if (!(resolved instanceof ResolvedSelect select && select.suppressingDistinct())) {
                Set<Object> seen = HashSet.newHashSet(result.size());
                result.removeIf(objects -> !seen.add(IdValues.valueTupleKey(objects)));
            }

            return result;
        }

        @Override
        Object[] convert(Object[] objectsArray) {
            List<Object[]> objects = new ArrayList<>(1);
            objects.add(objectsArray);
            return convert(objects).getFirst();
        }

        private List<Object[]> createResultList(List<Object[]> mainRows, boolean needConversion) {
            if (!cachedResult) {
                // fast-path, we can reuse existing rows
                return mainRows;
            }

            if (!needConversion) {
                // no conversion needed, so can clone only top-level list
                return new ArrayList<>(mainRows);
            }

            // slowest path, deep copy everything
            List<Object[]> result = new ArrayList<>(mainRows.size());
            for (Object[] row : mainRows) {
                result.add(Arrays.copyOf(row, resolved.resultSegments().segments().size()));
            }
            return result;
        }

        protected PrefetchProcessorNode toResultsTree(CompiledEntity entity, PrefetchTreeNode prefetchTree,
                                                      List<Object[]> rows, int position) {

            List<DataRow> rowsColumn = new ArrayList<>(rows.size());
            for (Object[] row : rows) {
                rowsColumn.add((DataRow) row[position]);
            }

            if (prefetchTree != null) {
                PrefetchTreeNode prefetchTreeNode = null;
                for (PrefetchTreeNode prefetch : prefetchTree.getChildren()) {
                    if (entity.name().equals(prefetch.getEntityName())) {
                        if (prefetchTreeNode == null) {
                            prefetchTreeNode = new PrefetchTreeNode();
                        }
                        PrefetchTreeNode addPath = prefetchTreeNode.addPath(prefetch.getPath());
                        addPath.setSemantics(prefetch.getSemantics());
                        addPath.setPhantom(false);
                    }
                }
                prefetchTree = prefetchTreeNode;
            }

            if (prefetchTree == null) {
                return new ObjectResolver(context, entity, true)
                        .rootResultNodeFromDataRows(rowsColumn);
            } else {
                HierarchicalObjectResolver resolver
                        = new HierarchicalObjectResolver(context, execContext.getQuery(), entity, true, true);
                return resolver.rootResultNodeFromDataRows(prefetchTree, rowsColumn, prefetchResultsByPath);
            }
        }

        private List<PrefetchProcessorNode> doInPlaceConversion(List<Object[]> result) {
            List<ResultSegment> resultSetMapping = resolved.resultSegments().segments();
            int width = resultSetMapping.size();
            int height = result.size();
            List<PrefetchProcessorNode> segmentNodes = new ArrayList<>(width);
            for (int i = 0; i < width; i++) {
                ResultSegment mapping = resultSetMapping.get(i);
                if (mapping instanceof EntityResultSegment entitySegment) {
                    PrefetchProcessorNode nextResult = toResultsTree(entitySegment.entity(),
                            resolved.prefetchTree(), result, i);

                    segmentNodes.add(nextResult);

                    List<Persistent> objects = nextResult.getObjects();
                    for (int j = 0; j < height; j++) {
                        Object[] row = result.get(j);
                        row[i] = objects.get(j);
                    }
                } else if (mapping instanceof EmbeddableResultSegment resultSegment) {
                    CompiledEmbeddable embeddable = resultSegment.embeddable();
                    DefaultConstructor<? extends EmbeddableObject> constructor = embeddableConstructor(embeddable);
                    for (Object[] row : result) {
                        DataRow dataRow = (DataRow) row[i];
                        EmbeddableObject eo = constructor.newInstance();
                        dataRow.forEach(eo::writePropertyDirectly);
                        row[i] = eo;
                    }
                }
            }
            return segmentNodes;
        }

        private boolean needConversion() {
            for (ResultSegment mapping : resolved.resultSegments().segments()) {
                if (mapping instanceof EntityResultSegment
                        || mapping instanceof EmbeddableResultSegment) {
                    return true;
                }
            }
            return false;
        }
    }
}
