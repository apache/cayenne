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

package org.apache.cayenne.access.flush;

import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.ObjectId;
import org.apache.cayenne.access.DataContext;
import org.apache.cayenne.access.ObjectDiff;
import org.apache.cayenne.access.DataContextObjectStore;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.access.ObjectStoreGraphDiff;
import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.flush.operation.DbRowOp;
import org.apache.cayenne.access.flush.operation.DbRowOpMerger;
import org.apache.cayenne.access.flush.operation.DbRowOpPlanner;
import org.apache.cayenne.access.flush.operation.DbRowOpVisitor;
import org.apache.cayenne.access.flush.operation.DeleteDbRowOp;
import org.apache.cayenne.access.flush.operation.DeleteDbRowOpFactory;
import org.apache.cayenne.access.flush.operation.InsertDbRowOp;
import org.apache.cayenne.access.flush.operation.OpIdFactory;
import org.apache.cayenne.access.flush.operation.UpdateDbRowOp;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.graph.CompoundDiff;
import org.apache.cayenne.graph.GraphDiff;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.query.resolved.ResolvedBatch;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Default implementation of {@link RuntimeFlushAction}.
 *
 * @since 4.2
 */
public class DefaultRuntimeFlushAction implements RuntimeFlushAction {

    protected final CayenneRuntime runtime;
    protected final DbRowOpPlanner dbRowOpPlanner;
    protected final DeleteDbRowOpFactory deleteDbRowOpFactory;
    protected final ValueObjectTypeRegistry valueObjectTypeRegistry;

    protected DefaultRuntimeFlushAction(
            CayenneRuntime runtime,
            DbRowOpPlanner dbRowOpPlanner,
            DeleteDbRowOpFactory deleteDbRowOpFactory,
            ValueObjectTypeRegistry valueObjectTypeRegistry) {
        this.runtime = runtime;
        this.dbRowOpPlanner = dbRowOpPlanner;
        this.deleteDbRowOpFactory = deleteDbRowOpFactory;
        this.valueObjectTypeRegistry = valueObjectTypeRegistry;
    }

    @Override
    public GraphDiff flush(DataContext context, GraphDiff changes) {
        CompoundDiff afterCommitDiff = new CompoundDiff();
        if (changes == null) {
            return afterCommitDiff;
        }
        if(!(changes instanceof ObjectStoreGraphDiff objectStoreGraphDiff)) {
            throw new CayenneRuntimeException("Instance of ObjectStoreGraphDiff expected, got %s", changes.getClass());
        }

        DataContextObjectStore objectStore = context.getObjectStore();

        List<DbRowOp> dbRowOps = createDbRowOps(objectStore, objectStoreGraphDiff);
        updateObjectIds(dbRowOps);
        List<DbRowOp> deduplicatedOps = mergeSameObjectIds(dbRowOps);
        List<DbRowOp> filteredOps = filterOps(deduplicatedOps);
        List<DbRowOp> plannedOps = plan(filteredOps);
        List<ResolvedBatch> batches = createQueries(plannedOps);
        executeQueries(batches);
        createReplacementIds(objectStore, afterCommitDiff, plannedOps);
        // note: we are using here not filtered operations, but the original ones,
        // as we need them all for the postprocessing
        postprocess(context, objectStoreGraphDiff, afterCommitDiff, deduplicatedOps);

        return afterCommitDiff;
    }

    /**
     * Create ops based on incoming graph changes
     * @param objectStore originating object store
     * @param changes object graph diff
     * @return collection of {@link DbRowOp}
     */
    protected List<DbRowOp> createDbRowOps(DataContextObjectStore objectStore, ObjectStoreGraphDiff changes) {
        CompiledMapping mapping = runtime.getMapping();

        Map<ObjectId, ObjectDiff> changesByObjectId = changes.getChangesByObjectId();
        List<DbRowOp> ops = new ArrayList<>(changesByObjectId.size());
        Set<ArcTarget> processedArcs = new HashSet<>();

        DbRowOpFactory factory = new DbRowOpFactory(mapping, objectStore, processedArcs, deleteDbRowOpFactory);
        // ops.addAll() method is slower in this case as it will allocate new array for all values
        //noinspection UseBulkOperation
        changesByObjectId.forEach((obj, diff) -> factory.createRows(diff).forEach(ops::add));

        return ops;
    }

    /**
     * Fill in replacement IDs' data for given operations
     * @param dbRowOps collection of {@link DbRowOp}
     */
    protected void updateObjectIds(Collection<DbRowOp> dbRowOps) {
        DbRowOpVisitor<Void> permIdVisitor = new PermanentObjectIdVisitor(runtime, valueObjectTypeRegistry);
        dbRowOps.forEach(row -> row.accept(permIdVisitor));
    }

    /**
     * @param dbRowOps collection of {@link DbRowOp}
     * @return collection of ops with merged duplicates
     */
    protected List<DbRowOp> mergeSameObjectIds(List<DbRowOp> dbRowOps) {
        Map<ObjectId, DbRowOp> index = HashMap.newHashMap(dbRowOps.size());
        // new EffectiveOpId()
        dbRowOps.forEach(row -> index.merge(OpIdFactory.idForOperation(row.getChangeId()), row, new DbRowOpMerger()));
        // reuse list
        dbRowOps.clear();
        dbRowOps.addAll(index.values());
        return dbRowOps;
    }

    protected List<DbRowOp> filterOps(List<DbRowOp> dbRowOps) {
        List<DbRowOp> opsToRemove = null;
        for (DbRowOp row : dbRowOps) {
            // clear phantom update (this can be from insert/delete of arc with transient object)
            row.accept(PhantomDbRowOpCleaner.INSTANCE);
            // check for an empty update that we may need to filter out
            if (row.accept(EmptyRowChecker.INSTANCE)) {
                if (opsToRemove == null) {
                    opsToRemove = new ArrayList<>();
                }
                opsToRemove.add(row);
            }
        }

        if(opsToRemove != null && !opsToRemove.isEmpty()) {
            // make a duplicate, to keep original operations intact
            dbRowOps = new ArrayList<>(dbRowOps);
            dbRowOps.removeAll(opsToRemove);
        }

        return dbRowOps;
    }

    /**
     * Plans the operations to execute: orders them, and may replace some of them and add more.
     *
     * @param dbRowOps collection of {@link DbRowOp}
     * @return the operations to execute, in order
     * @see DbRowOpPlanner
     * @since 6.0
     */
    protected List<DbRowOp> plan(List<DbRowOp> dbRowOps) {
        return dbRowOpPlanner.plan(runtime.getMapping(), dbRowOps);
    }

    protected List<ResolvedBatch> createQueries(List<DbRowOp> dbRowOps) {
        QueryCreatorVisitor queryCreator = new QueryCreatorVisitor(dbRowOps.size());
        dbRowOps.forEach(row -> row.accept(queryCreator));
        return queryCreator.getQueryList();
    }

    protected void executeQueries(List<ResolvedBatch> batches) {
        CompiledMapping mapping = runtime.getMapping();
        Map<Database, List<StatementContext>> statementsByDatabase = new LinkedHashMap<>();
        for (ResolvedBatch batch : batches) {
            Database database = database(runtime, batch.dataMap());
            statementsByDatabase.computeIfAbsent(database, n -> new ArrayList<>())
                    .add(new StatementContext(batch, mapping));
        }

        statementsByDatabase.forEach(Database::execute);
    }

    /**
     * Set final {@link ObjectId} for persistent objects
     *
     * @param store object store
     * @param afterCommitDiff result graph diff
     * @param dbRowOps collection of {@link DbRowOp}
     */
    protected void createReplacementIds(DataContextObjectStore store, CompoundDiff afterCommitDiff, List<DbRowOp> dbRowOps) {
        ReplacementIdVisitor visitor = new ReplacementIdVisitor(store, runtime.getMapping(), afterCommitDiff);
        dbRowOps.forEach(row -> row.accept(visitor));
    }

    /**
     * Notify {@link DataContextObjectStore} and it's data row cache about actual changes we performed.
     *
     * @param context originating context
     * @param changes incoming diff
     * @param afterCommitDiff resulting diff
     * @param dbRowOps collection of {@link DbRowOp}
     */
    protected void postprocess(DataContext context, ObjectStoreGraphDiff changes, CompoundDiff afterCommitDiff, List<DbRowOp> dbRowOps) {
        DataContextObjectStore objectStore = context.getObjectStore();

        PostprocessVisitor postprocessor = new PostprocessVisitor(context);
        dbRowOps.forEach(row -> row.accept(postprocessor));

        IndirectDiffBuilder indirectDiffBuilder = new IndirectDiffBuilder(context.getMapping());
        indirectDiffBuilder.processChanges(changes);

        objectStore.getDataRowCache()
                .processSnapshotChanges(
                        objectStore,
                        postprocessor.getUpdatedSnapshots(),
                        postprocessor.getDeletedIds(),
                        Collections.emptyList(),
                        indirectDiffBuilder.getIndirectModifications()
                );
        objectStore.postprocessAfterCommit(afterCommitDiff);
    }

    protected static class PhantomDbRowOpCleaner implements DbRowOpVisitor<Void> {

        protected static final DbRowOpVisitor<Void> INSTANCE = new PhantomDbRowOpCleaner();

        @Override
        public Void visitUpdate(UpdateDbRowOp dbRow) {
            if(dbRow.getChangeId().isTemporary() && !dbRow.getChangeId().isReplacementIdAttached()) {
                dbRow.getValues().clear();
            }
            return null;
        }
    }

    protected static class EmptyRowChecker implements DbRowOpVisitor<Boolean> {

        protected static final EmptyRowChecker INSTANCE = new EmptyRowChecker();

        @Override
        public Boolean visitDelete(DeleteDbRowOp dbRow) {
            return false;
        }

        @Override
        public Boolean visitInsert(InsertDbRowOp dbRow) {
            return false;
        }

        @Override
        public Boolean visitUpdate(UpdateDbRowOp dbRow) {
            return dbRow.getValues().isEmpty();
        }
    }

    // the Database of the DataMap, that must exist for the commit to proceed
    static Database database(CayenneRuntime runtime, CompiledDataMap map) {
        Database database = runtime.getDatabaseForDataMap(map.name());
        if (database == null) {
            throw new CayenneRuntimeException("No Database configured for DataMap '%s'"
                    + " and no default Database set", map.name());
        }
        return database;
    }
}
