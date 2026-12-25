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

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.db.DDLGenerator;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.exp.Expression;
import org.apache.cayenne.exp.ExpressionFactory;
import org.apache.cayenne.exp.property.Property;
import org.apache.cayenne.exp.property.PropertyFactory;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Manages the temporary tables that keep the primary keys of the rows processed by an {@link ObjectDeleteAction}. Must
 * be used within a transaction, as the tables are private to the connection.
 */
class TemporaryTables {

    private static final Logger LOGGER = LoggerFactory.getLogger(TemporaryTables.class);

    private final Database database;
    private final DDLGenerator ddlGenerator;
    private final String operation;
    private final String reason;
    private final String namePrefix;
    private final List<CompiledTable> tables;

    /**
     * @param operation a description of the failed operation for the exception thrown if the tables are not supported
     * @param reason    a description of why the operation needs the tables
     */
    TemporaryTables(Database database, String operation, String reason, String namePrefix) {
        this.database = database;
        this.ddlGenerator = database.getDDLGenerator();
        this.operation = operation;
        this.reason = reason;
        this.namePrefix = namePrefix;
        this.tables = new ArrayList<>();
    }

    /**
     * Creates a temporary table with the primary key columns of the source table.
     */
    CompiledTable create(CompiledTable source) {
        CompiledTable table = CompiledTable.ofPrimaryKeys(source, ddlGenerator.temporaryTableSchema(), name(source));
        try {
            run(ddlGenerator.createTemporaryTable(table));
        } catch (UnsupportedOperationException e) {
            throw new CayenneRuntimeException("%s: %s, and the database doesn't support temporary tables", e,
                    operation, reason);
        } catch (SQLException e) {
            throw new CayenneRuntimeException("%s: error creating a temporary table. It is needed, because %s", e,
                    operation, reason);
        }
        tables.add(table);
        return table;
    }

    // some databases don't drop the tables, but use them again within the connection, so the name must be different for
    // every set of columns
    private String name(CompiledTable source) {
        String columns = source.primaryKey().stream()
                .map(c -> c.name() + ":" + c.jdbcType() + ":" + c.maxLength() + ":" + c.precision() + ":" + c.scale())
                .collect(Collectors.joining(","));
        return ddlGenerator.temporaryTablePrefix() + namePrefix + (tables.size() + 1)
                + "_" + Integer.toHexString(columns.hashCode()).toUpperCase();
    }

    /**
     * Drops all the created tables. Never throws, to not hide the original exception if the operation has failed.
     */
    void drop() {
        for (CompiledTable table : tables.reversed()) {
            try {
                run(ddlGenerator.dropTemporaryTable(table));
            } catch (SQLException e) {
                // expected after a failure on the databases that don't run anything in a failed transaction. Those drop
                // the table on rollback
                LOGGER.debug("Error dropping temporary table '{}'", table.name(), e);
            }
        }
        tables.clear();
    }

    /**
     * Returns a subquery of the keys equal to the primary key of a row of the enclosing query.
     */
    ObjectSelect<?> sameKeys(CompiledTable keys) {
        ObjectSelect<?> select = new KeysSelect(keys);
        for (CompiledColumn key : keys.primaryKey()) {
            Expression path = ExpressionFactory.dbPathExp(key.name());
            select.and(ExpressionFactory.matchExp(path, ExpressionFactory.enclosingObjectExp(path)));
        }
        return select;
    }

    /**
     * Makes the query of the source table return the values for the columns of its temporary table.
     */
    ObjectSelect<?> selectKeys(ObjectSelect<?> select, CompiledTable source) {
        Property<?>[] columns = source.primaryKey().stream()
                .map(c -> PropertyFactory.createBase(ExpressionFactory.dbPathExp(c.name()), null))
                .toArray(Property[]::new);
        return select.columns(columns).distinct();
    }

    private void run(List<String> sqls) throws SQLException {
        try (Connection connection = database.getDataSource().getConnection()) {
            // not a PreparedStatement, as SQL Server drops the tables it creates right after the execution
            try (Statement statement = connection.createStatement()) {
                for (String sql : sqls) {
                    database.getSqlLogger().logMessage(sql);
                    statement.execute(sql);
                }
            }
        }
    }

    /**
     * A query of a temporary table, that is not a part of the mapping.
     */
    private static class KeysSelect extends ObjectSelect<Object> {

        private final CompiledTable keys;

        KeysSelect(CompiledTable keys) {
            this.keys = keys;
        }

        @Override
        public ResolvedSelect resolve(CompiledMapping mapping) {
            return ResolvedSelect.builder().source(this).table(keys).where(where).build(mapping);
        }
    }
}
