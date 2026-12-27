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

package org.apache.cayenne.db.sqlserver;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The DDL generator of SQLServer.
 *
 * @since 6.0
 */
public class SQLServerDDLGenerator extends GenericDDLGenerator {

    public SQLServerDDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
    }

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
            NativeColumnType.of(Types.BIGINT, "bigint"),
            NativeColumnType.of(Types.BINARY, "binary"),
            NativeColumnType.of(Types.BIT, "bit"),
            NativeColumnType.of(Types.BLOB, "image"),
            NativeColumnType.of(Types.BOOLEAN, "bit"),
            NativeColumnType.of(Types.CHAR, "char"),
            NativeColumnType.of(Types.CHAR, "varchar(max)").asUnconstrained(),
            NativeColumnType.of(Types.CLOB, "text"),
            NativeColumnType.of(Types.DATE, "date"),
            NativeColumnType.of(Types.DECIMAL, "decimal"),
            NativeColumnType.of(Types.DOUBLE, "double precision"),
            NativeColumnType.of(Types.FLOAT, "float"),
            NativeColumnType.of(Types.INTEGER, "int"),
            NativeColumnType.of(Types.LONGNVARCHAR, "ntext"),
            NativeColumnType.of(Types.LONGVARBINARY, "image"),
            NativeColumnType.of(Types.LONGVARCHAR, "text"),
            NativeColumnType.of(Types.NCHAR, "nchar"),
            NativeColumnType.of(Types.NCHAR, "nvarchar(max)").asUnconstrained(),
            NativeColumnType.of(Types.NCLOB, "ntext"),
            NativeColumnType.of(Types.NUMERIC, "numeric"),
            NativeColumnType.of(Types.NVARCHAR, "nvarchar"),
            NativeColumnType.of(Types.NVARCHAR, "nvarchar(max)").asUnconstrained(),
            NativeColumnType.of(Types.REAL, "real"),
            NativeColumnType.of(Types.ROWID, "ROWID"),
            NativeColumnType.of(Types.SMALLINT, "smallint"),
            NativeColumnType.of(Types.SQLXML, "xml"),
            NativeColumnType.of(Types.TIME, "time"),
            NativeColumnType.of(Types.TIMESTAMP, "datetime"),
            NativeColumnType.of(Types.TINYINT, "tinyint"),
            NativeColumnType.of(Types.VARBINARY, "varbinary"),
            NativeColumnType.of(Types.VARCHAR, "varchar"),
            NativeColumnType.of(Types.VARCHAR, "varchar(max)").asUnconstrained(),
        };
    }

    /**
     * Returns the word "go".
     */
    @Override
    public String batchTerminator() {
        return "go";
    }

    /**
     * Overrides super implementation to correctly set up identity columns.
     */
    @Override
    protected String columnDefinition(CompiledColumn column) {
        StringBuilder sqlBuffer = new StringBuilder(super.columnDefinition(column));

        if (column.isGenerated()) {
            // current limitation - we don't allow to set identity parameters...
            sqlBuffer.append(" IDENTITY (1, 1)");
        }

        return sqlBuffer.toString();
    }

    /**
     * Generates DDL to create unique index that allows multiple NULL values to comply with ANSI SQL,
     * that is default behaviour for other RDBMS.
     * <br>
     * Example:
     * <pre>
     * {@code
     * CREATE UNIQUE NONCLUSTERED INDEX _idx_entity_attribute
     * ON entity(attribute)
     * WHERE attribute IS NOT NULL
     * }
     * </pre>
     *
     * @param source  entity for the index
     * @param columns source columns for the index
     * @return DDL to create unique index
     * @since 4.2.1
     */
    @Override
    public List<String> modifyTableAddUniqueConstraint(CompiledTable source, Collection<CompiledColumn> columns) {
        if (columns == null || columns.isEmpty()) {
            throw new CayenneRuntimeException("Can't create UNIQUE constraint - no columns specified.");
        }

        IdentifierQuotes quotes = source.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;

        return List.of("CREATE UNIQUE NONCLUSTERED INDEX " + uniqueIndexName(source, columns) + " ON " +
                quotes.quotedFQN(source) +
                "(" +
                columns.stream().map(c -> quotes.quoted(c.name())).collect(Collectors.joining(", ")) +
                ") WHERE " +
                columns.stream().map(c -> quotes.quoted(c.name()))
                        .map(n -> n + " IS NOT NULL")
                        .collect(Collectors.joining(" AND ")));
    }

    private String uniqueIndexName(CompiledTable source, Collection<CompiledColumn> columns) {
        return "_idx_unique_"
                + source.name().replace(' ', '_').toLowerCase()
                + "_"
                + columns.stream()
                .map(CompiledColumn::name)
                .map(String::toLowerCase)
                .map(n -> n.replace(' ', '_'))
                .collect(Collectors.joining("_"));
    }

    @Override
    public List<String> modifyTableAddColumn(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        // http://msdn2.microsoft.com/en-us/library/ms190273.aspx
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ADD " + quotes.quoted(column.name()) + " "
                + columnType(column));
    }

    @Override
    public List<String> modifyColumnType(CompiledColumn original, CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER COLUMN " + quotes.quoted(column.name())
                + " " + columnType(column));
    }

    @Override
    public List<String> modifyColumnNullable(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER COLUMN " + columnDefinition(column));
    }

    @Override
    public List<String> modifyColumnGenerated(CompiledColumn column) {
        // IDENTITY can't be added to or dropped from an existing column
        return List.of();
    }

    @Override
    public String temporaryTablePrefix() {
        return "#";
    }

    @Override
    public List<String> createTemporaryTable(CompiledTable table) {
        return createTemporaryTable(table, "CREATE TABLE", true, "");
    }

    @Override
    public List<String> dropTemporaryTable(CompiledTable table) {
        return dropTable(table);
    }
}
