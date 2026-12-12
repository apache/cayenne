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

package org.apache.cayenne.dba.postgres;

import org.apache.cayenne.CoreModule;
import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.dba.NativeColumnType;
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.access.sqlbuilder.sqltree.SQLTreeProcessor;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.types.CharType;
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypeFactory;
import org.apache.cayenne.access.types.ExtendedTypeMap;
import org.apache.cayenne.access.types.JsonType;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.RuntimeProperties;
import org.apache.cayenne.dba.QuotingStrategy;
import org.apache.cayenne.dba.JdbcAdapter;
import org.apache.cayenne.dba.PkGenerator;
import org.apache.cayenne.dba.TypesMapping;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.access.translator.TranslatedSelect;
import org.apache.cayenne.access.translator.TranslatedProcedure;
import org.apache.cayenne.access.translator.TranslatedBatch;
import org.apache.cayenne.query.resolved.ResolvedProcedure;

import java.sql.Connection;
import java.sql.Types;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * DbAdapter implementation for PostgreSQL RDBMS
 */
public class PostgresAdapter extends JdbcAdapter {

    public static final String BYTEA = "bytea";

    private static final List<String> SYSTEM_SCHEMAS = List.of("information_schema", "pg_catalog");

    public PostgresAdapter(@Inject RuntimeProperties runtimeProperties,
                           @Inject(CoreModule.DEFAULT_TYPES_LIST) List<ExtendedType> defaultExtendedTypes,
                           @Inject(CoreModule.USER_TYPES_LIST) List<ExtendedType> userExtendedTypes,
                           @Inject(CoreModule.TYPE_FACTORIES_LIST) List<ExtendedTypeFactory> extendedTypeFactories,
                           @Inject ValueObjectTypeRegistry valueObjectTypeRegistry,
                           @Inject RowReaderFactory rowReaderFactory) {
        super(runtimeProperties, defaultExtendedTypes, userExtendedTypes, extendedTypeFactories,
                valueObjectTypeRegistry, rowReaderFactory);
        setSupportsBatchUpdates(true);
        setSupportsGeneratedKeys(true);
    }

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
     * Returns a {@link PostgresPkGenerator}.
     */
    @Override
    public PkGenerator createPkGenerator() {
        return new PostgresPkGenerator();
    }

    /**
     * @since 4.2
     */
    @Override
    public SQLTreeProcessor getSqlTreeProcessor() {
        return new PostgreSQLTreeProcessor();
    }

    @Override
    public void executeSelect(TranslatedSelect select, Connection connection, StatementContext context)
            throws Exception {
        new PostgresSelectAction(select, this, rowReaderFactory).execute(connection, context);
    }

    @Override
    public void executeProcedure(TranslatedProcedure procedure, Connection connection, StatementContext context)
            throws Exception {
        new PostgresProcedureAction(procedure, this, rowReaderFactory).execute(connection, context);
    }

    @Override
    public void executeBatch(TranslatedBatch batch, Connection connection, StatementContext context) throws Exception {
        new PostgresBatchAction(batch, this, rowReaderFactory, runsAsBatch(batch)).execute(connection, context);
    }

    /**
     * @since 5.0
     */
    @Override
    public ProcedureTranslator getProcedureTranslator(ResolvedProcedure procedure) {
        return new PostgresProcedureTranslator();
    }

    /**
     * Installs appropriate ExtendedTypes as converters for passing values
     * between JDBC and Java layers.
     */
    @Override
    protected void configureExtendedTypes(ExtendedTypeMap map) {

        super.configureExtendedTypes(map);

        CharType charType = new CharType(true, false);
        map.registerType(charType);
        map.registerType(new PostgresByteArrayType(true, true));
        map.registerType(new JsonType(charType, false));
        map.registerType(new PostgresTimestampTzType());
    }

    @Override
    public DbAttribute buildAttribute(String name, String typeName, int type, int maxLength, int scale, boolean allowNulls) {

        String lower = typeName != null ? typeName.toLowerCase() : "";
        int amendedType = switch (lower) {
            case "json" -> Types.OTHER;
            // "bytea" maps to pretty much any binary type, so it is up to us to select the most sensible default.
            // And the winner is LONGVARBINARY
            case BYTEA -> Types.LONGVARBINARY;
            // oid is returned as INTEGER, need to make it BLOB
            case "oid" -> Types.BLOB;
            default -> type;
        };

        // "text" is an unconstrained VARCHAR; the driver reports a bogus huge length, so treat it as unknown (-1)
        int amendedLength = "text".equals(lower) ? -1 : maxLength;

        return super.buildAttribute(name, typeName, amendedType, amendedLength, scale, allowNulls);
    }

    @Override
    public int preferredBindingType(int jdbcType) {
        return switch (jdbcType) {
            case Types.NCHAR -> Types.CHAR;
            case Types.NCLOB -> Types.CLOB;
            case Types.NVARCHAR -> Types.VARCHAR;
            case Types.LONGNVARCHAR -> Types.LONGVARCHAR;
            default -> jdbcType;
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
        return buf.toString();
    }

    private void createAttribute(CompiledTable table, QuotingStrategy quotes, StringBuilder buf, CompiledColumn column) {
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
                .append(sizeAndScale(this, column))
                .append(column.isMandatory() ? " NOT" : "")
                .append(" NULL");
    }

    @Override
    public boolean typeSupportsLength(int type) {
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
    public Collection<String> dropTableStatements(CompiledTable table) {
        QuotingStrategy quotes = getQuotingStrategy(table);
        StringBuilder buf = new StringBuilder("DROP TABLE ");
        quotes.appendFQN(buf, table.catalog(), table.schema(), table.name());
        buf.append(" CASCADE");
        return Collections.singleton(buf.toString());
    }

    @Override
    public boolean supportsCatalogsOnReverseEngineering() {
        return false;
    }

    @Override
    public List<String> getSystemSchemas() {
        return SYSTEM_SCHEMAS;
    }

}
