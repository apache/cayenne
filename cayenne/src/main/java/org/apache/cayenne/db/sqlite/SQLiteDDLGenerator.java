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

package org.apache.cayenne.db.sqlite;

import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledJoin;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.Collection;
import java.util.List;

/**
 * The DDL generator of SQLite.
 *
 * @since 6.0
 */
public class SQLiteDDLGenerator extends GenericDDLGenerator {

    public SQLiteDDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
    }

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
            NativeColumnType.of(Types.ARRAY, "ARRAY"),
            NativeColumnType.of(Types.BIGINT, "BIGINT"),
            NativeColumnType.of(Types.BINARY, "BINARY"),
            NativeColumnType.of(Types.BIT, "INTEGER"),
            NativeColumnType.of(Types.BLOB, "BLOB"),
            NativeColumnType.of(Types.BOOLEAN, "INTEGER"),
            NativeColumnType.of(Types.CHAR, "CHAR"),
            NativeColumnType.of(Types.CLOB, "CLOB"),
            NativeColumnType.of(Types.DATALINK, "DATALINK"),
            NativeColumnType.of(Types.DATE, "DATE"),
            NativeColumnType.of(Types.DECIMAL, "DECIMAL"),
            NativeColumnType.of(Types.DOUBLE, "DOUBLE"),
            NativeColumnType.of(Types.FLOAT, "REAL"),
            NativeColumnType.of(Types.INTEGER, "INTEGER"),
            NativeColumnType.of(Types.JAVA_OBJECT, "JAVA_OBJECT"),
            NativeColumnType.of(Types.LONGNVARCHAR, "LONGNVARCHAR"),
            NativeColumnType.of(Types.LONGVARBINARY, "LONGVARBINARY"),
            NativeColumnType.of(Types.LONGVARCHAR, "LONGVARCHAR"),
            NativeColumnType.of(Types.NCHAR, "NCHAR"),
            NativeColumnType.of(Types.NCLOB, "TEXT"),
            NativeColumnType.of(Types.NUMERIC, "NUMERIC"),
            NativeColumnType.of(Types.NVARCHAR, "NVARCHAR"),
            NativeColumnType.of(Types.OTHER, "OTHER"),
            NativeColumnType.of(Types.REAL, "REAL"),
            NativeColumnType.of(Types.REF, "REF"),
            NativeColumnType.of(Types.SMALLINT, "SMALLINT"),
            NativeColumnType.of(Types.SQLXML, "TEXT"),
            NativeColumnType.of(Types.STRUCT, "STRUCT"),
            NativeColumnType.of(Types.TIME, "TIME"),
            NativeColumnType.of(Types.TIMESTAMP, "TIMESTAMP"),
            NativeColumnType.of(Types.TINYINT, "TINYINT"),
            NativeColumnType.of(Types.VARBINARY, "VARBINARY"),
            NativeColumnType.of(Types.VARCHAR, "VARCHAR"),
        };
    }

    @Override
    public List<String> modifyTableAddFkConstraint(CompiledJoin join) {
        return List.of();
    }

    @Override
    public List<String> modifyTableAddUniqueConstraint(CompiledTable source, Collection<CompiledColumn> columns) {
        // TODO: andrus 10/9/2007 - only ALTER TABLE ADD CONSTRAINT is not supported,
        // presumably there's some other syntax (a part of CREATE TABLE?) that would
        // create a unique constraint.
        return List.of();
    }

    /**
     * Appends AUTOINCREMENT clause to the column definition for generated columns.
     */
    @Override
    protected String columnDefinition(CompiledColumn column) {
        StringBuilder sqlBuffer = new StringBuilder(super.columnDefinition(column));
        CompiledTable table = column.table();
        if (column.isGenerated()
                && column.isPrimaryKey()
                && table.primaryKey().size() == 1) {
            sqlBuffer.append(" PRIMARY KEY AUTOINCREMENT");
        }

        return sqlBuffer.toString();
    }

    @Override
    protected void createTableAppendPKClause(StringBuilder sqlBuffer, CompiledTable table) {

        // do not append " PRIMARY KEY () " for single column generated primary key
        if (table.primaryKey().size() == 1) {
            CompiledColumn column = table.primaryKey().getFirst();
            if (column.isGenerated()) {
                return;
            }
        }

        super.createTableAppendPKClause(sqlBuffer, table);
    }

    @Override
    public List<String> createTemporaryTable(CompiledTable table) {
        return createTemporaryTable(table, "CREATE TEMPORARY TABLE", true, "");
    }

    @Override
    public List<String> dropTemporaryTable(CompiledTable table) {
        return dropTable(table);
    }
}
