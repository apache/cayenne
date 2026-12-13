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

package org.apache.cayenne.db.frontbase;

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
 * The DDL generator of FrontBase.
 *
 * @since 6.0
 */
public class FrontBaseDDLGenerator extends GenericDDLGenerator {

    public FrontBaseDDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
    }

    @Override
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
            NativeColumnType.of(Types.BIGINT, "LONGINT"),
            NativeColumnType.of(Types.BINARY, "BIT"),
            NativeColumnType.of(Types.BIT, "BIT"),
            NativeColumnType.of(Types.BLOB, "BLOB"),
            NativeColumnType.of(Types.BOOLEAN, "BOOLEAN"),
            NativeColumnType.of(Types.CHAR, "CHAR"),
            NativeColumnType.of(Types.CLOB, "CLOB"),
            NativeColumnType.of(Types.DATE, "DATE"),
            NativeColumnType.of(Types.DECIMAL, "DECIMAL"),
            NativeColumnType.of(Types.DOUBLE, "DOUBLE PRECISION"),
            NativeColumnType.of(Types.FLOAT, "FLOAT"),
            NativeColumnType.of(Types.INTEGER, "INTEGER"),
            NativeColumnType.of(Types.LONGNVARCHAR, "CHAR VARYING"),
            NativeColumnType.of(Types.LONGVARBINARY, "BLOB"),
            NativeColumnType.of(Types.LONGVARCHAR, "CHAR VARYING"),
            NativeColumnType.of(Types.NCHAR, "NCHAR"),
            NativeColumnType.of(Types.NCLOB, "CLOB"),
            NativeColumnType.of(Types.NUMERIC, "NUMERIC"),
            NativeColumnType.of(Types.NVARCHAR, "CHAR VARYING"),
            NativeColumnType.of(Types.OTHER, "INTERVAL"),
            NativeColumnType.of(Types.REAL, "REAL"),
            NativeColumnType.of(Types.SMALLINT, "SMALLINT"),
            NativeColumnType.of(Types.TIME, "TIME"),
            NativeColumnType.of(Types.TIMESTAMP, "TIMESTAMP"),
            NativeColumnType.of(Types.TINYINT, "SMALLINT"),
            NativeColumnType.of(Types.VARBINARY, "BIT VARYING"),
            NativeColumnType.of(Types.VARCHAR, "CHAR VARYING"),
        };
    }

    /**
     * Customizes table creating procedure for FrontBase.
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

            CompiledColumn column = it.next();

            // attribute may not be fully valid, do a simple check
            if (column.jdbcType() == TypesMapping.NOT_DEFINED) {
                throw new CayenneRuntimeException("Undefined type for attribute '%s.%s'."
                        , table.fullyQualifiedName(), column.name());
            }

            NativeColumnType[] types = nativeColumnTypes(column.jdbcType());
            if (types == null || types.length == 0) {
                throw new CayenneRuntimeException("Undefined type for attribute '%s.%s': %s"
                        , table.fullyQualifiedName(), column.name(), column.jdbcType());
            }

            quotes.appendStart(buf);
            buf.append(column.name());
            quotes.appendEnd(buf);
            buf.append(' ').append(types[0].nativeType());

            // Mapping LONGVARCHAR without length creates a column with length
            // "1" which
            // is definitely not what we want...so just use something very large
            // (1Gb seems
            // to be the limit for FB)
            if (column.jdbcType() == Types.LONGVARCHAR) {

                int len = column.maxLength() > 0 ? column.maxLength() : 1073741824;
                buf.append("(").append(len).append(")");
            } else if (column.jdbcType() == Types.VARBINARY || column.jdbcType() == Types.BINARY) {

                // use a BIT column with size * 8
                int len = column.maxLength() > 0 ? column.maxLength() : 1073741824;
                len *= 8;
                buf.append("(").append(len).append(")");
            } else if (typeSupportsLength(column.jdbcType())) {
                int len = column.maxLength();
                int scale = TypesMapping.isDecimal(column.jdbcType()) ? column.scale() : -1;

                // sanity check
                if (scale > len) {
                    scale = -1;
                }

                if (len > 0) {
                    buf.append('(').append(len);

                    if (scale >= 0) {
                        buf.append(", ").append(scale);
                    }

                    buf.append(')');
                }
            }

            if (column.isMandatory()) {
                buf.append(" NOT NULL");
            }
            // else: don't appen NULL for FrontBase:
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
}
