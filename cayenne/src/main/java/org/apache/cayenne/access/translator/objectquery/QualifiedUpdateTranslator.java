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

package org.apache.cayenne.access.translator.objectquery;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.access.jdbc.PSParameter;
import org.apache.cayenne.access.sqlbuilder.DefaultSQLAppendable;
import org.apache.cayenne.access.sqlbuilder.DeleteBuilder;
import org.apache.cayenne.access.sqlbuilder.ExpressionNodeBuilder;
import org.apache.cayenne.access.sqlbuilder.NodeBuilder;
import org.apache.cayenne.access.sqlbuilder.SQLAppendable;
import org.apache.cayenne.access.sqlbuilder.SQLBuilder;
import org.apache.cayenne.access.sqlbuilder.SQLGenerationVisitor;
import org.apache.cayenne.access.sqlbuilder.SelectBuilder;
import org.apache.cayenne.access.sqlbuilder.UpdateBuilder;
import org.apache.cayenne.access.sqlbuilder.sqltree.ColumnNode;
import org.apache.cayenne.access.sqlbuilder.sqltree.Node;
import org.apache.cayenne.access.sqlbuilder.sqltree.TableNode;
import org.apache.cayenne.access.translator.TranslatedUpdate;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.exp.Expression;
import org.apache.cayenne.exp.ExpressionFactory;
import org.apache.cayenne.map.JoinType;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.query.resolved.ResolvedDelete;
import org.apache.cayenne.query.resolved.ResolvedInsertSelect;
import org.apache.cayenne.query.resolved.ResolvedQuery;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.apache.cayenne.query.resolved.ResolvedUpdate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Translates the statements that delete or update the rows matching a qualifier. A qualifier that spans related tables
 * is translated to a single correlated EXISTS, so it matches the same rows as a select with that qualifier.
 *
 * @since 6.0
 */
public class QualifiedUpdateTranslator {

    private final Database database;
    private final CompiledMapping mapping;

    public QualifiedUpdateTranslator(Database database, CompiledMapping mapping) {
        this.database = database;
        this.mapping = mapping;
    }

    public TranslatedUpdate translate(ResolvedDelete delete) {
        SelectTranslatorContext context = context(delete.entity(), delete.table(), delete.where());
        DeleteBuilder builder = SQLBuilder.delete(delete.table()).where(condition(context));
        return generate(delete, context, builder);
    }

    public TranslatedUpdate translate(ResolvedUpdate update) {
        SelectTranslatorContext context = context(update.entity(), update.table(), update.where());
        UpdateBuilder builder = SQLBuilder.update(update.table());
        for (Map.Entry<CompiledColumn, Object> entry : update.values().entrySet()) {
            CompiledColumn column = entry.getKey();
            builder.set(SQLBuilder.column(column.name()).attribute(column)
                    .eq(SQLBuilder.value(entry.getValue()).attribute(column)));
        }
        builder.where(condition(context));
        return generate(update, context, builder);
    }

    /**
     * Translates an insert of the rows of a select, whose columns match the columns of the insert table.
     */
    public TranslatedUpdate translate(ResolvedInsertSelect insert) {
        SelectTranslatorContext context =
                new SelectTranslatorContext(insert.select(), database, mapping, null);
        context.translate();

        SQLAppendable buffer = new DefaultSQLAppendable(quotes(insert));
        new TableNode(insert.table(), null).append(buffer.append("INSERT INTO"), context);
        String separator = " (";
        for (CompiledColumn column : insert.table().columns()) {
            buffer.append(separator).appendQuoted(column.name());
            separator = ", ";
        }
        return new TranslatedUpdate(insert, buffer.append(") ").getSql() + context.getFinalSQL(),
                context.getBindings().toArray(new PSParameter[0]));
    }

    /**
     * Returns the tables and columns that the qualifier of an update or delete reads, not counting the updated table
     * itself, unless it is also used in a subquery.
     */
    public Reads reads(ResolvedQuery query) {
        SelectTranslatorContext context = switch (query) {
            case ResolvedDelete delete -> context(delete.entity(), delete.table(), delete.where());
            case ResolvedUpdate update -> context(update.entity(), update.table(), update.where());
            default -> throw new IllegalArgumentException("Not an update or delete: " + query);
        };

        Reads reads = new Reads(new HashSet<>(), new HashSet<>());
        NodeBuilder condition = condition(context);
        if (condition != null) {
            collectReads(condition.build(), reads);
        }
        return reads;
    }

    private static void collectReads(Node node, Reads reads) {
        if (node instanceof TableNode table && table.getTable() != null) {
            reads.tables().add(table.getTable());
        } else if (node instanceof ColumnNode column && column.getAttribute() != null) {
            reads.columns().add(column.getAttribute());
        }

        for (int i = 0; i < node.getChildrenCount(); i++) {
            collectReads(node.getChild(i), reads);
        }
    }

    /**
     * The tables and columns read by a statement.
     */
    public record Reads(Set<CompiledTable> tables, Set<CompiledColumn> columns) {
    }

    /**
     * Translates the qualifier, up to the point where the joined tables are known. The columns of the root table are
     * prefixed with the table name, as not every database supports an alias in DELETE and UPDATE.
     */
    private SelectTranslatorContext context(CompiledEntity entity, CompiledTable table, Expression where) {
        SelectTranslatorContext context = tryContext(entity, table, where);

        // a join that preserves the root rows can't be expressed as a join condition with the outer table, so the
        // subquery must start from the root table
        return hasRootOuterJoin(context)
                ? tryContext(entity, table, ExpressionFactory.exists(sameRow(entity, table, where)))
                : context;
    }

    private SelectTranslatorContext tryContext(CompiledEntity entity, CompiledTable table, Expression where) {
        // TODO: asymmetry - a delete or an update has to pose as a select here, as the qualifier translators only work
        //  with SelectTranslatorContext. Extract the part of it that a qualifier needs (the root, the table tree, the
        //  path aliases, the path and qualifier translators) to a context shared by all the statements.
        ResolvedSelect.Builder select = ResolvedSelect.builder().where(where);
        if (entity != null) {
            select.entityName(entity.name());
        } else {
            select.table(table);
        }

        SelectTranslatorContext context =
                new SelectTranslatorContext(select.build(mapping), database, mapping, null, table.name());
        new QualifierTranslationStage().perform(context);
        new TableTreeQualifierStage().perform(context);
        return context;
    }

    private static ObjectSelect<?> sameRow(CompiledEntity entity, CompiledTable table, Expression where) {
        if (table.primaryKey().isEmpty()) {
            throw new CayenneRuntimeException(
                    "Can't use an outer join in a qualifier: table '%s' has no primary key", table.name());
        }

        ObjectSelect<?> select = ObjectSelect.of()
                .entityName(entity != null ? entity.name() : "db:" + table.name())
                .where(where);
        for (CompiledColumn pk : table.primaryKey()) {
            Expression path = ExpressionFactory.dbPathExp(pk.name());
            select.and(ExpressionFactory.matchExp(path, ExpressionFactory.enclosingObjectExp(path)));
        }
        return select;
    }

    private static boolean hasRootOuterJoin(SelectTranslatorContext context) {
        for (TableTreeNode node : joinedNodes(context)) {
            if (node.getJoinType() == JoinType.LEFT_OUTER && node.getAttributePath().length() == 1) {
                return true;
            }
        }
        return false;
    }

    private static List<TableTreeNode> joinedNodes(SelectTranslatorContext context) {
        List<TableTreeNode> nodes = new ArrayList<>();
        context.getTableTree().visit(node -> {
            if (node.getRelationship() != null) {
                nodes.add(node);
            }
        });
        return nodes;
    }

    private static NodeBuilder condition(SelectTranslatorContext context) {
        Node qualifier = context.getQualifierNode();
        List<TableTreeNode> joined = joinedNodes(context);
        if (joined.isEmpty()) {
            return qualifier != null ? SQLBuilder.node(qualifier) : null;
        }

        // the tables related to the root table are joined with it in WHERE, as Derby doesn't allow the columns of the
        // outer query in the join conditions
        SelectBuilder subquery = SQLBuilder.select(SQLBuilder.text(" 1"));
        ExpressionNodeBuilder where = null;
        for (TableTreeNode first : joined) {
            if (first.getAttributePath().length() > 1) {
                continue;
            }

            if (where != null) {
                subquery.from(SQLBuilder.text(","));
            }
            subquery.from(SQLBuilder.table(first.getEntity()).as(first.getTableAlias()));
            NodeBuilder firstJoin = TableTreeStage.getJoinExpression(context, first);
            where = where == null ? SQLBuilder.exp(firstJoin) : where.and(firstJoin);

            for (TableTreeNode node : joined) {
                if (node.getAttributePath().length() > 1
                        && node.getAttributePath().first().equals(first.getAttributePath().first())) {
                    NodeBuilder table = SQLBuilder.table(node.getEntity()).as(node.getTableAlias());
                    subquery.from(TableTreeStage.getJoin(node, table)
                            .on(TableTreeStage.getJoinExpression(context, node)));
                }
            }
        }

        subquery.where(qualifier != null
                ? where.and(SQLBuilder.node(qualifier))
                : where);
        return SQLBuilder.exists(subquery);
    }

    private TranslatedUpdate generate(ResolvedQuery query, SelectTranslatorContext context, NodeBuilder builder) {
        Node node = database.getSqlTreeProcessor().process(builder.build());
        SQLGenerationVisitor visitor = new SQLGenerationVisitor(new DefaultSQLAppendable(quotes(query)), context);
        node.visit(visitor);
        return new TranslatedUpdate(query, visitor.getSQLString(), context.getBindings().toArray(new PSParameter[0]));
    }

    private IdentifierQuotes quotes(ResolvedQuery query) {
        CompiledDataMap map = query.dataMap();
        return map != null && map.quotingSQLIdentifiers() ? database.getIdentifierQuotes() : IdentifierQuotes.NONE;
    }
}
