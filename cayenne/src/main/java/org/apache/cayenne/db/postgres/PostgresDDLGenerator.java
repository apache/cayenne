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

package org.apache.cayenne.db.postgres;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.TypesMapping;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.Iterator;
import java.util.List;

/**
 * The DDL generator of Postgres.
 *
 * @since 6.0
 */
public class PostgresDDLGenerator extends GenericDDLGenerator {

    public PostgresDDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
    }

    public static final String BYTEA = "bytea";

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
                NativeColumnType.of(Types.BIGINT, "bigint"),
                NativeColumnType.of(Types.BIGINT, "bigserial").asAutoIncrement(),
                NativeColumnType.of(Types.BINARY, "bytea"),
                NativeColumnType.of(Types.BIT, "boolean"),
                NativeColumnType.of(Types.BLOB, "oid"),
                NativeColumnType.of(Types.BOOLEAN, "boolean"),
                NativeColumnType.of(Types.CHAR, "character"),
                NativeColumnType.of(Types.CHAR, "text").asUnconstrained(),
                NativeColumnType.of(Types.CLOB, "text"),
                NativeColumnType.of(Types.DATE, "date"),
                NativeColumnType.of(Types.DECIMAL, "decimal"),
                NativeColumnType.of(Types.DOUBLE, "double precision"),
                NativeColumnType.of(Types.FLOAT, "float"),
                NativeColumnType.of(Types.INTEGER, "integer"),
                NativeColumnType.of(Types.INTEGER, "serial").asAutoIncrement(),
                NativeColumnType.of(Types.LONGNVARCHAR, "text"),
                NativeColumnType.of(Types.LONGVARBINARY, "bytea"),
                NativeColumnType.of(Types.LONGVARCHAR, "text"),
                NativeColumnType.of(Types.NCHAR, "character"),
                NativeColumnType.of(Types.NCHAR, "text").asUnconstrained(),
                NativeColumnType.of(Types.NCLOB, "text"),
                NativeColumnType.of(Types.NUMERIC, "numeric"),
                NativeColumnType.of(Types.NVARCHAR, "varchar"),
                NativeColumnType.of(Types.NVARCHAR, "text").asUnconstrained(),
                NativeColumnType.of(Types.OTHER, "json"),
                NativeColumnType.of(Types.REAL, "real"),
                NativeColumnType.of(Types.SMALLINT, "smallint"),
                NativeColumnType.of(Types.SMALLINT, "smallserial").asAutoIncrement(),
                NativeColumnType.of(Types.SQLXML, "xml"),
                NativeColumnType.of(Types.TIME, "time"),
                NativeColumnType.of(Types.TIMESTAMP, "timestamp with time zone"),
                NativeColumnType.of(Types.TINYINT, "smallint"),
                NativeColumnType.of(Types.VARBINARY, "bytea"),
                NativeColumnType.of(Types.VARCHAR, "varchar"),
                NativeColumnType.of(Types.VARCHAR, "text").asUnconstrained(),
        };
    }

    /**
     * Customizes table creating procedure for PostgreSQL. One difference with
     * generic implementation is that "bytea" type has no explicit length unlike
     * similar binary types in other databases.
     *
     * @since 1.0.2
     */
    @Override
    public List<String> createTable(CompiledTable table) {

        IdentifierQuotes quotes = table.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;
        StringBuilder buf = new StringBuilder();
        buf.append("CREATE TABLE ");
        quotes.appendFQN(buf, table);
        buf.append(" (");

        // columns
        Iterator<CompiledColumn> it = table.columns().iterator();
        boolean first = true;
        while (it.hasNext()) {
            if (first) {
                first = false;
            } else {
                buf.append(", ");
            }

            createAttribute(table, quotes, buf, it.next());
        }

        // primary key clause
        Iterator<CompiledColumn> pkit = table.primaryKey().iterator();
        if (pkit.hasNext()) {
            if (first) {
                first = false;
            } else {
                buf.append(", ");
            }

            buf.append("PRIMARY KEY (");
            boolean firstPk = true;
            while (pkit.hasNext()) {
                if (firstPk) {
                    firstPk = false;
                } else {
                    buf.append(", ");
                }

                CompiledColumn column = pkit.next();
                quotes.appendStart(buf);
                buf.append(column.name());
                quotes.appendEnd(buf);
            }
            buf.append(')');
        }
        buf.append(')');
        return List.of(buf.toString());
    }

    private void createAttribute(
            CompiledTable table,
            IdentifierQuotes quotes,
            StringBuilder buf,
            CompiledColumn column) {
        // attribute may not be fully valid, do a simple check
        if (column.jdbcType() == TypesMapping.NOT_DEFINED) {
            throw new CayenneRuntimeException("Undefined type for attribute '%s.%s'"
                    , table.fullyQualifiedName(), column.name());
        }

        // getType / sizeAndPrecision pick the right variant (auto-increment serial, unconstrained "text", ...)
        quotes.appendStart(buf);
        buf.append(column.name());
        quotes.appendEnd(buf);
        buf.append(' ')
                .append(preferredNativeColumnType(column).nativeType())
                .append(sizeAndScale(column, column.maxLength()))
                .append(column.isMandatory() ? " NOT" : "")
                .append(" NULL");
    }

    @Override
    protected boolean typeSupportsLength(int type) {
        // "bytea" type does not support length
        if (Types.DOUBLE == type || Types.REAL == type) {
            return false;
        }
        NativeColumnType[] externalTypes = nativeColumnTypes(type);
        if (externalTypes != null) {
            for (NativeColumnType externalType : externalTypes) {
                if (BYTEA.equalsIgnoreCase(externalType.nativeType())) {
                    return false;
                }
            }
        }

        return super.typeSupportsLength(type);
    }

    /**
     * Adds the CASCADE option to the DROP TABLE clause.
     */
    @Override
    public List<String> dropTable(CompiledTable table) {
        IdentifierQuotes quotes = table.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;
        StringBuilder buf = new StringBuilder("DROP TABLE ");
        quotes.appendFQN(buf, table);
        buf.append(" CASCADE");
        return List.of(buf.toString());
    }

    @Override
    public List<String> modifyColumnGenerated(CompiledColumn column) {
        if (column.isGenerated()) {
            // not implemented: an existing column needs a new sequence to become a SERIAL
            return List.of();
        }

        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER COLUMN " + quotes.quoted(column.name())
                + " SET DEFAULT NULL");
    }

    @Override
    public List<String> createTemporaryTable(CompiledTable table) {
        return createTemporaryTable(table, "CREATE TEMPORARY TABLE", true, "ON COMMIT DROP");
    }

    @Override
    public List<String> dropTemporaryTable(CompiledTable table) {
        return dropTable(table);
    }
}
