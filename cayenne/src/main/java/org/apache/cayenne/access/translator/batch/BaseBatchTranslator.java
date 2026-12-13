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

package org.apache.cayenne.access.translator.batch;

import org.apache.cayenne.access.jdbc.PSBatchParameter;
import org.apache.cayenne.access.jdbc.PSParameter;
import org.apache.cayenne.access.sqlbuilder.DefaultSQLAppendable;
import org.apache.cayenne.access.sqlbuilder.ExpressionNodeBuilder;
import org.apache.cayenne.access.sqlbuilder.NodeBuilder;
import org.apache.cayenne.access.sqlbuilder.SQLBuilder;
import org.apache.cayenne.access.sqlbuilder.SQLGenerationVisitor;
import org.apache.cayenne.access.sqlbuilder.sqltree.Node;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.TranslatedBatch;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.query.resolved.BatchRow;
import org.apache.cayenne.query.resolved.ResolvedBatch;

import java.util.List;

/**
 * @param <T> type of the batch query to translate
 * @since 4.2
 */
public abstract class BaseBatchTranslator<T extends ResolvedBatch> implements BatchTranslator<T> {

    @Override
    public TranslatedBatch translate(T batch, Database database) {
        BatchTranslatorContext<T> context = new BatchTranslatorContext<>(batch, database);

        String sql = createSql(context);
        PSBatchParameter[] bindings = createBindings(context);

        return new TranslatedBatch(batch, sql, bindings);
    }

    protected abstract String createSql(BatchTranslatorContext<T> context);

    protected PSBatchParameter[] createBindings(BatchTranslatorContext<T> context) {
        int[] rowValueIndexes = createRowValueIndexes(context);
        T batch = context.getQuery();
        List<BatchRow> rows = batch.rows();

        PSBatchParameter[] bindings = new PSBatchParameter[context.getBindings().size()];
        int j = 0;
        for (PSParameter<?> b : context.getBindings()) {
            Object[] values = new Object[rows.size()];
            for (int r = 0; r < values.length; r++) {
                values[r] = batch.value(rows.get(r), rowValueIndexes[j]);
            }
            bindings[j] = new PSBatchParameter(values, j + 1, b.psType(), b.psScale(), b.attribute());
            j++;
        }
        return bindings;
    }

    /**
     * Returns, for each PreparedStatement placeholder in the order {@link #createSql(BatchTranslatorContext)} emits
     * them, the index of the {@link BatchRow} value that feeds it.
     */
    protected abstract int[] createRowValueIndexes(BatchTranslatorContext<T> context);

    protected String doTranslate(BatchTranslatorContext<T> context, NodeBuilder nodeBuilder) {
        Node node = context.getDatabase().getSqlTreeProcessor().process(nodeBuilder.build());

        CompiledDataMap dataMap = context.getQuery().dataMap();
        IdentifierQuotes quotes = dataMap != null && dataMap.quotingSQLIdentifiers()
                ? context.getDatabase().getIdentifierQuotes()
                : IdentifierQuotes.NONE;
        DefaultSQLAppendable buffer = new DefaultSQLAppendable(quotes);
        SQLGenerationVisitor visitor = new SQLGenerationVisitor(buffer, context);
        node.visit(visitor);

        return visitor.getSQLString();
    }

    protected abstract boolean isNullAttribute(BatchTranslatorContext<T> context, CompiledColumn column);

    protected ExpressionNodeBuilder buildQualifier(BatchTranslatorContext<T> context, List<CompiledColumn> columnList) {
        ExpressionNodeBuilder eq = null;
        for (CompiledColumn column : columnList) {
            Integer value = isNullAttribute(context, column) ? null : 1;
            ExpressionNodeBuilder next = SQLBuilder
                    .column(column.name()).attribute(column)
                    .eq(SQLBuilder.value(value).attribute(column));
            if (eq == null) {
                eq = next;
            } else {
                eq = eq.and(next);
            }
        }
        return eq;
    }
}
