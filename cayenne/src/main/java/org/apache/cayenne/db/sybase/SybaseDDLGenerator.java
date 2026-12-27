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

package org.apache.cayenne.db.sybase;

import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.List;

/**
 * The DDL generator of Sybase.
 *
 * @since 6.0
 */
public class SybaseDDLGenerator extends GenericDDLGenerator {

    public SybaseDDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
    }

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
            NativeColumnType.of(Types.BIGINT, "decimal(19,0)"),
            NativeColumnType.of(Types.BINARY, "binary"),
            NativeColumnType.of(Types.BIT, "bit"),
            NativeColumnType.of(Types.BLOB, "image"),
            NativeColumnType.of(Types.BOOLEAN, "bit"),
            NativeColumnType.of(Types.CHAR, "char"),
            NativeColumnType.of(Types.CLOB, "text"),
            NativeColumnType.of(Types.DATE, "datetime"),
            NativeColumnType.of(Types.DECIMAL, "decimal"),
            NativeColumnType.of(Types.DOUBLE, "double precision"),
            NativeColumnType.of(Types.FLOAT, "float"),
            NativeColumnType.of(Types.INTEGER, "int"),
            NativeColumnType.of(Types.LONGNVARCHAR, "text"),
            NativeColumnType.of(Types.LONGVARBINARY, "image"),
            NativeColumnType.of(Types.LONGVARCHAR, "text"),
            NativeColumnType.of(Types.NCHAR, "nchar"),
            NativeColumnType.of(Types.NCLOB, "text"),
            NativeColumnType.of(Types.NUMERIC, "numeric"),
            NativeColumnType.of(Types.NVARCHAR, "nvarchar"),
            NativeColumnType.of(Types.REAL, "real"),
            NativeColumnType.of(Types.SMALLINT, "smallint"),
            NativeColumnType.of(Types.SQLXML, "text"),
            NativeColumnType.of(Types.TIME, "datetime"),
            NativeColumnType.of(Types.TIMESTAMP, "datetime"),
            NativeColumnType.of(Types.TINYINT, "tinyint"),
            NativeColumnType.of(Types.VARBINARY, "varbinary"),
            NativeColumnType.of(Types.VARCHAR, "varchar"),
        };
    }

    /**
     * Returns word "go".
     * 
     * @since 1.0.4
     */
    @Override
    public String batchTerminator() {
        return "go";
    }

    /**
     * Overrides super implementation to correctly set up identity columns.
     *
     * @since 1.2
     * @since 4.1 moved from SQLServerDatabase to SybaseDatabase as it supports this too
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

    @Override
    public List<String> modifyTableAddColumn(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        // added as nullable, even if the column is NOT NULL
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ADD " + quotes.quoted(column.name()) + " "
                + columnType(column) + " NULL" + (column.isGenerated() ? " IDENTITY (1, 1)" : ""));
    }

    @Override
    public List<String> modifyTableDropColumn(CompiledTable table, String columnName) {
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " DROP " + quotes.quoted(columnName));
    }

    @Override
    public List<String> modifyColumnType(CompiledColumn original, CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " MODIFY " + quotes.quoted(column.name()) + " "
                + columnType(column));
    }

    @Override
    public List<String> modifyColumnNullable(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " MODIFY " + columnDefinition(column));
    }
}
