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

package org.apache.cayenne.db.db2;

import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The DDL generator of DB2.
 *
 * @since 6.0
 */
public class DB2DDLGenerator extends GenericDDLGenerator {

    private static final String FOR_BIT_DATA_SUFFIX = " FOR BIT DATA";

    private final boolean reorgAfterAlter;

    /**
     * @param reorgAfterAlter whether to reorganize a table after the changes that make DB2 block access to its data.
     *                        Should only be true for DB2 for Linux, UNIX and Windows, as the SQL to do that is specific
     *                        to it.
     */
    public DB2DDLGenerator(IdentifierQuotes identifierQuotes, boolean reorgAfterAlter) {
        super(identifierQuotes);
        this.reorgAfterAlter = reorgAfterAlter;
    }

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
            NativeColumnType.of(Types.ARRAY, "ARRAY"),
            NativeColumnType.of(Types.BIGINT, "BIGINT"),
            NativeColumnType.of(Types.BINARY, "CHAR FOR BIT DATA"),
            NativeColumnType.of(Types.BIT, "SMALLINT"),
            NativeColumnType.of(Types.BLOB, "BLOB"),
            NativeColumnType.of(Types.BOOLEAN, "SMALLINT"),
            NativeColumnType.of(Types.CHAR, "CHAR"),
            NativeColumnType.of(Types.CLOB, "CLOB"),
            NativeColumnType.of(Types.DATALINK, "DATALINK"),
            NativeColumnType.of(Types.DATE, "DATE"),
            NativeColumnType.of(Types.DECIMAL, "DECIMAL"),
            NativeColumnType.of(Types.DOUBLE, "DOUBLE"),
            NativeColumnType.of(Types.FLOAT, "FLOAT"),
            NativeColumnType.of(Types.INTEGER, "INTEGER"),
            NativeColumnType.of(Types.JAVA_OBJECT, "JAVA_OBJECT"),
            NativeColumnType.of(Types.LONGNVARCHAR, "DBCLOB"),
            NativeColumnType.of(Types.LONGVARBINARY, "BLOB"),
            NativeColumnType.of(Types.LONGVARCHAR, "CLOB"),
            NativeColumnType.of(Types.NCHAR, "GRAPHIC"),
            NativeColumnType.of(Types.NCLOB, "NCLOB"),
            NativeColumnType.of(Types.NUMERIC, "DECIMAL"),
            NativeColumnType.of(Types.NVARCHAR, "VARGRAPHIC"),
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
     * @since 4.0
     */
    @Override
    protected String columnDefinition(CompiledColumn column) {
        StringBuilder sqlBuffer = new StringBuilder();
        String type = preferredNativeColumnType(column).nativeType();

        IdentifierQuotes quotes = column.table().map().quotingSQLIdentifiers()
                ? identifierQuotes()
                : IdentifierQuotes.NONE;
        quotes.appendStart(sqlBuffer);
        sqlBuffer.append(column.name());
        quotes.appendEnd(sqlBuffer);
        sqlBuffer.append(' ');

        // DB2 GRAPHIC type that is used for NCHAR type length is in characters not in bytes
        // so divide max size by 2
        int maxLength = column.jdbcType() == Types.NCHAR ? column.maxLength() / 2 : column.maxLength();
        String length = sizeAndScale(column, maxLength);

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

    /**
     * @since 4.0
     */
    @Override
    protected boolean typeSupportsLength(int type) {
        return type == Types.LONGVARCHAR || type == Types.LONGVARBINARY || super.typeSupportsLength(type);
    }

    /**
     * @since 5.0
     */
    @Override
    protected boolean typeSupportsScale(int type) {
        return type != Types.TIME && super.typeSupportsScale(type);
    }

    /**
     * Returns the DDL of a unique constraint, or of a unique index if any of the columns is nullable, as DB2 doesn't
     * allow nullable columns in unique constraints. The index ignores the rows with NULLs in all of its columns, so
     * there can be many of them, same as with the constraints of the other databases. But unlike there, two rows of a
     * multi-column index with the same values and NULLs only in some of the columns are duplicates.
     */
    @Override
    public List<String> modifyTableAddUniqueConstraint(CompiledTable table, Collection<CompiledColumn> columns) {
        if (columns == null || columns.stream().allMatch(CompiledColumn::isMandatory)) {
            return super.modifyTableAddUniqueConstraint(table, columns);
        }

        IdentifierQuotes quotes = quotes(table);
        String indexName = "U_" + table.name() + "_"
                + columns.stream().map(CompiledColumn::name).collect(Collectors.joining("_"));

        return List.of("CREATE UNIQUE INDEX " + quotes.quotedFQN(table.schema(), indexName)
                + " ON " + quotes.quotedFQN(table)
                + " (" + columns.stream().map(c -> quotes.quoted(c.name())).collect(Collectors.joining(", "))
                + ") EXCLUDE NULL KEYS");
    }

    @Override
    public List<String> modifyColumnType(CompiledColumn original, CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        List<String> sql = List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER COLUMN "
                + quotes.quoted(column.name()) + " SET DATA TYPE " + columnType(column));

        return isLongerVarchar(original, column) ? sql : withReorg(table, sql);
    }

    // DB2 doesn't block the table after making a VARCHAR longer (but does after making it shorter), so an expensive
    // table rewrite can be avoided
    private static boolean isLongerVarchar(CompiledColumn original, CompiledColumn column) {
        return original.jdbcType() == Types.VARCHAR
                && column.jdbcType() == Types.VARCHAR
                && original.maxLength() > 0
                && column.maxLength() >= original.maxLength();
    }

    @Override
    public List<String> modifyTableDropColumn(CompiledTable table, String columnName) {
        return withReorg(table, super.modifyTableDropColumn(table, columnName));
    }

    @Override
    public List<String> modifyColumnNullable(CompiledColumn column) {
        return withReorg(column.table(), super.modifyColumnNullable(column));
    }

    // Some of the ALTERs leave the table in the "reorg pending" state, and DB2 rejects most of the operations on it
    // (SQLCODE -668, reason code 7) until it is reorganized. REORG is a DB2 command, so it has to go through ADMIN_CMD.
    private List<String> withReorg(CompiledTable table, List<String> alterSql) {
        if (!reorgAfterAlter) {
            return alterSql;
        }

        String tableName = quotes(table).quotedFQN(table).replace("'", "''");

        List<String> sql = new ArrayList<>(alterSql);
        sql.add("CALL SYSPROC.ADMIN_CMD('REORG TABLE " + tableName + "')");
        return sql;
    }

    @Override
    public List<String> modifyColumnGenerated(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER COLUMN " + quotes.quoted(column.name())
                + (column.isGenerated() ? " SET GENERATED BY DEFAULT AS IDENTITY" : " DROP IDENTITY"));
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
