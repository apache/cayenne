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
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.DeleteDenyException;
import org.apache.cayenne.ObjectContext;
import org.apache.cayenne.QueryResult;
import org.apache.cayenne.ResultIterator;
import org.apache.cayenne.SelectResult;
import org.apache.cayenne.UpdateResult;
import org.apache.cayenne.access.flush.operation.DeleteDbRowOpFactory;
import org.apache.cayenne.access.translator.objectquery.QualifiedUpdateTranslator;
import org.apache.cayenne.access.translator.objectquery.QualifiedUpdateTranslator.Reads;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.exp.DbPathExp;
import org.apache.cayenne.exp.Expression;
import org.apache.cayenne.exp.ExpressionFactory;
import org.apache.cayenne.exp.path.CayennePath;
import org.apache.cayenne.map.DeleteRule;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledColumnPair;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.map.compiled.CompiledFlattenedTable;
import org.apache.cayenne.map.compiled.CompiledJoin;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledRelationship;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.query.resolved.ResolvedDelete;
import org.apache.cayenne.query.resolved.ResolvedInsertSelect;
import org.apache.cayenne.query.resolved.ResolvedQuery;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.apache.cayenne.query.resolved.ResolvedUpdate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Runs an {@link org.apache.cayenne.query.ObjectDelete}, applying the delete rules in the database. Every set of rows
 * affected by the query is described by a qualifier: the rows of the root entity - by the qualifier of the query, and
 * the related rows - by a subquery of the rows they are related to. Normally it takes one statement per set, run in the
 * order from the related rows to the root.
 * <p>
 * This doesn't work if a statement changes the tables that the next ones need to find their rows. In this case the
 * primary keys of all the rows to delete are first saved in temporary tables.
 */
class ObjectDeleteAction {

    private static final String TEMPORARY_TABLE_PREFIX = "CAY_DELETE_";

    private final CayenneRuntime runtime;
    private final CompiledMapping mapping;
    private final ResolvedDelete delete;
    private final Database database;
    private final DeleteDbRowOpFactory deleteOpFactory;
    private final QualifiedUpdateTranslator translator;

    // null if the objects in memory should not be processed
    private final ObjectDeleteMemory memory;

    // the reason why the delete needs the temporary tables, or null if it doesn't
    private String temporaryTablesReason;

    private final List<DenyCondition> denyConditions;
    private final List<RowCondition> nullifyConditions;
    private final List<RowCondition> deleteConditions;
    private final List<ResolvedQuery> changes;

    ObjectDeleteAction(CayenneRuntime runtime, ResolvedDelete delete, ObjectContext context) {
        this.runtime = runtime;
        this.mapping = runtime.getMapping();
        this.delete = delete;
        this.database = runtime.getDatabaseForDataMap(delete.dataMap().name());
        if (database == null) {
            throw new CayenneRuntimeException("No Database configured for DataMap '%s'", delete.dataMap().name());
        }
        this.deleteOpFactory = runtime.getInjector().getInstance(DeleteDbRowOpFactory.class);
        this.translator = new QualifiedUpdateTranslator(database, mapping);
        this.memory = delete.refreshContext() && delete.entity() != null && context instanceof DataContext dataContext
                ? new ObjectDeleteMemory(dataContext)
                : null;
        this.denyConditions = new ArrayList<>();
        this.nullifyConditions = new ArrayList<>();
        this.deleteConditions = new ArrayList<>();
        this.changes = new ArrayList<>();
    }

    /**
     * Runs the delete within the current transaction.
     */
    UpdateResult execute() {
        if (delete.entity() == null) {
            return updateResult(run(deleteRows(new RowCondition(null, delete.table(), delete.where()))));
        }

        RowCondition root = new RowCondition(delete.entity(), delete.entity().table(), delete.where());
        planEntity(root, new ArrayDeque<>());
        checkConflicts();

        return updateResult(temporaryTablesReason != null
                ? new TemporaryTablesRun().execute(root)
                : executePlan());
    }

    /**
     * Applies the results of the delete to the objects in memory. Must be called after a successful delete.
     */
    void updateObjects() {
        if (memory != null) {
            memory.update();
        }
    }

    private static UpdateResult updateResult(int count) {
        return new UpdateResult(new int[]{count});
    }

    private int executePlan() {
        denyConditions.forEach(this::checkDenied);
        nullifyConditions.forEach(this::findNullifiedObjects);
        deleteConditions.forEach(this::findDeletedObjects);

        // the root rows are deleted last
        int count = 0;
        for (ResolvedQuery change : changes) {
            count = run(change);
        }
        return count;
    }

    // ==== planning ====

    private void planEntity(RowCondition condition, Deque<CompiledEntity> parents) {
        checkEntity(condition.entity);

        for (CompiledEntity parent : parents) {
            if (parent.table() == condition.table) {
                needTemporaryTables("the 'Cascade' delete rules form a cycle at '" + condition.entity.name() + "'");
                return;
            }
        }

        for (CompiledEntity entity : condition.entity.allSubEntities()) {
            if (!flattenedTables(entity).isEmpty()) {
                needTemporaryTables("the rows of '" + entity.name() + "' are stored in more than one table");
            }
        }

        parents.push(condition.entity);
        for (Rule rule : rules(condition)) {
            planRule(condition, rule, parents);
        }
        parents.pop();

        deleteConditions.add(condition);
        changes.add(deleteRows(condition));
    }

    private void planRule(RowCondition condition, Rule rule, Deque<CompiledEntity> parents) {
        CompiledRelationship relationship = rule.relationship;

        if (relationship.deleteRule() == DeleteRule.DENY) {
            denyConditions.add(new DenyCondition(relationship, relatedCondition(condition, rule)));
            return;
        }

        if (rule.hasJoinTable()) {
            changes.add(deleteJoinRows(condition, rule));
        }

        switch (relationship.deleteRule()) {
            case NULLIFY -> {
                if (rule.isNullifying()) {
                    checkEntity(relationship.target());
                    nullifyConditions.add(relatedCondition(condition, rule));
                    changes.add(nullify(condition, rule));
                }
            }
            case CASCADE -> {
                if (rule.join().isForeignKey()) {
                    needTemporaryTables("the 'Cascade' delete rule of '" + name(relationship)
                            + "' applies to the objects that must be deleted last");
                }
                planEntity(relatedCondition(condition, rule), parents);
            }
            case null, default -> {
            }
        }
    }

    private void needTemporaryTables(String reason) {
        if (temporaryTablesReason == null) {
            temporaryTablesReason = reason;
        }
    }

    // a change must not affect the rows matched by the changes that follow
    private void checkConflicts() {
        if (temporaryTablesReason != null) {
            return;
        }

        Set<CompiledTable> deletedTables = new HashSet<>();
        Set<CompiledColumn> nullifiedColumns = new HashSet<>();
        for (ResolvedQuery change : changes) {
            // nothing to conflict with at the first change
            if (!deletedTables.isEmpty() || !nullifiedColumns.isEmpty()) {
                Reads reads = translator.reads(change);
                for (CompiledTable table : reads.tables()) {
                    if (deletedTables.contains(table)) {
                        needTemporaryTables(conflict(table));
                        return;
                    }
                }
                for (CompiledColumn column : reads.columns()) {
                    if (nullifiedColumns.contains(column)) {
                        needTemporaryTables(conflict(column.table()));
                        return;
                    }
                }
            }

            if (change instanceof ResolvedUpdate update && !isSoftDelete(update)) {
                nullifiedColumns.addAll(update.values().keySet());
            } else {
                deletedTables.add(change.table());
            }
        }
    }

    private static String conflict(CompiledTable table) {
        return "the qualifier uses table '" + table.name() + "', that is changed by the delete rules";
    }

    // ==== rules and conditions ====

    /**
     * Returns the relationships of the entity and its sub-entities that affect the related rows. Those of the
     * sub-entities only apply to the rows of the sub-entities. The rows of the tables referencing other tables go
     * first, so that they are deleted before the rows they reference.
     */
    private static List<Rule> rules(RowCondition condition) {
        List<Rule> rules = new ArrayList<>();
        for (CompiledEntity entity : condition.entity.allSubEntities()) {
            Collection<CompiledRelationship> relationships = entity == condition.entity
                    ? entity.relationships()
                    : entity.declaredRelationships();
            for (CompiledRelationship relationship : relationships) {
                Rule rule = Rule.of(entity, relationship);
                if (relationship.deleteRule() != null || rule.hasJoinTable()) {
                    rules.add(rule);
                }
            }
        }
        rules.sort(Comparator.comparingInt(r -> -r.relationship.joins().getLast().target().dependencyIndex()));
        return rules;
    }

    /**
     * Returns the tables with the rows owned by the objects of the entity, other than its main table.
     */
    private static List<CompiledFlattenedTable> flattenedTables(CompiledEntity entity) {
        return entity.flattenedTables().values().stream().filter(t -> !t.noDelete()).toList();
    }

    private void checkEntity(CompiledEntity entity) {
        for (CompiledEntity e : entity.allSubEntities()) {
            if (e.isReadOnly()) {
                throw new CayenneRuntimeException("%s: '%s' is a read-only entity", cantDelete(), e.name());
            }
        }

        if (entity.table() == null) {
            throw new CayenneRuntimeException("%s: no table for entity '%s'", cantDelete(), entity.name());
        }

        if (runtime.getDatabaseForDataMap(entity.table().map().name()) != database) {
            throw new CayenneRuntimeException("%s: related entity '%s' is in a different database", cantDelete(),
                    entity.name());
        }
    }

    private String cantDelete() {
        return "Can't delete '" + delete.entity().name() + "'";
    }

    private static String name(CompiledRelationship relationship) {
        return relationship.entity().name() + "." + relationship.name();
    }

    private static RowCondition relatedCondition(RowCondition condition, Rule rule) {
        CompiledRelationship relationship = rule.relationship;
        return new RowCondition(relationship.target(), relationship.target().table(),
                joinedWith(condition, rule.entity, relationship.joins()));
    }

    /**
     * Returns a condition matching the rows that hold the foreign keys to the provided rows. Those are the related
     * rows, or the rows of a table between the two.
     */
    private static RowCondition referencingCondition(RowCondition condition, Rule rule) {
        List<CompiledJoin> joins = rule.relationship.joins();
        return rule.joinIndex == joins.size() - 1
                ? relatedCondition(condition, rule)
                : new RowCondition(null, rule.join().target(),
                        joinedWith(condition, rule.entity, joins.subList(0, rule.joinIndex + 1)));
    }

    /**
     * Returns a qualifier matching the rows of the table at the end of the joins that are joined with any of the
     * provided rows.
     */
    private static Expression joinedWith(RowCondition condition, CompiledEntity entity, List<CompiledJoin> joins) {
        ObjectSelect<?> source = select(entity, condition.table).where(condition.where);

        CayennePath lastJoinSource = CayennePath.EMPTY_PATH;
        for (CompiledJoin join : joins.subList(0, joins.size() - 1)) {
            lastJoinSource = lastJoinSource.dot(join.name());
        }

        for (CompiledColumnPair pair : joins.getLast().columnPairs()) {
            source.and(ExpressionFactory.matchExp(
                    ExpressionFactory.dbPathExp(lastJoinSource.dot(pair.source().name())),
                    ExpressionFactory.enclosingObjectExp(ExpressionFactory.dbPathExp(pair.target().name()))));
        }
        return ExpressionFactory.exists(source);
    }

    private static ObjectSelect<?> select(CompiledEntity entity, CompiledTable table) {
        return ObjectSelect.of().entityName(entity != null ? entity.name() : DbPathExp.DB_PREFIX + table.name());
    }

    // ==== statements ====

    private ResolvedQuery deleteRows(RowCondition condition) {
        CompiledColumn softDeleteColumn = deleteOpFactory.softDeleteColumn(condition.table);
        return softDeleteColumn != null
                ? update(condition, Map.of(softDeleteColumn, true))
                : new ResolvedDelete(delete.source(), condition.entity, condition.table, condition.table.map(),
                        condition.where, false, delete.queryTimeout());
    }

    private boolean isSoftDelete(ResolvedUpdate update) {
        CompiledColumn column = deleteOpFactory.softDeleteColumn(update.table());
        return column != null && update.values().containsKey(column);
    }

    private ResolvedQuery deleteJoinRows(RowCondition condition, Rule rule) {
        return deleteRows(referencingCondition(condition, rule));
    }

    private ResolvedUpdate nullify(RowCondition condition, Rule rule) {
        return nullify(referencingCondition(condition, rule), rule.join().targetColumns());
    }

    private ResolvedUpdate nullify(RowCondition condition, List<CompiledColumn> columns) {
        Map<CompiledColumn, Object> values = new HashMap<>();
        columns.forEach(c -> values.put(c, null));
        return update(condition, values);
    }

    private ResolvedUpdate update(RowCondition condition, Map<CompiledColumn, Object> values) {
        return new ResolvedUpdate(delete.source(), condition.entity, condition.table, condition.table.map(), values,
                condition.where, delete.queryTimeout());
    }

    // a page size of any value makes the query fetch the ids
    private ResolvedSelect selectIds(RowCondition condition) {
        return select(condition.entity, condition.table)
                .where(condition.where)
                .queryTimeout(delete.queryTimeout())
                .pageSize(1)
                .resolve(mapping);
    }

    private ResolvedSelect selectOne(RowCondition condition) {
        return select(condition.entity, condition.table)
                .where(condition.where)
                .queryTimeout(delete.queryTimeout())
                .limit(1)
                .pageSize(1)
                .resolve(mapping);
    }

    private int run(ResolvedQuery update) {
        for (QueryResult result : run(new StatementContext(update, mapping))) {
            if (result instanceof UpdateResult updateResult) {
                return updateResult.count();
            }
        }
        throw new CayenneRuntimeException("No update count returned by the database");
    }

    private List<QueryResult> run(StatementContext statement) {
        database.execute(List.of(statement));
        return statement.getResults();
    }

    private void checkDenied(DenyCondition denied) {
        for (QueryResult result : run(new StatementContext(selectOne(denied.condition), mapping))) {
            if (result instanceof SelectResult<?> found && !found.objects().isEmpty()) {
                throw new DeleteDenyException(null, name(denied.relationship), "there are related objects");
            }
        }
    }

    private void findDeletedObjects(RowCondition condition) {
        findObjects(condition, true);
    }

    private void findNullifiedObjects(RowCondition condition) {
        findObjects(condition, false);
    }

    private void findObjects(RowCondition condition, boolean deleted) {
        if (memory == null) {
            return;
        }

        // reading the ids one by one, without keeping them all in memory. No other statements are run on the connection
        // until the iterator is closed
        StatementContext statement = new StatementContext(selectIds(condition), mapping);
        statement.setIteratedResult(true);
        statement.setExclusiveConnection(true);

        for (QueryResult result : run(statement)) {
            if (result instanceof ResultIterator<?> iterator) {
                try (iterator) {
                    while (iterator.hasNextRow()) {
                        memory.rowFound(condition.entity, iterator.nextRow(), deleted);
                    }
                }
            }
        }
    }

    /**
     * A condition matching rows of a table, that a select, an update or a delete of those rows is created from.
     *
     * @param entity the entity the condition is rooted in, or null if it is rooted in the table
     */
    private record RowCondition(CompiledEntity entity, CompiledTable table, Expression where) {
    }

    /**
     * A condition matching the rows that must not exist for the delete to succeed, as required by the "Deny" rule of
     * the relationship.
     */
    private record DenyCondition(CompiledRelationship relationship, RowCondition condition) {
    }

    /**
     * A relationship to process for the rows of a given entity.
     *
     * @param joinIndex an index of the relationship join that goes from the tables of the entity to another table. It
     *                  is not the first one if the relationship starts in a table of a sub-entity under vertical
     *                  inheritance
     */
    private record Rule(CompiledEntity entity, CompiledRelationship relationship, int joinIndex) {

        static Rule of(CompiledEntity entity, CompiledRelationship relationship) {
            List<CompiledJoin> joins = relationship.joins();
            CayennePath path = CayennePath.EMPTY_PATH;
            int last = joins.size() - 1;
            for (int i = 0; i < last; i++) {
                path = path.dot(joins.get(i).name());
                if (!entity.flattenedTables().containsKey(path)) {
                    return new Rule(entity, relationship, i);
                }
            }
            return new Rule(entity, relationship, last);
        }

        CompiledJoin join() {
            return relationship.joins().get(joinIndex);
        }

        /**
         * Returns whether the relationship goes through a table whose rows can't exist without the rows of the entity.
         */
        boolean hasJoinTable() {
            return joinIndex < relationship.joins().size() - 1 && join().reverse().isIdentifying();
        }

        /**
         * Returns whether there are foreign keys to the rows of the entity for the "Nullify" rule to set to null.
         */
        boolean isNullifying() {
            return !join().isForeignKey() && !hasJoinTable();
        }
    }

    /**
     * Runs a delete with the primary keys of all the rows to delete saved in temporary tables before any changes. The
     * tables are filled level by level, starting with the root. Every level has its own table, as MySQL can't use the
     * same temporary table more than once in a statement.
     */
    private class TemporaryTablesRun {

        private final TemporaryTables temporaryTables;

        // the conditions matching the rows to delete by the keys in their temporary tables
        private final List<RowCondition> savedConditions;
        private final Map<CompiledTable, List<CompiledTable>> savedKeys;
        private final Deque<RowCondition> unprocessed;
        private final List<ResolvedQuery> relatedChanges;

        TemporaryTablesRun() {
            this.temporaryTables = new TemporaryTables(database, cantDelete(), temporaryTablesReason,
                    TEMPORARY_TABLE_PREFIX);
            this.savedConditions = new ArrayList<>();
            this.savedKeys = new HashMap<>();
            this.unprocessed = new ArrayDeque<>();
            this.relatedChanges = new ArrayList<>();
        }

        int execute(RowCondition root) {
            // the plan is only valid without the temporary tables
            nullifyConditions.clear();

            try {
                int count = save(root);
                while (!unprocessed.isEmpty()) {
                    processRules(unprocessed.poll());
                }

                nullifyConditions.forEach(ObjectDeleteAction.this::findNullifiedObjects);
                for (RowCondition condition : savedConditions) {
                    if (condition.entity != null) {
                        findDeletedObjects(condition);
                    }
                }

                relatedChanges.forEach(ObjectDeleteAction.this::run);
                breakForeignKeyCycles();
                deleteSavedRows();
                return count;
            } finally {
                temporaryTables.drop();
            }
        }

        private int save(RowCondition condition) {
            if (condition.table.primaryKey().isEmpty()) {
                throw new CayenneRuntimeException("%s: table '%s' has no primary key", cantDelete(),
                        condition.table.name());
            }

            ObjectSelect<?> select = select(condition.entity, condition.table).where(condition.where);
            CompiledTable keys = temporaryTables.create(condition.table);
            int count = run(new ResolvedInsertSelect(delete.source(), keys, condition.table.map(),
                    temporaryTables.selectKeys(select, condition.table).resolve(mapping), delete.queryTimeout()));

            // skip the rows saved already. Not a part of the insert, as it may already read one of those tables, and
            // MySQL can't read a temporary table twice in a statement
            List<CompiledTable> sameTableKeys = savedKeys.computeIfAbsent(condition.table, t -> new ArrayList<>());
            for (CompiledTable savedBefore : sameTableKeys) {
                if (count > 0) {
                    count -= run(new ResolvedDelete(delete.source(), null, keys, keys.map(),
                            ExpressionFactory.exists(temporaryTables.sameKeys(savedBefore)), false,
                            delete.queryTimeout()));
                }
            }

            if (count > 0) {
                sameTableKeys.add(keys);
                RowCondition saved = new RowCondition(condition.entity, condition.table,
                        ExpressionFactory.exists(temporaryTables.sameKeys(keys)));
                savedConditions.add(saved);
                if (condition.entity != null) {
                    unprocessed.add(saved);
                }
            }
            return count;
        }

        private void processRules(RowCondition condition) {
            for (CompiledEntity entity : condition.entity.allSubEntities()) {
                for (CompiledFlattenedTable flattened : flattenedTables(entity)) {
                    // the tables of the super-entity are already processed
                    if (entity == condition.entity
                            || !condition.entity.flattenedTables().containsKey(flattened.path())) {
                        save(new RowCondition(null, flattened.table(),
                                joinedWith(condition, entity, joins(condition.table, flattened.path()))));
                    }
                }
            }

            for (Rule rule : rules(condition)) {
                CompiledRelationship relationship = rule.relationship;
                if (relationship.deleteRule() == DeleteRule.DENY) {
                    checkDenied(new DenyCondition(relationship, relatedCondition(condition, rule)));
                    continue;
                }

                if (rule.hasJoinTable()) {
                    relatedChanges.add(deleteJoinRows(condition, rule));
                }

                if (relationship.deleteRule() == DeleteRule.CASCADE) {
                    save(relatedCondition(condition, rule));
                } else if (relationship.deleteRule() == DeleteRule.NULLIFY && rule.isNullifying()) {
                    nullifyConditions.add(relatedCondition(condition, rule));
                    relatedChanges.add(nullify(condition, rule));
                }
            }
        }

        private static List<CompiledJoin> joins(CompiledTable table, CayennePath path) {
            List<CompiledJoin> joins = new ArrayList<>(path.length());
            CompiledTable source = table;
            for (int i = 0; i < path.length(); i++) {
                CompiledJoin join = source.join(path.segments().get(i).value());
                joins.add(join);
                source = join.target();
            }
            return joins;
        }

        // sets to null the foreign keys between the deleted rows that can't be satisfied by the order of deletes
        private void breakForeignKeyCycles() {
            for (RowCondition condition : savedConditions) {
                if (deleteOpFactory.softDeleteColumn(condition.table) != null) {
                    continue;
                }

                Set<CompiledColumn> columns = new HashSet<>();
                condition.table.foreignKeys().forEach(fk -> {
                    if (savedKeys.containsKey(fk.target())
                            && condition.table.dependencyIndex() <= fk.target().dependencyIndex()
                            && fk.columnPairs().stream().noneMatch(p -> p.source().isMandatory())) {
                        fk.columnPairs().forEach(p -> columns.add(p.source()));
                    }
                });

                if (!columns.isEmpty()) {
                    run(nullify(condition, new ArrayList<>(columns)));
                }
            }
        }

        // the referencing rows go before the referenced ones, and the related rows - before those they are related to
        private void deleteSavedRows() {
            List<RowCondition> ordered = new ArrayList<>(savedConditions.reversed());
            ordered.sort(Comparator.comparingInt(c -> -c.table.dependencyIndex()));
            for (RowCondition condition : ordered) {
                run(deleteRows(new RowCondition(null, condition.table, condition.where)));
            }
        }
    }
}
