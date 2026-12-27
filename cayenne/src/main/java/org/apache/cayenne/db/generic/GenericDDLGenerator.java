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

package org.apache.cayenne.db.generic;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.db.DDLGenerator;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.NativeColumnType;
import org.apache.cayenne.db.TypesMapping;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledColumnPair;
import org.apache.cayenne.map.compiled.CompiledJoin;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;

/**
 * The generic {@link DDLGenerator}, that relies on the standard SQL only. It is also the superclass of the
 * database-specific generators, e.g. {@link org.apache.cayenne.db.postgres.PostgresDDLGenerator}, that override the
 * parts of the DDL that differ.
 *
 * @since 6.0
 */
public class GenericDDLGenerator implements DDLGenerator {

    private final IdentifierQuotes identifierQuotes;
    protected int defaultCharColumnLength;
    protected Map<Integer, NativeColumnType[]> nativeColumnTypes;

    /**
     * @param identifierQuotes the SQL identifier quotes of the database
     */
    public GenericDDLGenerator(IdentifierQuotes identifierQuotes) {
        this.defaultCharColumnLength = 255;
        this.identifierQuotes = Objects.requireNonNull(identifierQuotes, "Null identifierQuotes");
        this.nativeColumnTypes = indexBySqlType(createNativeTypes());
    }

    @Override
    public String batchTerminator() {
        return ";";
    }

    /**
     * Returns true if supplied type can have a length attribute as a part of column definition.
     */
    protected boolean typeSupportsLength(int type) {
        return type == Types.BINARY || type == Types.CHAR || type == Types.NCHAR || type == Types.NVARCHAR
                || type == Types.LONGNVARCHAR || type == Types.DECIMAL || type == Types.DOUBLE || type == Types.FLOAT
                || type == Types.NUMERIC || type == Types.REAL || type == Types.VARBINARY || type == Types.VARCHAR;
    }

    /**
     * Returns true if supplied type can have a scale attribute as a part of column definition.
     */
    protected boolean typeSupportsScale(int type) {
        return type == Types.DECIMAL || type == Types.DOUBLE || type == Types.REAL || type == Types.NUMERIC
                || type == Types.TIME || type == Types.TIMESTAMP;
    }

    @Override
    public List<String> dropTable(CompiledTable table) {
        IdentifierQuotes quotes = table.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;
        StringBuilder buf = new StringBuilder("DROP TABLE ");
        quotes.appendFQN(buf, table);
        return List.of(buf.toString());
    }

    @Override
    public List<String> createTable(CompiledTable table) {

        IdentifierQuotes quotes = table.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;

        StringBuilder sqlBuffer = new StringBuilder();
        sqlBuffer.append("CREATE TABLE ");
        quotes.appendFQN(sqlBuffer, table);

        sqlBuffer.append(" (");
        // columns
        Iterator<CompiledColumn> it = table.columns().iterator();
        if (it.hasNext()) {
            boolean first = true;
            while (it.hasNext()) {
                if (first) {
                    first = false;
                } else {
                    sqlBuffer.append(", ");
                }

                CompiledColumn column = it.next();

                // attribute may not be fully valid, do a simple check
                if (column.jdbcType() == TypesMapping.NOT_DEFINED) {
                    throw new CayenneRuntimeException("Undefined type for attribute '%s.%s'."
                            , table.fullyQualifiedName(), column.name());
                }

                sqlBuffer.append(columnDefinition(column));
            }

            createTableAppendPKClause(sqlBuffer, table);
        }

        sqlBuffer.append(')');
        return List.of(sqlBuffer.toString());
    }

    @Override
    public String temporaryTableSchema() {
        return null;
    }

    @Override
    public String temporaryTablePrefix() {
        return "";
    }

    /**
     * Throws, as there is no standard way to create a temporary table. The databases that have those must override the
     * methods that create and drop them.
     */
    @Override
    public List<String> createTemporaryTable(CompiledTable table) {
        throw new UnsupportedOperationException("Temporary tables are not supported");
    }

    @Override
    public List<String> dropTemporaryTable(CompiledTable table) {
        throw new UnsupportedOperationException("Temporary tables are not supported");
    }

    /**
     * Builds a statement creating a temporary table, for the databases that support those.
     *
     * @param create  the beginning of the statement, up to the table name, e.g. "CREATE TEMPORARY TABLE"
     * @param withPK  whether to declare the primary key
     * @param options the options following the columns, or an empty String
     */
    protected List<String> createTemporaryTable(
            CompiledTable table,
            String create,
            boolean withPK,
            String options) {

        IdentifierQuotes quotes = table.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;

        StringBuilder buffer = new StringBuilder(create).append(' ');
        quotes.appendFQN(buffer, table);
        buffer.append(" (");
        String separator = "";
        for (CompiledColumn column : table.columns()) {
            // no NOT NULL, as Oracle doesn't allow any constraints in these tables
            buffer.append(separator).append(withPK
                    ? columnDefinition(column)
                    : quotes.quoted(column.name()) + " " + columnType(column));
            separator = ", ";
        }
        if (withPK) {
            createTableAppendPKClause(buffer, table);
        }
        buffer.append(')');
        if (!options.isEmpty()) {
            buffer.append(' ').append(options);
        }
        return List.of(buffer.toString());
    }

    protected void createTableAppendPKClause(StringBuilder sqlBuffer, CompiledTable table) {

        IdentifierQuotes quotes = table.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;

        Iterator<CompiledColumn> pkit = table.primaryKey().iterator();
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
     * Returns the column definition part of the DDL, e.g. "NAME VARCHAR(100) NOT NULL", as used in "CREATE TABLE"
     * and "ALTER TABLE .. ADD".
     */
    protected String columnDefinition(CompiledColumn column) {
        StringBuilder sqlBuffer = new StringBuilder();
        IdentifierQuotes quotes = column.table().map().quotingSQLIdentifiers()
                ? identifierQuotes()
                : IdentifierQuotes.NONE;
        quotes.appendStart(sqlBuffer);
        sqlBuffer.append(column.name());
        quotes.appendEnd(sqlBuffer);
        sqlBuffer.append(' ').append(preferredNativeColumnType(column).nativeType());

        sqlBuffer.append(sizeAndScale(column, column.maxLength()));
        sqlBuffer.append(column.isMandatory() ? " NOT NULL" : " NULL");

        return sqlBuffer.toString();
    }

    @Override
    public List<String> modifyTableAddUniqueConstraint(CompiledTable source, Collection<CompiledColumn> columns) {

        if (columns == null || columns.isEmpty()) {
            throw new CayenneRuntimeException("Can't create UNIQUE constraint - no columns specified.");
        }

        IdentifierQuotes quotes = source.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;

        StringBuilder buf = new StringBuilder();

        buf.append("ALTER TABLE ");
        quotes.appendFQN(buf, source);
        buf.append(" ADD UNIQUE (");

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

    @Override
    public List<String> modifyTableAddFkConstraint(CompiledJoin rel) {

        CompiledTable source = rel.source();
        IdentifierQuotes quotes = source.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;
        StringBuilder buf = new StringBuilder();
        StringBuilder refBuf = new StringBuilder();

        buf.append("ALTER TABLE ");

        quotes.appendFQN(buf, source);
        buf.append(" ADD FOREIGN KEY (");

        boolean first = true;

        // sort joins in the order PK are set in target, to avoid errors on some DBs
        List<CompiledColumnPair> joins = new ArrayList<>(rel.columnPairs());
        if (rel.isToPrimaryKey()) {
            List<CompiledColumn> pks = rel.target().primaryKey();
            joins.sort(Comparator.comparingInt(join -> pks.indexOf(join.target())));
        }

        for (CompiledColumnPair join : joins) {
            if (first) {
                first = false;
            } else {
                buf.append(", ");
                refBuf.append(", ");
            }

            quotes.appendStart(buf);
            buf.append(join.source().name());
            quotes.appendEnd(buf);
            quotes.appendStart(refBuf);
            refBuf.append(join.target().name());
            quotes.appendEnd(refBuf);
        }

        buf.append(") REFERENCES ");

        CompiledTable target = rel.target();
        quotes.appendFQN(buf, target);

        buf.append(" (").append(refBuf).append(')');
        return List.of(buf.toString());
    }

    @Override
    public List<String> modifyTableDropFkConstraint(CompiledTable table, String fkName) {
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " DROP CONSTRAINT " + fkName);
    }

    @Override
    public List<String> modifyTableAddColumn(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ADD COLUMN " + quotes.quoted(column.name()) + " "
                + columnType(column));
    }

    @Override
    public List<String> modifyTableDropColumn(CompiledTable table, String columnName) {
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " DROP COLUMN " + quotes.quoted(columnName));
    }

    @Override
    public List<String> modifyColumnType(CompiledColumn original, CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER " + quotes.quoted(column.name()) + " TYPE "
                + columnType(column));
    }

    @Override
    public List<String> modifyColumnNullable(CompiledColumn column) {
        CompiledTable table = column.table();
        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " ALTER COLUMN " + quotes.quoted(column.name())
                + (column.isMandatory() ? " SET NOT NULL" : " DROP NOT NULL"));
    }

    @Override
    public List<String> modifyColumnGenerated(CompiledColumn column) {
        // no generic SQL to change the generated flag of an existing column
        return List.of();
    }

    @Override
    public List<String> modifyTableAddPrimaryKey(CompiledTable table) {
        if (table.primaryKey().isEmpty()) {
            return List.of();
        }

        StringJoiner columns = new StringJoiner(", ", " ADD PRIMARY KEY (", ")");
        IdentifierQuotes quotes = quotes(table);
        for (CompiledColumn pk : table.primaryKey()) {
            columns.add(quotes.quoted(pk.name()));
        }

        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + columns);
    }

    @Override
    public List<String> modifyTableDropPrimaryKey(CompiledTable table, String pkName) {
        if (pkName == null) {
            return List.of();
        }

        IdentifierQuotes quotes = quotes(table);
        return List.of("ALTER TABLE " + quotes.quotedFQN(table) + " DROP CONSTRAINT " + pkName);
    }

    /**
     * Returns the quotes for the names of the table and its columns: the quotes of this database if the table's
     * DataMap enables SQL identifier quoting, or {@link IdentifierQuotes#NONE}.
     */
    protected IdentifierQuotes quotes(CompiledTable table) {
        return table.map().quotingSQLIdentifiers() ? identifierQuotes() : IdentifierQuotes.NONE;
    }

    /**
     * Returns the database-native types that the given JDBC <code>type</code> (see {@link java.sql.Types}) maps to,
     * or null if the type is not supported. The first variant is used for column DDL.
     */
    protected NativeColumnType[] nativeColumnTypes(int type) {
        return nativeColumnTypes.get(type);
    }

    /**
     * Returns the native type to use for the column in the DDL.
     */
    protected NativeColumnType preferredNativeColumnType(CompiledColumn column) {
        NativeColumnType[] variants = nativeColumnTypes(column.jdbcType());
        if (variants == null || variants.length == 0) {
            String entityName = column.table() != null
                    ? column.table().fullyQualifiedName()
                    : "<null>";
            throw new CayenneRuntimeException("Undefined type for attribute '%s.%s': %s."
                    , entityName, column.name(), column.jdbcType());
        }

        if (column.isGenerated()) {
            for (NativeColumnType variant : variants) {
                if (variant.autoIncrement()) {
                    return variant;
                }
            }
        } else if (TypesMapping.isCharacterWithMaxLengthSupport(column.jdbcType()) && column.maxLength() <= 0) {
            for (NativeColumnType variant : variants) {
                if (variant.unconstrained()) {
                    return variant;
                }
            }
        }
        return variants[0];
    }

    /**
     * Returns the length to use for an unconstrained character column (a CHAR/VARCHAR-family column with no max
     * length) when this database requires a length.
     */
    protected int defaultCharColumnLength() {
        return defaultCharColumnLength;
    }

    /**
     * Returns the SQL identifier quotes of the database.
     */
    protected IdentifierQuotes identifierQuotes() {
        return identifierQuotes;
    }

    /**
     * Returns the column type part of the DDL, e.g. "VARCHAR(100)", as used in "ALTER TABLE .. ALTER COLUMN".
     */
    protected String columnType(CompiledColumn column) {
        return preferredNativeColumnType(column).nativeType() + sizeAndScale(column, column.maxLength());
    }

    /**
     * Returns the size and scale part of the column DDL, e.g. "(10, 2)", or an empty String. The length is passed
     * explicitly, as some databases adjust the length of a column in the DDL.
     */
    protected String sizeAndScale(CompiledColumn column, int maxLength) {
        int type = column.jdbcType();

        // an unconstrained character column either uses a length-free native type, or falls back to the
        // database's default length for databases that require one
        if (TypesMapping.isCharacterWithMaxLengthSupport(type) && maxLength <= 0) {
            return preferredNativeColumnType(column).unconstrained() ? "" : "(" + defaultCharColumnLength() + ")";
        }

        if (!typeSupportsLength(type) && !typeSupportsScale(type)) {
            return "";
        }

        int len = maxLength;
        int scale = TypesMapping.isDateTime(column.jdbcType())
                || TypesMapping.isDecimal(column.jdbcType()) && column.jdbcType() != Types.FLOAT
                ? column.scale() : -1;

        if (len > 0) {
            return "(" + len + (scale >= 0 && len > scale ? ", " + scale : "") + ")";
        }

        if (scale >= 0 && TypesMapping.isDateTime(column.jdbcType())) {
            return "(" + scale + ")";
        }

        return "";
    }

    /**
     * Returns the database-native types supported by this database.
     */
    protected NativeColumnType[] createNativeTypes() {
        return new NativeColumnType[]{
                NativeColumnType.of(Types.ARRAY, "ARRAY"),
                NativeColumnType.of(Types.BIGINT, "BIGINT"),
                NativeColumnType.of(Types.ROWID, "ROWID"),
                NativeColumnType.of(Types.BINARY, "BINARY"),
                NativeColumnType.of(Types.BIT, "BIT"),
                NativeColumnType.of(Types.BLOB, "BLOB"),
                NativeColumnType.of(Types.BOOLEAN, "BOOLEAN"),
                NativeColumnType.of(Types.CHAR, "CHAR"),
                NativeColumnType.of(Types.NCHAR, "NCHAR"),
                NativeColumnType.of(Types.CLOB, "CLOB"),
                NativeColumnType.of(Types.NCLOB, "NCLOB"),
                NativeColumnType.of(Types.DATALINK, "DATALINK"),
                NativeColumnType.of(Types.DATE, "DATE"),
                NativeColumnType.of(Types.DECIMAL, "DECIMAL"),
                NativeColumnType.of(Types.DOUBLE, "DOUBLE"),
                NativeColumnType.of(Types.FLOAT, "FLOAT"),
                NativeColumnType.of(Types.INTEGER, "INTEGER"),
                NativeColumnType.of(Types.JAVA_OBJECT, "JAVA_OBJECT"),
                NativeColumnType.of(Types.LONGVARBINARY, "LONGVARBINARY"),
                NativeColumnType.of(Types.LONGVARCHAR, "LONGVARCHAR"),
                NativeColumnType.of(Types.LONGNVARCHAR, "LONGNVARCHAR"),
                NativeColumnType.of(Types.NUMERIC, "NUMERIC"),
                NativeColumnType.of(Types.OTHER, "OTHER"),
                NativeColumnType.of(Types.REAL, "REAL"),
                NativeColumnType.of(Types.REF, "REF"),
                NativeColumnType.of(Types.SMALLINT, "SMALLINT"),
                NativeColumnType.of(Types.STRUCT, "STRUCT"),
                NativeColumnType.of(Types.TIME, "TIME"),
                NativeColumnType.of(Types.TIMESTAMP, "TIMESTAMP"),
                NativeColumnType.of(Types.TINYINT, "TINYINT"),
                NativeColumnType.of(Types.VARBINARY, "VARBINARY"),
                NativeColumnType.of(Types.VARCHAR, "VARCHAR"),
                NativeColumnType.of(Types.NVARCHAR, "NVARCHAR"),
                NativeColumnType.of(Types.SQLXML, "SQLXML"),
        };
    }

    private static Map<Integer, NativeColumnType[]> indexBySqlType(NativeColumnType[] types) {
        Map<Integer, List<NativeColumnType>> grouped = new HashMap<>();
        for (NativeColumnType type : types) {
            grouped.computeIfAbsent(type.jdbcType(), key -> new ArrayList<>()).add(type);
        }

        Map<Integer, NativeColumnType[]> indexed = new HashMap<>();
        grouped.forEach((sqlType, variants) -> indexed.put(sqlType, variants.toArray(new NativeColumnType[0])));
        return indexed;
    }
}
