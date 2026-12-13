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

package org.apache.cayenne.db.firebird;

import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.List;

/**
 * The DDL generator of Firebird.
 *
 * @since 6.0
 */
public class FirebirdDDLGenerator extends GenericDDLGenerator {

    public FirebirdDDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
    }

    private static final String NCHAR_SUFFIX = " CHARACTER SET UNICODE_FSS";

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
            NativeColumnType.of(Types.ARRAY, "BLOB"),
            NativeColumnType.of(Types.BIGINT, "BIGINT"),
            NativeColumnType.of(Types.BINARY, "BLOB"),
            NativeColumnType.of(Types.BIT, "SMALLINT"),
            NativeColumnType.of(Types.BLOB, "BLOB"),
            NativeColumnType.of(Types.BOOLEAN, "SMALLINT"),
            NativeColumnType.of(Types.CHAR, "VARCHAR"),
            NativeColumnType.of(Types.CLOB, "BLOB SUB_TYPE TEXT"),
            NativeColumnType.of(Types.DATALINK, "BLOB"),
            NativeColumnType.of(Types.DATE, "DATE"),
            NativeColumnType.of(Types.DECIMAL, "DECIMAL"),
            NativeColumnType.of(Types.DOUBLE, "DOUBLE PRECISION"),
            NativeColumnType.of(Types.FLOAT, "DOUBLE PRECISION"),
            NativeColumnType.of(Types.INTEGER, "INTEGER"),
            NativeColumnType.of(Types.JAVA_OBJECT, "BLOB"),
            NativeColumnType.of(Types.LONGNVARCHAR, "BLOB SUB_TYPE TEXT"),
            NativeColumnType.of(Types.LONGVARBINARY, "BLOB"),
            NativeColumnType.of(Types.LONGVARCHAR, "BLOB SUB_TYPE TEXT"),
            NativeColumnType.of(Types.NCHAR, "CHAR CHARACTER SET UNICODE_FSS"),
            NativeColumnType.of(Types.NCLOB, "BLOB SUB_TYPE TEXT"),
            NativeColumnType.of(Types.NUMERIC, "DECIMAL"),
            NativeColumnType.of(Types.NVARCHAR, "VARCHAR CHARACTER SET UNICODE_FSS"),
            NativeColumnType.of(Types.OTHER, "BLOB"),
            NativeColumnType.of(Types.REAL, "REAL"),
            NativeColumnType.of(Types.REF, "BLOB"),
            NativeColumnType.of(Types.SMALLINT, "SMALLINT"),
            NativeColumnType.of(Types.STRUCT, "BLOB"),
            NativeColumnType.of(Types.TIME, "TIME"),
            NativeColumnType.of(Types.TIMESTAMP, "TIMESTAMP"),
            NativeColumnType.of(Types.TINYINT, "SMALLINT"),
            NativeColumnType.of(Types.VARBINARY, "BLOB"),
            NativeColumnType.of(Types.VARCHAR, "VARCHAR"),
        };
    }

    protected String columnDefinition(CompiledColumn column) {
        StringBuilder sqlBuffer = new StringBuilder();
        String type = preferredNativeColumnType(column).nativeType();
        String length = sizeAndScale(column, column.maxLength());

        IdentifierQuotes quotes = column.table().map().quotingSQLIdentifiers()
                ? identifierQuotes()
                : IdentifierQuotes.NONE;
        quotes.appendStart(sqlBuffer);
        sqlBuffer.append(column.name());
        quotes.appendEnd(sqlBuffer);
        sqlBuffer.append(' ');

        int suffixIndex = type.indexOf(NCHAR_SUFFIX);
        if (!length.isEmpty() && suffixIndex > 0) {
            sqlBuffer.append(type.substring(0, suffixIndex)).append(length).append(NCHAR_SUFFIX);
        } else {
            sqlBuffer.append(type).append(" ").append(length);
        }

        sqlBuffer.append(column.isMandatory() ? " NOT NULL" : "");

        return sqlBuffer.toString();
    }

    @Override
    public List<String> modifyTableAddColumn(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ADD " + quotes.quoted(column.name()) + " "
                + columnType(column));
    }

    @Override
    public List<String> modifyTableDropColumn(CompiledTable table, String columnName) {
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " DROP " + quotes.quoted(columnName));
    }
}
