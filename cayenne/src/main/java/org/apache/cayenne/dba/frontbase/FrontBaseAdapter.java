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

package org.apache.cayenne.dba.frontbase;

import org.apache.cayenne.CoreModule;
import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.dba.NativeColumnType;
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.access.sqlbuilder.sqltree.SQLTreeProcessor;
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypeFactory;
import org.apache.cayenne.access.types.ExtendedTypeMap;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.RuntimeProperties;
import org.apache.cayenne.dba.JdbcAdapter;
import org.apache.cayenne.dba.PkGenerator;
import org.apache.cayenne.dba.QuotingStrategy;
import org.apache.cayenne.dba.TypesMapping;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.access.translator.TranslatedSQL;

import java.sql.Connection;
import java.sql.Types;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * DbAdapter implementation for FrontBase RDBMS
 *
 * @since 1.2
 */

// TODO: Andrus 11/8/2005:
// Limitations (also see FrontBaseStackAdapter in unit tests):
//
// Case insensitive ordering (i.e. UPPER in the ORDER BY clause) is supported by
// FrontBase, however aliases don't work ( ORDER BY UPPER(t0.ARTIST_NAME)) ...
public class FrontBaseAdapter extends JdbcAdapter {

    public FrontBaseAdapter(
            @Inject RuntimeProperties runtimeProperties,
            @Inject(CoreModule.DEFAULT_TYPES_LIST) List<ExtendedType> defaultExtendedTypes,
            @Inject(CoreModule.USER_TYPES_LIST) List<ExtendedType> userExtendedTypes,
            @Inject(CoreModule.TYPE_FACTORIES_LIST) List<ExtendedTypeFactory> extendedTypeFactories,
            @Inject ValueObjectTypeRegistry valueObjectTypeRegistry,
            @Inject RowReaderFactory rowReaderFactory) {
        super(runtimeProperties, defaultExtendedTypes, userExtendedTypes, extendedTypeFactories,
                valueObjectTypeRegistry, rowReaderFactory);
        setSupportsBatchUpdates(true);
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
     * Returns a {@link FrontBasePkGenerator}.
     */
    @Override
    public PkGenerator createPkGenerator() {
        return new FrontBasePkGenerator();
    }

    /**
     * @since 4.2
     */
    @Override
    public SQLTreeProcessor getSqlTreeProcessor() {
        return new FrontBaseSQLTreeProcessor();
    }

    @Override
    public String tableTypeForTable() {
        return "BASE TABLE";
    }

    @Override
    protected void configureExtendedTypes(ExtendedTypeMap map) {
        super.configureExtendedTypes(map);

        map.registerType(new FrontBaseByteArrayType());
        map.registerType(new FrontBaseBooleanType());
        map.registerType(new FrontBaseCharType());
    }

    /**
     * Customizes table creating procedure for FrontBase.
     */
    @Override
    public String createTable(CompiledTable table) {
        QuotingStrategy quotes = getQuotingStrategy(table);
        StringBuilder buf = new StringBuilder();
        buf.append("CREATE TABLE ");
        quotes.appendFQN(buf, table.catalog(), table.schema(), table.name());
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
        return buf.toString();
    }

    /**
     * Adds the CASCADE option to the DROP TABLE clause.
     */
    @Override
    public Collection<String> dropTableStatements(CompiledTable table) {
        QuotingStrategy quotes = getQuotingStrategy(table);
        StringBuilder buf = new StringBuilder("DROP TABLE ");
        quotes.appendFQN(buf, table.catalog(), table.schema(), table.name());
        buf.append(" CASCADE");
        return Collections.singleton(buf.toString());
    }

    /**
     * Uses FrontBaseActionBuilder to create the right action.
     *
     * @since 4.2
     */
    @Override
    public void executeSQL(TranslatedSQL sql, Connection connection, StatementContext context) throws Exception {
        new FrontBaseSQLAction(sql, this, rowReaderFactory).execute(connection, context);
    }
}
