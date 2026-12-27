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

package org.apache.cayenne.db.hsqldb;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledColumnPair;
import org.apache.cayenne.map.compiled.CompiledJoin;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;

/**
 * The DDL generator of HSQLDB.
 *
 * @since 6.0
 */
public class HSQLDBDDLGenerator extends GenericDDLGenerator {

    public HSQLDBDDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
    }

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
            NativeColumnType.of(Types.ARRAY, "ARRAY"),
            NativeColumnType.of(Types.BIGINT, "BIGINT"),
            NativeColumnType.of(Types.BINARY, "BINARY"),
            NativeColumnType.of(Types.BIT, "BIT"),
            NativeColumnType.of(Types.BLOB, "LONGVARBINARY"),
            NativeColumnType.of(Types.BOOLEAN, "BOOLEAN"),
            NativeColumnType.of(Types.CHAR, "CHAR").asUnconstrained(),
            NativeColumnType.of(Types.CLOB, "LONGVARCHAR"),
            NativeColumnType.of(Types.DATALINK, "DATALINK"),
            NativeColumnType.of(Types.DATE, "DATE"),
            NativeColumnType.of(Types.DECIMAL, "DECIMAL"),
            NativeColumnType.of(Types.DOUBLE, "DOUBLE"),
            NativeColumnType.of(Types.FLOAT, "FLOAT"),
            NativeColumnType.of(Types.INTEGER, "INTEGER"),
            NativeColumnType.of(Types.JAVA_OBJECT, "JAVA_OBJECT"),
            NativeColumnType.of(Types.LONGNVARCHAR, "LONGVARCHAR"),
            NativeColumnType.of(Types.LONGVARBINARY, "LONGVARBINARY"),
            NativeColumnType.of(Types.LONGVARCHAR, "LONGVARCHAR"),
            NativeColumnType.of(Types.NCHAR, "CHAR").asUnconstrained(),
            NativeColumnType.of(Types.NCLOB, "LONGVARCHAR"),
            NativeColumnType.of(Types.NUMERIC, "NUMERIC"),
            NativeColumnType.of(Types.NVARCHAR, "VARCHAR").asUnconstrained(),
            NativeColumnType.of(Types.OTHER, "OTHER"),
            NativeColumnType.of(Types.REAL, "REAL"),
            NativeColumnType.of(Types.REF, "REF"),
            NativeColumnType.of(Types.SMALLINT, "SMALLINT"),
            NativeColumnType.of(Types.STRUCT, "STRUCT"),
            NativeColumnType.of(Types.TIME, "TIME"),
            NativeColumnType.of(Types.TIMESTAMP, "TIMESTAMP"),
            NativeColumnType.of(Types.TINYINT, "TINYINT"),
            NativeColumnType.of(Types.VARBINARY, "VARBINARY"),
            NativeColumnType.of(Types.VARCHAR, "VARCHAR").asUnconstrained(),
        };
    }

    /**
     * Generate fully-qualified name for 1.8 and on. Subclass generates
     * unqualified name.
     *
     * @since 1.2
     */
    protected String getTableName(CompiledTable table) {
        IdentifierQuotes quotes = table.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;
        StringBuilder buf = new StringBuilder();
        quotes.appendFQN(buf, table);
        return buf.toString();
    }

    /**
     * Returns DbEntity schema name for 1.8 and on. Subclass generates
     * unqualified name.
     *
     * @since 1.2
     */
    protected String getSchemaName(CompiledTable table) {
        return table.schema();
    }

    /**
     * Uses special action builder to create the right action.
     *
     * @since 1.2
     */

    /**
     * Returns a DDL string to create a unique constraint over a set of columns.
     *
     * @since 1.1
     */
    @Override
    public List<String> modifyTableAddUniqueConstraint(CompiledTable source, Collection<CompiledColumn> columns) {

        if (columns == null || columns.isEmpty()) {
            throw new CayenneRuntimeException("Can't create UNIQUE constraint - no columns specified.");
        }

        IdentifierQuotes quotes = source.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;

        String srcName = getTableName(source);

        StringBuilder buf = new StringBuilder();

        buf.append("ALTER TABLE ").append(srcName);
        buf.append(" ADD CONSTRAINT ");

        String name = "U_" + source.name() + "_" + (long) (System.currentTimeMillis() / (Math.random() * 100000));
        quotes.appendFQN(buf, source.schema(), name);
        buf.append(" UNIQUE (");

        Iterator<CompiledColumn> it = columns.iterator();
        CompiledColumn first = it.next();
        quotes.appendStart(buf);
        buf.append(first.name());
        quotes.appendEnd(buf);

        while (it.hasNext()) {
            CompiledColumn next = it.next();
            buf.append(", ");
            quotes.appendStart(buf);
            buf.append(next.name());
            quotes.appendEnd(buf);
        }

        buf.append(")");

        return List.of(buf.toString());
    }

    /**
     * Adds an ADD CONSTRAINT clause to a relationship constraint.
     *
     * @see GenericDDLGenerator#modifyTableAddFkConstraint(CompiledJoin)
     */
    @Override
    public List<String> modifyTableAddFkConstraint(CompiledJoin rel) {

        StringBuilder buf = new StringBuilder();
        StringBuilder refBuf = new StringBuilder();

        String srcName = getTableName(rel.source());
        String dstName = getTableName(rel.target());

        buf.append("ALTER TABLE ");
        buf.append(srcName);

        // hsqldb requires the ADD CONSTRAINT statement
        buf.append(" ADD CONSTRAINT ");

        String name = "U_" + rel.source().name() + "_"
                + (long) (System.currentTimeMillis() / (Math.random() * 100000));

        CompiledTable sourceTable = rel.source();
        IdentifierQuotes quotes = sourceTable.map().quotingSQLIdentifiers()
                ? identifierQuotes()
                : IdentifierQuotes.NONE;

        quotes.appendFQN(buf, sourceTable.schema(), name);
        buf.append(" FOREIGN KEY (");

        boolean first = true;
        for (CompiledColumnPair join : rel.columnPairs()) {
            if (!first) {
                buf.append(", ");
                refBuf.append(", ");
            } else {
                first = false;
            }

            quotes.appendStart(buf);
            buf.append(join.source().name());
            quotes.appendEnd(buf);
            quotes.appendStart(refBuf);
            refBuf.append(join.target().name());
            quotes.appendEnd(refBuf);
        }

        buf.append(") REFERENCES ");
        buf.append(dstName);
        buf.append(" (");
        buf.append(refBuf.toString());
        buf.append(')');

        // also make sure we delete dependent FKs
        buf.append(" ON DELETE CASCADE");

        return List.of(buf.toString());
    }

    /**
     * Uses "CREATE CACHED TABLE" instead of "CREATE TABLE".
     *
     * @since 1.2
     */
    @Override
    public List<String> createTable(CompiledTable table) {
        return super.createTable(table).stream()
                .map(sql -> sql.toUpperCase().startsWith("CREATE TABLE ")
                        ? "CREATE CACHED TABLE " + sql.substring("CREATE TABLE ".length())
                        : sql)
                .toList();
    }

    @Override
    protected String columnDefinition(CompiledColumn column) {
        StringBuilder sqlBuffer = new StringBuilder();

        // CAY-1095: if the column is type double, treat the max length as 0 to avoid adding precision information.
        if (column.jdbcType() == Types.DOUBLE && column.maxLength() > 0) {
            IdentifierQuotes quotes = column.table().map().quotingSQLIdentifiers()
                    ? identifierQuotes()
                    : IdentifierQuotes.NONE;
            quotes.appendStart(sqlBuffer);
            sqlBuffer.append(column.name());
            quotes.appendEnd(sqlBuffer);
            sqlBuffer.append(' ').append(preferredNativeColumnType(column).nativeType());
            sqlBuffer.append(sizeAndScale(column, 0));
            sqlBuffer.append(column.isMandatory() ? " NOT NULL" : " NULL");
        } else {
            sqlBuffer.append(super.columnDefinition(column));
        }

        if (column.isGenerated()) {
            sqlBuffer.append(" GENERATED BY DEFAULT AS IDENTITY (START WITH 1)");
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
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER COLUMN " + quotes.quoted(column.name())
                + (column.isGenerated() ? " GENERATED BY DEFAULT AS IDENTITY (START WITH 1)" : " DROP IDENTITY"));
    }

    @Override
    public List<String> modifyTableDropPrimaryKey(CompiledTable table, String pkName) {
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " DROP PRIMARY KEY");
    }

    @Override
    public String temporaryTableSchema() {
        return "SESSION";
    }

    @Override
    public List<String> createTemporaryTable(CompiledTable table) {
        return createTemporaryTable(table, "DECLARE LOCAL TEMPORARY TABLE", true, "ON COMMIT PRESERVE ROWS");
    }

    @Override
    public List<String> dropTemporaryTable(CompiledTable table) {
        return dropTable(table);
    }
}
