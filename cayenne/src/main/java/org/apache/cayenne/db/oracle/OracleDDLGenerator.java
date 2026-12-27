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

package org.apache.cayenne.db.oracle;

import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.List;

/**
 * The DDL generator of Oracle.
 *
 * @since 6.0
 */
public class OracleDDLGenerator extends GenericDDLGenerator {

    public OracleDDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
        // VARCHAR2 standard maximum, used for an unconstrained character column
        this.defaultCharColumnLength = 4000;
    }

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
            NativeColumnType.of(Types.BIGINT, "NUMBER"),
            NativeColumnType.of(Types.BINARY, "RAW"),
            NativeColumnType.of(Types.BIT, "INTEGER"),
            NativeColumnType.of(Types.BLOB, "BLOB"),
            NativeColumnType.of(Types.BOOLEAN, "INTEGER"),
            NativeColumnType.of(Types.CHAR, "CHAR"),
            NativeColumnType.of(Types.CLOB, "CLOB"),
            NativeColumnType.of(Types.DATE, "DATE"),
            NativeColumnType.of(Types.DECIMAL, "DECIMAL"),
            NativeColumnType.of(Types.DOUBLE, "NUMBER"),
            NativeColumnType.of(Types.FLOAT, "FLOAT"),
            NativeColumnType.of(Types.INTEGER, "INTEGER"),
            NativeColumnType.of(Types.LONGNVARCHAR, "NCLOB"),
            NativeColumnType.of(Types.LONGVARBINARY, "LONG RAW"),
            NativeColumnType.of(Types.LONGVARCHAR, "LONG VARCHAR"),
            NativeColumnType.of(Types.NCHAR, "NCHAR"),
            NativeColumnType.of(Types.NCLOB, "NCLOB"),
            NativeColumnType.of(Types.NUMERIC, "NUMBER"),
            NativeColumnType.of(Types.NVARCHAR, "NVARCHAR2"),
            NativeColumnType.of(Types.REAL, "NUMBER"),
            NativeColumnType.of(Types.ROWID, "ROWID"),
            NativeColumnType.of(Types.SMALLINT, "SMALLINT"),
            NativeColumnType.of(Types.SQLXML, "XMLType"),
            NativeColumnType.of(Types.TIME, "DATE"),
            NativeColumnType.of(Types.TIMESTAMP, "TIMESTAMP"),
            NativeColumnType.of(Types.TINYINT, "SMALLINT"),
            NativeColumnType.of(Types.VARBINARY, "RAW"),
            NativeColumnType.of(Types.VARCHAR, "VARCHAR2"),
        };
    }

    /**
     * Returns a query string to drop a table corresponding to <code>ent</code>
     * DbEntity. Changes superclass behavior to drop all related foreign key
     * constraints.
     *
     * @since 3.0
     */
    @Override
    public List<String> dropTable(CompiledTable table) {
        IdentifierQuotes quotes = table.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;
        StringBuilder buf = new StringBuilder("DROP TABLE ");
        quotes.appendFQN(buf, table);
        buf.append(" CASCADE CONSTRAINTS");
        return List.of(buf.toString());
    }

    /**
     * @since 5.0
     */
    @Override
    protected boolean typeSupportsScale(int type) {
        return type != Types.TIME && super.typeSupportsScale(type);
    }

    @Override
    public List<String> modifyTableAddColumn(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ADD " + quotes.quoted(column.name()) + " "
                + columnType(column));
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

    @Override
    public String temporaryTablePrefix() {
        // required by the default DB configuration
        return "ORA$PTT_";
    }

    /**
     * Uses private temporary tables, available since Oracle 18c. Unlike the global ones, creating them doesn't commit
     * the transaction. They can't have a primary key.
     */
    @Override
    public List<String> createTemporaryTable(CompiledTable table) {
        return createTemporaryTable(
                table, "CREATE PRIVATE TEMPORARY TABLE", false, "ON COMMIT DROP DEFINITION");
    }

    @Override
    public List<String> dropTemporaryTable(CompiledTable table) {
        return List.of("DROP TABLE " + quotes(table).quotedFQN(table));
    }
}
