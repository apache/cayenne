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

package org.apache.cayenne.db.mysql;

import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.TypesMapping;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * The DDL generator of MySQL.
 *
 * @since 6.0
 */
public class MySQLDDLGenerator extends GenericDDLGenerator {

    /**
     * @param identifierQuotes the SQL identifier quotes of the database
     */
    public MySQLDDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
    }

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
            NativeColumnType.of(Types.BIGINT, "BIGINT"),
            NativeColumnType.of(Types.BINARY, "BINARY"),
            NativeColumnType.of(Types.BIT, "BIT"),
            NativeColumnType.of(Types.BLOB, "LONGBLOB"),
            NativeColumnType.of(Types.BOOLEAN, "BOOL"),
            NativeColumnType.of(Types.CHAR, "CHAR"),
            NativeColumnType.of(Types.CHAR, "longtext").asUnconstrained(),
            NativeColumnType.of(Types.CLOB, "LONGTEXT"),
            NativeColumnType.of(Types.DATE, "DATE"),
            NativeColumnType.of(Types.DECIMAL, "DECIMAL"),
            NativeColumnType.of(Types.DOUBLE, "DOUBLE"),
            NativeColumnType.of(Types.FLOAT, "FLOAT"),
            NativeColumnType.of(Types.INTEGER, "INT"),
            NativeColumnType.of(Types.LONGNVARCHAR, "LONGTEXT"),
            NativeColumnType.of(Types.LONGVARBINARY, "LONGBLOB"),
            NativeColumnType.of(Types.LONGVARCHAR, "LONGTEXT"),
            NativeColumnType.of(Types.NCHAR, "CHAR"),
            NativeColumnType.of(Types.NCHAR, "longtext").asUnconstrained(),
            NativeColumnType.of(Types.NCLOB, "LONGTEXT"),
            NativeColumnType.of(Types.NUMERIC, "DECIMAL"),
            NativeColumnType.of(Types.NVARCHAR, "VARCHAR"),
            NativeColumnType.of(Types.NVARCHAR, "longtext").asUnconstrained(),
            NativeColumnType.of(Types.REAL, "DOUBLE"),
            NativeColumnType.of(Types.SMALLINT, "SMALLINT"),
            NativeColumnType.of(Types.SQLXML, "LONGTEXT"),
            NativeColumnType.of(Types.TIME, "TIME"),
            NativeColumnType.of(Types.TIMESTAMP, "DATETIME"),
            NativeColumnType.of(Types.TINYINT, "TINYINT"),
            NativeColumnType.of(Types.VARBINARY, "VARBINARY"),
            NativeColumnType.of(Types.VARCHAR, "VARCHAR"),
            NativeColumnType.of(Types.VARCHAR, "longtext").asUnconstrained(),
        };
    }

    /**
     * @since 3.0
     */
    @Override
    public List<String> dropTable(CompiledTable table) {
        // note that CASCADE is a noop as of MySQL 5.0, so we have to use FK
        // checks
        // statement
        StringBuilder buf = new StringBuilder();
        IdentifierQuotes quotes = table.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;
        quotes.appendFQN(buf, table);

        return List.of("SET FOREIGN_KEY_CHECKS=0", "DROP TABLE IF EXISTS " + buf + " CASCADE",
                "SET FOREIGN_KEY_CHECKS=1");
    }


    /**
     * Customizes PK clause semantics to ensure that generated columns are in
     * the beginning of the PK definition, as this seems to be a requirement for
     * InnoDB tables.
     *
     * @since 1.2
     */
    // See CAY-358 for details of the InnoDB problem
    @Override
    protected void createTableAppendPKClause(StringBuilder sqlBuffer, CompiledTable table) {

        // must move generated to the front...
        List<CompiledColumn> pkList = new ArrayList<>(table.primaryKey());
        pkList.sort(PKComparator.INSTANCE);

        IdentifierQuotes quotes = table.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;

        Iterator<CompiledColumn> pkit = pkList.iterator();
        if (pkit.hasNext()) {

            sqlBuffer.append(", PRIMARY KEY (");
            boolean firstPk = true;
            while (pkit.hasNext()) {
                if (firstPk) {
                    firstPk = false;
                } else {
                    sqlBuffer.append(", ");
                }

                CompiledColumn column = pkit.next();
                quotes.appendStart(sqlBuffer);
                sqlBuffer.append(column.name());
                quotes.appendEnd(sqlBuffer);
            }
            sqlBuffer.append(')');
        }
    }

    /**
     * Appends AUTO_INCREMENT clause to the column definition for generated
     * columns.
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
        sqlBuffer.append(' ').append(type);

        // append size and precision (if applicable)s
        appendLengthAndScale(sqlBuffer, column);

        sqlBuffer.append(column.isMandatory() ? " NOT NULL" : " NULL");

        if (column.isGenerated()) {
            sqlBuffer.append(" AUTO_INCREMENT");
        }

        return sqlBuffer.toString();
    }

    private void appendLengthAndScale(StringBuilder sqlBuffer, CompiledColumn column) {
        if (column.jdbcType() == Types.TIME || column.jdbcType() == Types.TIMESTAMP) {
            int scale = column.scale();
            if (scale >= 0) {
                sqlBuffer.append('(').append(scale).append(')');
            }
        } else if (typeSupportsLength(column.jdbcType())) {
            int len = column.maxLength();

            int scale = TypesMapping.isDecimal(column.jdbcType()) ? column.scale() : -1;

            // sanity check
            if (scale > len) {
                scale = -1;
            }

            if (len > 0) {
                sqlBuffer.append('(').append(len);

                if (scale >= 0) {
                    sqlBuffer.append(", ").append(scale);
                }

                sqlBuffer.append(')');
            }
        }
    }

    @Override
    protected boolean typeSupportsLength(int type) {
        // As of MySQL 5.6.4 the "TIMESTAMP" and "TIME" types support length,
        // which is the number of decimal places for fractional seconds
        // http://dev.mysql.com/doc/refman/5.6/en/fractional-seconds.html
        return switch (type) {
            case Types.TIMESTAMP, Types.TIME -> true;
            default -> super.typeSupportsLength(type);
        };
    }

    @Override
    public List<String> modifyColumnType(CompiledColumn original, CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        // http://dev.mysql.com/tech-resources/articles/mysql-cluster-50.html
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " MODIFY " + quotes.quoted(column.name()) + " "
                + columnType(column));
    }

    @Override
    public List<String> modifyColumnNullable(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " CHANGE " + quotes.quoted(column.name()) + " "
                + columnDefinition(column));
    }

    @Override
    public List<String> modifyColumnGenerated(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        // AUTO_INCREMENT is a part of the column definition: redefine the column with or without it
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " MODIFY " + columnDefinition(column));
    }

    @Override
    public List<String> modifyTableDropFkConstraint(CompiledTable table, String fkName) {
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " DROP FOREIGN KEY " + fkName);
    }

    @Override
    public List<String> modifyTableDropPrimaryKey(CompiledTable table, String pkName) {
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " DROP PRIMARY KEY");
    }

    static final class PKComparator implements Comparator<CompiledColumn> {

        static final PKComparator INSTANCE = new PKComparator();

        public int compare(CompiledColumn a1, CompiledColumn a2) {
            if (a1.isGenerated() != a2.isGenerated()) {
                return a1.isGenerated() ? -1 : 1;
            } else {
                return a1.name().compareTo(a2.name());
            }
        }
    }

    @Override
    public List<String> createTemporaryTable(CompiledTable table) {
        return createTemporaryTable(table, "CREATE TEMPORARY TABLE", true, "");
    }

    @Override
    public List<String> dropTemporaryTable(CompiledTable table) {
        // unlike "DROP TABLE", doesn't commit the transaction
        return List.of("DROP TEMPORARY TABLE " + quotes(table).quotedFQN(table));
    }
}
