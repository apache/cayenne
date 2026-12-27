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

package org.apache.cayenne.db.derby;

import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.List;

/**
 * The DDL generator of Derby.
 *
 * @since 6.0
 */
public class DerbyDDLGenerator extends GenericDDLGenerator {

    public DerbyDDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
    }

    static final String FOR_BIT_DATA_SUFFIX = " FOR BIT DATA";

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
            NativeColumnType.of(Types.ARRAY, "ARRAY"),
            NativeColumnType.of(Types.BIGINT, "BIGINT"),
            NativeColumnType.of(Types.BINARY, "CHAR FOR BIT DATA"),
            NativeColumnType.of(Types.BIT, "SMALLINT"),
            NativeColumnType.of(Types.BLOB, "BLOB"),
            NativeColumnType.of(Types.BOOLEAN, "BOOLEAN"),
            NativeColumnType.of(Types.CHAR, "CHAR"),
            NativeColumnType.of(Types.CLOB, "CLOB"),
            NativeColumnType.of(Types.DATALINK, "DATALINK"),
            NativeColumnType.of(Types.DATE, "DATE"),
            NativeColumnType.of(Types.DECIMAL, "DECIMAL"),
            NativeColumnType.of(Types.DOUBLE, "DOUBLE PRECISION"),
            NativeColumnType.of(Types.FLOAT, "DOUBLE PRECISION"),
            NativeColumnType.of(Types.INTEGER, "INTEGER"),
            NativeColumnType.of(Types.JAVA_OBJECT, "JAVA_OBJECT"),
            NativeColumnType.of(Types.LONGNVARCHAR, "LONG VARCHAR"),
            NativeColumnType.of(Types.LONGVARBINARY, "LONG VARCHAR FOR BIT DATA"),
            NativeColumnType.of(Types.LONGVARCHAR, "LONG VARCHAR"),
            NativeColumnType.of(Types.NCHAR, "CHAR"),
            NativeColumnType.of(Types.NCLOB, "CLOB"),
            NativeColumnType.of(Types.NUMERIC, "DECIMAL"),
            NativeColumnType.of(Types.NVARCHAR, "VARCHAR"),
            NativeColumnType.of(Types.OTHER, "OTHER"),
            NativeColumnType.of(Types.REAL, "REAL"),
            NativeColumnType.of(Types.REF, "REF"),
            NativeColumnType.of(Types.SMALLINT, "SMALLINT"),
            NativeColumnType.of(Types.STRUCT, "STRUCT"),
            NativeColumnType.of(Types.TIME, "TIME"),
            NativeColumnType.of(Types.TIMESTAMP, "TIMESTAMP"),
            NativeColumnType.of(Types.TINYINT, "SMALLINT"),
            NativeColumnType.of(Types.VARBINARY, "VARCHAR FOR BIT DATA"),
            NativeColumnType.of(Types.VARCHAR, "VARCHAR"),
        };
    }

    /**
     * Appends SQL for column creation to CREATE TABLE buffer. Only change for Derby is
     * that " NULL" is not supported.
     *
     * @since 1.2
     */
    @Override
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

        // assemble...
        // note that max length for types like XYZ FOR BIT DATA must be entered in the
        // middle of type name, e.g. VARCHAR (100) FOR BIT DATA.
        int suffixIndex = type.indexOf(FOR_BIT_DATA_SUFFIX);
        if (!length.isEmpty() && suffixIndex > 0) {
            sqlBuffer.append(type.substring(0, suffixIndex)).append(length).append(FOR_BIT_DATA_SUFFIX);
        } else {
            sqlBuffer.append(type).append(" ").append(length);
        }

        if (column.isMandatory()) {
            sqlBuffer.append(" NOT NULL");
        }

        if (column.isGenerated()) {
            sqlBuffer.append(" GENERATED BY DEFAULT AS IDENTITY");
        }

        return sqlBuffer.toString();
    }

    @Override
    protected boolean typeSupportsLength(int type) {
        // "BLOB" and "CLOB" type support length. default length is 1M.
        switch (type) {
            case Types.BLOB:
            case Types.CLOB:
            case Types.NCLOB:
                return true;
            default:
                return super.typeSupportsLength(type);
        }
    }

    /**
     * @since 5.0
     */
    @Override
    protected boolean typeSupportsScale(int type) {
        return type != Types.TIME && super.typeSupportsScale(type);
    }

    @Override
    public List<String> modifyColumnType(CompiledColumn original, CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        // http://db.apache.org/derby/manuals/reference/sqlj26.html
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER " + quotes.quoted(column.name())
                + " SET DATA TYPE " + columnType(column));
    }

    @Override
    public List<String> modifyColumnNullable(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER COLUMN " + quotes.quoted(column.name())
                + (column.isMandatory() ? " NOT NULL" : " NULL"));
    }

    @Override
    public List<String> modifyColumnGenerated(CompiledColumn column) {
        // identity can't be added to or dropped from an existing column
        return List.of();
    }

    @Override
    public List<String> modifyTableDropFkConstraint(CompiledTable table, String fkName) {
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " DROP CONSTRAINT \"" + fkName + "\"");
    }

    @Override
    public List<String> modifyTableDropPrimaryKey(CompiledTable table, String pkName) {
        IdentifierQuotes quotes = quotes(table);
        if (pkName == null) {
            return List.of();
        }

        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " DROP CONSTRAINT \"" + pkName + "\"");
    }

    @Override
    public String temporaryTableSchema() {
        return "SESSION";
    }

    @Override
    public List<String> createTemporaryTable(CompiledTable table) {
        return createTemporaryTable(
                table, "DECLARE GLOBAL TEMPORARY TABLE", false, "ON COMMIT PRESERVE ROWS NOT LOGGED");
    }

    @Override
    public List<String> dropTemporaryTable(CompiledTable table) {
        return dropTable(table);
    }
}
