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

package org.apache.cayenne.db.h2;

import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.List;

/**
 * The DDL generator of H2.
 *
 * @since 6.0
 */
public class H2DDLGenerator extends GenericDDLGenerator {

    public H2DDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
    }

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
            NativeColumnType.of(Types.ARRAY, "ARRAY"),
            NativeColumnType.of(Types.BIGINT, "BIGINT"),
            NativeColumnType.of(Types.BINARY, "BINARY"),
            NativeColumnType.of(Types.BIT, "BIT"),
            NativeColumnType.of(Types.BLOB, "BLOB"),
            NativeColumnType.of(Types.BOOLEAN, "BOOLEAN"),
            NativeColumnType.of(Types.CHAR, "CHAR").asUnconstrained(),
            NativeColumnType.of(Types.CLOB, "CLOB"),
            NativeColumnType.of(Types.DATALINK, "DATALINK"),
            NativeColumnType.of(Types.DATE, "DATE"),
            NativeColumnType.of(Types.DECIMAL, "DECIMAL"),
            NativeColumnType.of(Types.DOUBLE, "DOUBLE"),
            NativeColumnType.of(Types.FLOAT, "FLOAT"),
            NativeColumnType.of(Types.INTEGER, "INTEGER"),
            NativeColumnType.of(Types.JAVA_OBJECT, "JAVA_OBJECT"),
            NativeColumnType.of(Types.LONGNVARCHAR, "NCLOB"),
            NativeColumnType.of(Types.LONGVARBINARY, "LONGVARBINARY"),
            NativeColumnType.of(Types.LONGVARCHAR, "CLOB"),
            NativeColumnType.of(Types.NCHAR, "NCHAR").asUnconstrained(),
            NativeColumnType.of(Types.NCLOB, "NCLOB"),
            NativeColumnType.of(Types.NUMERIC, "NUMERIC"),
            NativeColumnType.of(Types.NVARCHAR, "NVARCHAR").asUnconstrained(),
            NativeColumnType.of(Types.OTHER, "OTHER"),
            NativeColumnType.of(Types.REAL, "REAL"),
            NativeColumnType.of(Types.REF, "REF"),
            NativeColumnType.of(Types.SMALLINT, "SMALLINT"),
            NativeColumnType.of(Types.SQLXML, "NCLOB"),
            NativeColumnType.of(Types.STRUCT, "STRUCT"),
            NativeColumnType.of(Types.TIME, "TIME"),
            NativeColumnType.of(Types.TIMESTAMP, "TIMESTAMP"),
            NativeColumnType.of(Types.TINYINT, "TINYINT"),
            NativeColumnType.of(Types.VARBINARY, "VARBINARY"),
            NativeColumnType.of(Types.VARCHAR, "VARCHAR").asUnconstrained(),
        };
    }

    @Override
    protected String columnDefinition(CompiledColumn column) {
        StringBuilder sqlBuffer = new StringBuilder(super.columnDefinition(column));

        if (column.isGenerated()) {
            sqlBuffer.append(" AUTO_INCREMENT");
        }

        return sqlBuffer.toString();
    }

    @Override
    public List<String> modifyColumnType(CompiledColumn original, CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER " + quotes.quoted(column.name()) + " "
                + columnType(column));
    }

    @Override
    public List<String> modifyColumnNullable(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER COLUMN " + quotes.quoted(column.name())
                + (column.isMandatory() ? " SET NOT NULL" : " SET NULL"));
    }

    @Override
    public List<String> modifyColumnGenerated(CompiledColumn column) {
        if (!column.isGenerated()) {
            // not implemented: dropping AUTO_INCREMENT of an existing column
            return List.of();
        }

        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER COLUMN " + columnDefinition(column));
    }

    @Override
    public List<String> modifyTableDropPrimaryKey(CompiledTable table, String pkName) {
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " DROP PRIMARY KEY");
    }

    /**
     * Creates a table that stays in the connection to be used again. Dropping it would commit the transaction, while
     * "ON COMMIT DROP" and a primary key make H2 lock the metadata, blocking the other connections.
     */
    @Override
    public List<String> createTemporaryTable(CompiledTable table) {
        return createTemporaryTable(
                table, "CREATE LOCAL TEMPORARY TABLE IF NOT EXISTS", false, "TRANSACTIONAL");
    }

    @Override
    public List<String> dropTemporaryTable(CompiledTable table) {
        return List.of("DELETE FROM " + quotes(table).quotedFQN(table));
    }
}
