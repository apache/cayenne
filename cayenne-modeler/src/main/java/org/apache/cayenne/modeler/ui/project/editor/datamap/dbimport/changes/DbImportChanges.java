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
package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.changes;

import org.apache.cayenne.db.TypesMapping;
import org.apache.cayenne.dbsync.merge.token.MergerToken;
import org.apache.cayenne.dbsync.merge.token.model.AddColumnToModel;
import org.apache.cayenne.dbsync.merge.token.model.AddRelationshipToModel;
import org.apache.cayenne.dbsync.merge.token.model.CreateProcedureToModel;
import org.apache.cayenne.dbsync.merge.token.model.CreateTableToModel;
import org.apache.cayenne.dbsync.merge.token.model.DropColumnToModel;
import org.apache.cayenne.dbsync.merge.token.model.DropProcedureToModel;
import org.apache.cayenne.dbsync.merge.token.model.DropRelationshipToModel;
import org.apache.cayenne.dbsync.merge.token.model.DropTableToModel;
import org.apache.cayenne.dbsync.merge.token.model.SetAllowNullToModel;
import org.apache.cayenne.dbsync.merge.token.model.SetColumnTypeToModel;
import org.apache.cayenne.dbsync.merge.token.model.SetGeneratedFlagToModel;
import org.apache.cayenne.dbsync.merge.token.model.SetNotNullToModel;
import org.apache.cayenne.dbsync.merge.token.model.SetPrimaryKeyToModel;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbJoin;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.ProcedureParameter;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.changes.DbImportChange.Kind;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.changes.DbImportChange.Type;

import java.sql.Types;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * The changes found by the DB import of a DataMap, and which of them are selected to be applied. Some changes make no
 * sense without others: a relationship needs its columns, and the relationships of a removed column must be removed
 * too. Such a change is not selected, and can't be, while something it needs is not.
 */
class DbImportChanges {

    /**
     * The changes of a single table or procedure.
     *
     * @param self     the change of the object itself, or null if only its parts are changed
     * @param children the changes of the parts of the object
     */
    record Group(String name, boolean procedure, DbImportChange self, List<DbImportChange> children) {

        List<DbImportChange> all() {
            List<DbImportChange> all = new ArrayList<>(children.size() + 1);
            if (self != null) {
                all.add(self);
            }
            all.addAll(children);
            return all;
        }
    }

    private static final Comparator<DbImportChange> CHILD_ORDER = Comparator
            .comparing(DbImportChange::kind)
            .thenComparing(DbImportChange::name, String.CASE_INSENSITIVE_ORDER);

    private final DataMap dataMap;
    private final Collection<MergerToken> tokens;
    private final List<Group> groups;
    private final List<DbImportChange> all;

    // everything that a change needs, directly or not
    private final Map<DbImportChange, Set<DbImportChange>> required;

    // the changes turned off by the user, as opposed to those that are off because of them
    private final Set<DbImportChange> off;

    DbImportChanges(DataMap dataMap, Collection<MergerToken> tokens) {
        this.dataMap = dataMap;
        this.tokens = tokens;
        this.off = new HashSet<>();

        Builder builder = new Builder(tokens);
        this.groups = builder.groups();
        this.all = groups.stream().flatMap(g -> g.all().stream()).toList();
        this.required = all.stream().collect(Collectors.toMap(c -> c, DbImportChanges::required));
    }

    private static Set<DbImportChange> required(DbImportChange change) {
        // the direct needs come first, so that they are the first to be reported as blockers
        Set<DbImportChange> required = new LinkedHashSet<>();
        Deque<DbImportChange> toVisit = new ArrayDeque<>(change.needs());
        while (!toVisit.isEmpty()) {
            DbImportChange next = toVisit.removeFirst();
            if (next != change && required.add(next)) {
                toVisit.addAll(next.needs());
            }
        }
        return required;
    }

    DataMap dataMap() {
        return dataMap;
    }

    /**
     * Returns the changes by table, sorted by name, followed by the procedures.
     */
    List<Group> groups() {
        return groups;
    }

    List<DbImportChange> all() {
        return all;
    }

    /**
     * Returns the change that must be turned on before this one can be, or null.
     */
    DbImportChange blocker(DbImportChange change) {
        if (off.isEmpty()) {
            return null;
        }

        for (DbImportChange r : required.get(change)) {
            // either of the two sides of a relationship turns them both on
            if (off.contains(r) && !(off.contains(change) && change.isMutual(r))) {
                return r;
            }
        }
        return null;
    }

    boolean isSelected(DbImportChange change) {
        return !off.contains(change) && blocker(change) == null;
    }

    int selectedCount() {
        return (int) all.stream().filter(this::isSelected).count();
    }

    /**
     * Turns on those of the changes that are off, or if there is nothing to turn on, turns them all off.
     */
    void toggle(Collection<DbImportChange> changes) {
        if (changes.stream().anyMatch(c -> off.contains(c) && blocker(c) == null)) {
            changes.forEach(c -> {
                off.remove(c);
                off.removeIf(c::isMutual);
            });
        } else {
            off.addAll(changes);
        }
    }

    /**
     * Returns the change that the token is a part of.
     */
    DbImportChange changeOf(MergerToken token) {
        for (DbImportChange change : all) {
            if (change.tokens().contains(token)) {
                return change;
            }
        }
        return null;
    }

    /**
     * Returns the tokens of the selected changes in the order they must be applied. The relationships of the added
     * tables that point to anything that is not selected are removed from those tables, so this must be called only
     * once, right before the changes are applied.
     */
    List<MergerToken> takeSelectedTokens() {
        Set<MergerToken> selected = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<String> skippedTables = new HashSet<>();
        Set<String> skippedColumns = new HashSet<>();

        for (DbImportChange change : all) {
            if (isSelected(change)) {
                selected.addAll(change.tokens());
                continue;
            }

            for (MergerToken token : change.tokens()) {
                switch (token) {
                    case CreateTableToModel t -> skippedTables.add(key(t.getEntity().getName()));
                    case AddColumnToModel t ->
                            skippedColumns.add(key(t.getEntity().getName(), t.getColumn().getName()));
                    default -> {
                    }
                }
            }
        }

        List<MergerToken> result = tokens.stream().filter(selected::contains).toList();
        for (MergerToken token : result) {
            if (token instanceof CreateTableToModel t) {
                removeDanglingRelationships(t.getEntity(), skippedTables, skippedColumns);
            }
        }
        return result;
    }

    private static void removeDanglingRelationships(
            DbEntity entity,
            Set<String> skippedTables,
            Set<String> skippedColumns) {

        for (DbRelationship r : new ArrayList<>(entity.getRelationships())) {
            String target = r.getTargetEntityName();
            if (skippedTables.contains(key(target))
                    || r.getJoins().stream().anyMatch(j -> skippedColumns.contains(key(target, j.getTargetName())))) {
                entity.removeRelationship(r.getName());
            }
        }
    }

    // the names in the model may differ in case from those in the DB
    private static String key(String... names) {
        return String.join(".", names).toUpperCase();
    }

    /**
     * Turns the import tokens into changes.
     */
    private static class Builder {

        private final Map<String, DbImportChange> tables;
        private final Map<String, DbImportChange> procedures;
        private final Map<String, List<DbImportChange>> children;

        private final Map<String, DbImportChange> addedTables;
        private final Map<String, DbImportChange> addedColumns;
        private final Map<DbRelationship, DbImportChange> addedRelationships;
        private final Map<DbRelationship, DbImportChange> removedRelationships;

        Builder(Collection<MergerToken> tokens) {
            this.tables = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            this.procedures = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            this.children = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            this.addedTables = new HashMap<>();
            this.addedColumns = new HashMap<>();
            this.addedRelationships = new IdentityHashMap<>();
            this.removedRelationships = new IdentityHashMap<>();

            addTables(tokens);
            addOthers(tokens);
            tokens.stream()
                    .filter(SetPrimaryKeyToModel.class::isInstance)
                    .forEach(t -> addPrimaryKey((SetPrimaryKeyToModel) t));
            addNeeds();
        }

        List<Group> groups() {
            Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            names.addAll(tables.keySet());
            names.addAll(children.keySet());

            List<Group> groups = new ArrayList<>(names.size() + procedures.size());
            for (String name : names) {
                List<DbImportChange> sorted = new ArrayList<>(children.getOrDefault(name, List.of()));
                sorted.sort(CHILD_ORDER);
                groups.add(new Group(name, false, tables.get(name), sorted));
            }
            procedures.forEach((name, change) -> groups.add(new Group(name, true, change, List.of())));
            return groups;
        }

        private void addTables(Collection<MergerToken> tokens) {
            for (MergerToken token : tokens) {
                switch (token) {
                    case CreateTableToModel t -> {
                        DbImportChange change = addTable(Type.ADD, t.getEntity(), t);
                        addedTables.put(key(t.getEntity().getName()), change);
                    }
                    case DropTableToModel t -> addTable(Type.REMOVE, t.getEntity(), t);
                    default -> {
                    }
                }
            }
        }

        private DbImportChange addTable(Type type, DbEntity entity, MergerToken token) {
            DbImportChange change = new DbImportChange(type, Kind.TABLE, null, entity.getName(), "", token);
            tables.put(entity.getName(), change);
            return change;
        }

        private void addOthers(Collection<MergerToken> tokens) {

            Set<DbAttribute> removedColumns = tokens.stream()
                    .filter(DropColumnToModel.class::isInstance)
                    .map(t -> ((DropColumnToModel) t).getColumn())
                    .collect(Collectors.toCollection(() -> Collections.newSetFromMap(new IdentityHashMap<>())));

            for (MergerToken token : tokens) {
                switch (token) {
                    case CreateTableToModel t -> {
                    }
                    case DropTableToModel t -> {
                    }
                    case AddColumnToModel t -> addedColumns.put(
                            key(t.getEntity().getName(), t.getColumn().getName()),
                            addColumn(Type.ADD, t.getEntity(), t.getColumn(), "", t));
                    case DropColumnToModel t -> addColumn(Type.REMOVE, t.getEntity(), t.getColumn(), "", t);
                    case SetColumnTypeToModel t -> addColumn(Type.CHANGE, t.getEntity(), t.getColumnOriginal(),
                            SqlType.of(t.getColumnOriginal()).changeTo(SqlType.of(t.getColumnNew())), t);
                    case SetAllowNullToModel t -> {
                        // the import also makes a mandatory column nullable before removing it
                        if (!removedColumns.contains(t.getColumn())) {
                            addColumn(Type.CHANGE, t.getEntity(), t.getColumn(), "NOT NULL → NULL", t);
                        }
                    }
                    case SetNotNullToModel t ->
                            addColumn(Type.CHANGE, t.getEntity(), t.getColumn(), "NULL → NOT NULL", t);
                    case SetGeneratedFlagToModel t -> addColumn(Type.CHANGE, t.getEntity(), t.getColumn(),
                            t.isGenerated() ? "not generated → generated" : "generated → not generated", t);
                    case SetPrimaryKeyToModel t -> {
                        // added below, as it depends on the added and removed columns
                    }
                    case AddRelationshipToModel t -> addedRelationships.put(t.getRelationship(),
                            addRelationship(Type.ADD, t.getEntity(), t.getRelationship(), t));
                    case DropRelationshipToModel t -> {
                        // the relationships of a removed table go with it
                        DbImportChange table = tables.get(t.getEntity().getName());
                        if (table != null) {
                            table.tokens().add(t);
                        } else {
                            table = addRelationship(Type.REMOVE, t.getEntity(), t.getRelationship(), t);
                        }
                        removedRelationships.put(t.getRelationship(), table);
                    }
                    case CreateProcedureToModel t -> addProcedure(Type.ADD, t.getProcedure().getName(), t);
                    case DropProcedureToModel t -> addProcedure(Type.REMOVE, t.getProcedure().getName(), t);
                    default -> tables.put(
                            token.getTokenName() + " " + token.getTokenValue(),
                            new DbImportChange(Type.CHANGE, Kind.OTHER, null, token.getTokenValue(),
                                    token.getTokenName(), token));
                }
            }
        }

        // a primary key is shown as the changes of its columns, that can only be applied together
        private void addPrimaryKey(SetPrimaryKeyToModel token) {
            DbEntity entity = token.getEntity();
            Set<String> from = keys(token.getPrimaryKeyOriginal());
            Set<String> to = keys(token.getPrimaryKeyNew());

            List<DbImportChange> changed = new ArrayList<>();
            for (DbAttribute column : entity.getAttributes()) {
                String key = key(column.getName());
                if (from.contains(key) != to.contains(key)
                        && removedColumn(entity.getName(), column.getName()) == null) {
                    String detail = to.contains(key) ? "not PK → PK" : "PK → not PK";
                    changed.add(addColumn(Type.CHANGE, entity, column, detail, token));
                }
            }

            List<DbImportChange> added = token.getPrimaryKeyNew().stream()
                    .map(c -> addedColumns.get(key(entity.getName(), c.getName())))
                    .filter(Objects::nonNull)
                    .toList();

            for (DbImportChange change : changed) {
                changed.forEach(c -> need(change, c));
                added.forEach(c -> need(change, c));
            }

            // no column of its own to show, so it goes with the columns that are added or removed
            if (changed.isEmpty()) {
                List<DbImportChange> owners = !added.isEmpty() ? added : token.getPrimaryKeyOriginal().stream()
                        .map(c -> removedColumn(entity.getName(), c.getName()))
                        .filter(Objects::nonNull)
                        .toList();
                owners.forEach(c -> c.tokens().add(token));
            }
        }

        private static Set<String> keys(Collection<DbAttribute> columns) {
            return columns.stream().map(c -> key(c.getName())).collect(Collectors.toSet());
        }

        private void addChild(DbImportChange change, DbEntity entity) {
            children.computeIfAbsent(entity.getName(), n -> new ArrayList<>()).add(change);
        }

        private DbImportChange addColumn(
                Type type,
                DbEntity entity,
                DbAttribute column,
                String detail,
                MergerToken token) {

            DbImportChange change = new DbImportChange(
                    type, Kind.COLUMN, entity.getName(), column.getName(), detail, token);
            addChild(change, entity);
            return change;
        }

        private DbImportChange addRelationship(Type type, DbEntity entity, DbRelationship r, MergerToken token) {
            String name = r.getName() != null ? r.getName() : r.getTargetEntityName();
            DbImportChange change = new DbImportChange(
                    type, Kind.RELATIONSHIP, entity.getName(), name, "", token);
            addChild(change, entity);
            return change;
        }

        // a changed procedure is imported as removed and added
        private void addProcedure(Type type, String name, MergerToken token) {
            DbImportChange other = procedures.get(name);
            if (other == null) {
                procedures.put(name, new DbImportChange(type, Kind.PROCEDURE, null, name, "", token));
                return;
            }

            MergerToken otherToken = other.tokens().getFirst();
            String detail = type == Type.ADD
                    ? parametersChange(procedureOf(otherToken), procedureOf(token))
                    : parametersChange(procedureOf(token), procedureOf(otherToken));
            DbImportChange change = new DbImportChange(Type.CHANGE, Kind.PROCEDURE, null, name, detail, token);
            change.tokens().addAll(other.tokens());
            procedures.put(name, change);
        }

        private static Procedure procedureOf(MergerToken token) {
            return switch (token) {
                case CreateProcedureToModel t -> t.getProcedure();
                case DropProcedureToModel t -> t.getProcedure();
                default -> throw new IllegalArgumentException("Not a procedure token: " + token.getTokenName());
            };
        }

        // e.g. "ID → ID, PRICE; NAME VARCHAR(100) → VARCHAR(255)"
        private static String parametersChange(Procedure from, Procedure to) {
            List<String> changes = new ArrayList<>();

            Map<String, ProcedureParameter> fromByName = new HashMap<>();
            from.getCallParameters().forEach(p -> fromByName.put(p.getName(), p));
            Set<String> toNames = to.getCallParameters().stream()
                    .map(ProcedureParameter::getName)
                    .collect(Collectors.toSet());
            if (!fromByName.keySet().equals(toNames)) {
                changes.add(parameterNames(from) + " → " + parameterNames(to));
            }

            for (ProcedureParameter toParameter : to.getCallParameters()) {
                ProcedureParameter fromParameter = fromByName.get(toParameter.getName());
                if (fromParameter == null) {
                    continue;
                }

                SqlType fromType = SqlType.of(fromParameter);
                SqlType toType = SqlType.of(toParameter);
                if (!fromType.withSize().equals(toType.withSize())) {
                    changes.add(toParameter.getName() + " " + fromType.changeTo(toType));
                }
                if (fromParameter.getDirection() != toParameter.getDirection()) {
                    changes.add(toParameter.getName() + " "
                            + direction(fromParameter) + " → " + direction(toParameter));
                }
            }
            return String.join("; ", changes);
        }

        private static String parameterNames(Procedure procedure) {
            List<ProcedureParameter> parameters = procedure.getCallParameters();
            return parameters.isEmpty()
                    ? "none"
                    : parameters.stream().map(ProcedureParameter::getName).collect(Collectors.joining(", "));
        }

        private static String direction(ProcedureParameter parameter) {
            return switch (parameter.getDirection()) {
                case ProcedureParameter.IN_PARAMETER -> "IN";
                case ProcedureParameter.OUT_PARAMETER -> "OUT";
                case ProcedureParameter.IN_OUT_PARAMETER -> "INOUT";
                default -> "no direction";
            };
        }

        private void addNeeds() {
            addedRelationships.forEach(this::addNeedsOfAdded);
            addNeedsOfReverse(addedRelationships);

            removedRelationships.forEach(this::addNeedsOfRemoved);
            addNeedsOfReverse(removedRelationships);
        }

        private void addNeedsOfAdded(DbRelationship r, DbImportChange change) {
            String source = r.getSourceEntityName();
            String target = r.getTargetEntityName();
            need(change, addedTables.get(key(target)));
            for (DbJoin join : r.getJoins()) {
                need(change, addedColumns.get(key(source, join.getSourceName())));
                need(change, addedColumns.get(key(target, join.getTargetName())));
            }
        }

        // a removed relationship needs nothing itself, but the tables and columns can't be removed without it
        private void addNeedsOfRemoved(DbRelationship r, DbImportChange change) {

            // a relationship to a table that is not in the model
            if (r.getTargetEntityName() == null) {
                return;
            }

            DbImportChange target = tables.get(r.getTargetEntityName());
            if (target != null && target.type() == Type.REMOVE) {
                need(target, change);
            }

            for (DbJoin join : r.getJoins()) {
                need(removedColumn(r.getSourceEntityName(), join.getSourceName()), change);
                need(removedColumn(r.getTargetEntityName(), join.getTargetName()), change);
            }
        }

        private DbImportChange removedColumn(String table, String column) {
            for (DbImportChange change : children.getOrDefault(table, List.of())) {
                if (change.kind() == Kind.COLUMN
                        && change.type() == Type.REMOVE
                        && change.name().equalsIgnoreCase(column)) {
                    return change;
                }
            }
            return null;
        }

        private static void addNeedsOfReverse(Map<DbRelationship, DbImportChange> relationships) {
            Map<String, List<DbRelationship>> byJoins = relationships.keySet().stream()
                    .collect(Collectors.groupingBy(r -> joinsKey(r, false)));

            relationships.forEach((r, change) -> {
                for (DbRelationship reverse : byJoins.getOrDefault(joinsKey(r, true), List.of())) {
                    DbImportChange reverseChange = relationships.get(reverse);

                    // either side may also belong to a removed table
                    if (change.kind() == Kind.RELATIONSHIP && reverseChange.kind() == Kind.RELATIONSHIP) {
                        need(change, reverseChange);
                    }
                }
            });
        }

        // identifies the columns a relationship joins, in the direction of the relationship or in the opposite one
        private static String joinsKey(DbRelationship r, boolean reverse) {
            return r.getJoins().stream()
                    .map(j -> {
                        String source = key(r.getSourceEntityName(), j.getSourceName());
                        String target = key(r.getTargetEntityName(), j.getTargetName());
                        return reverse ? target + ">" + source : source + ">" + target;
                    })
                    .sorted()
                    .collect(Collectors.joining("|"));
        }

        private static void need(DbImportChange change, DbImportChange needed) {
            if (change != null && needed != null && change != needed) {
                change.needs().add(needed);
            }
        }
    }

    /**
     * The type of a column or a procedure parameter.
     */
    private record SqlType(int type, int size, int scale) {

        static SqlType of(DbAttribute column) {
            int precision = column.getAttributePrecision();
            return new SqlType(
                    column.getType(), precision > 0 ? precision : column.getMaxLength(), column.getScale());
        }

        // the "precision" of a parameter is the number of digits after the period
        static SqlType of(ProcedureParameter parameter) {
            return new SqlType(parameter.getType(), parameter.getMaxLength(), parameter.getPrecision());
        }

        String changeTo(SqlType to) {
            // the types may only differ in a size that is not normally a part of the type, like that of an INTEGER
            return toString().equals(to.toString())
                    ? withSize() + " → " + to.withSize()
                    : this + " → " + to;
        }

        String withSize() {
            String name = TypesMapping.getSqlNameByType(type);
            if (scale > 0) {
                // some drivers don't report the size of the procedure parameters
                return name + "(" + (size > 0 ? size : "?") + ", " + scale + ")";
            }
            return size > 0 ? name + "(" + size + ")" : name;
        }

        // the type as in SQL, e.g. "VARCHAR(100)", "DECIMAL(10, 2)" or "DATE"
        @Override
        public String toString() {
            return switch (type) {
                case Types.CHAR, Types.NCHAR, Types.VARCHAR, Types.NVARCHAR, Types.BINARY, Types.VARBINARY,
                     Types.DECIMAL, Types.NUMERIC -> withSize();
                default -> TypesMapping.getSqlNameByType(type);
            };
        }
    }
}
