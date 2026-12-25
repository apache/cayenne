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

package org.apache.cayenne.unit.db;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.access.jdbc.reader.DefaultRowReaderFactory;
import org.apache.cayenne.access.types.TestExtendedTypes;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.Dialects;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.db.generic.GenericDatabase;
import org.apache.cayenne.exp.ExtractExp;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledProcedure;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.unit.DelegatingDatabase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;

/**
 * Defines API and a common superclass for testing various database features.
 * Different databases support different feature sets that need to be tested
 * differently. Many things implemented in subclasses may become future
 * candidates for inclusion in the corresponding Database code.
 */
public abstract class TestDatabase {

    private static final Logger LOGGER = LoggerFactory.getLogger(TestDatabase.class);

    public static TestDatabase of(Database database) {

        return switch (database.getDialect()) {
            case Dialects.DB2 -> new DB2TestDatabase(database);
            case Dialects.DERBY -> new DerbyTestDatabase(database);
            case Dialects.FIREBIRD -> new FirebirdTestDatabase(database);
            case Dialects.FRONTBASE -> new FrontBaseTestDatabase(database);
            case Dialects.H2 -> new H2TestDatabase(database);
            case Dialects.HSQLDB -> new HSQLDBTestDatabase(database);
            case Dialects.INGRES -> new IngresTestDatabase(database);
            case Dialects.MYSQL -> new MySQLTestDatabase(database);
            case Dialects.ORACLE -> new OracleTestDatabase(database);
            case Dialects.POSTGRES -> new PostgresTestDatabase(database);
            case Dialects.SQLITE -> new SQLiteTestDatabase(database);
            case Dialects.SQLSERVER -> new SQLServerTestDatabase(database);
            case Dialects.SYBASE -> new SybaseTestDatabase(database);
            default -> throw new IllegalStateException(
                    "Unmapped Database dialect: " + database.getDialect());
        };
    }

    /**
     * Returns a generic Database, with null translators and logger, with no name and no DataSource.
     */
    public static Database genericDatabase() {
        return genericDatabase(null, null, null);
    }

    /**
     * Returns a generic Database with the given name and no DataSource.
     */
    public static Database genericDatabase(String name) {
        return genericDatabase(name, null, null);
    }

    /**
     * Returns a generic Database with no name and no DataSource, and with the given PK generator.
     */
    public static Database genericDatabase(PkGenerator pkGenerator) {
        return genericDatabase(null, null, pkGenerator);
    }

    public static Database genericDatabase(String name, DataSource dataSource, PkGenerator pkGenerator) {
        return new GenericDatabase(
                name,
                dataSource,
                pkGenerator,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                TestExtendedTypes.of(),
                new DefaultRowReaderFactory(),
                new IdentifierQuotes("\"", "\""));
    }

    /**
     * Returns a wrapper of the Database, that reports the given generated keys support.
     */
    public static Database withGeneratedKeys(Database database, boolean supportsGeneratedKeys) {
        return new DelegatingDatabase(database) {

            @Override
            public boolean supportsGeneratedKeys() {
                return supportsGeneratedKeys;
            }

            @Override
            public boolean supportsGeneratedKeysForBatchInserts() {
                return supportsGeneratedKeys;
            }
        };
    }

    protected final Database database;

    protected TestDatabase(Database database) {
        this.database = Objects.requireNonNull(database);
    }

    public boolean supportsPKGeneratorConcurrency() {
        return true;
    }

    public String getIdentifiersStartQuote() {
        return "\"";
    }

    public String getIdentifiersEndQuote() {
        return "\"";
    }

    /**
     * Returns whether the target DB treats REAL values as DOUBLEs. Default is
     * false, i.e. REALs are treated as FLOATs.
     */
    public boolean realAsDouble() {
        return false;
    }

    /**
     * Drops all table constraints.
     */
    public void willDropTables(Connection conn, CompiledMapping mapping, CompiledDataMap map, Collection<String> tablesToDrop)
            throws Exception {
        dropConstraints(conn, mapping, map, tablesToDrop);
    }

    protected void dropConstraints(Connection conn, CompiledMapping mapping, CompiledDataMap map, Collection<String> tablesToDrop)
            throws Exception {
        Map<String, Collection<String>> constraintsMap = getConstraints(conn, mapping, map, tablesToDrop);

        for (Map.Entry<String, Collection<String>> entry : constraintsMap.entrySet()) {

            Collection<String> constraints = entry.getValue();
            if (constraints == null || constraints.isEmpty()) {
                continue;
            }

            Object tableName = entry.getKey();
            CompiledTable table = table(mapping, map, tableName.toString());
            if (table == null) {
                continue;
            }

            IdentifierQuotes quotes = table.map().quotingSQLIdentifiers()
                    ? database.getIdentifierQuotes()
                    : IdentifierQuotes.NONE;

            for (String constraint : constraints) {
                String drop = "ALTER TABLE "
                        + quotes.quotedFQN(table) +
                        " DROP CONSTRAINT "
                        + getIdentifiersStartQuote() + constraint + getIdentifiersEndQuote();
                executeDDL(conn, drop);
            }
        }
    }

    public void tweakProcedure(Procedure proc) {
    }

    public void willCreateTables(Connection con, DataMap map) throws Exception {
    }

    public void createdTables(Connection con, DataMap map) throws Exception {
    }

    public boolean supportsStoredProcedures() {
        return false;
    }

    /**
     * Returns whether the target database supports expressions in the WHERE
     * clause in the form "VALUE = COLUMN".
     */
    public boolean supportsReverseComparison() {
        return true;
    }

    /**
     * Returns whether an aggregate query like "SELECT min(X) FROM" returns a
     * NULL row when no data matched the WHERE clause. Most DB's do.
     */
    public boolean supportNullRowForAggregateFunctions() {
        return true;
    }

    /**
     * Returns whether the database supports synatax like "X = NULL".
     */
    public boolean supportsEqualNullSyntax() {
        return true;
    }

    public boolean supportsAllAnySome() {
        return true;
    }

    /**
     * Returns whether the DB supports a TRIM function for an arbitrary
     * character.
     */
    public boolean supportsTrimChar() {
        return false;
    }

    /**
     * Returns false if stored procedures are not supported or if it is a victim
     * of CAY-148 (column name capitalization).
     */
    public boolean canMakeObjectsOutOfProcedures() {
        return supportsStoredProcedures();
    }

    /**
     * Returns whether LOBs can be inserted from test XML files.
     */
    public boolean supportsLobInsertsAsStrings() {
        return supportsLobs();
    }

    public boolean supportsFKConstraints(CompiledTable table) {
        return !"FK_OF_DIFFERENT_TYPE".equals(table.name());
    }

    public boolean supportsFKConstraints() {
        return true;
    }

    /**
     * Returns true if the target database has support for large objects (BLOB,
     * CLOB).
     */
    public boolean supportsLobs() {
        return false;
    }

    public boolean supportsLobComparisons() {
        return supportsLobs();
    }

    /**
     * Returns true if the target database has native json data type.
     */
    public boolean supportsJsonType() {
        return false;
    }

    public boolean supportsBinaryPK() {
        return true;
    }

    public boolean supportsCaseInsensitiveOrder() {
        return true;
    }

    public boolean supportsCatalogs() {
        return false;
    }

    public boolean supportsBatchPK() {
        return true;
    }

    public boolean supportsBitwiseOps() {
        return false;
    }

    protected void executeDDL(Connection con, String ddl) throws Exception {
        LOGGER.info(ddl);

        try (Statement st = con.createStatement()) {
            st.execute(ddl);
        }
    }

    protected void executeDDL(Connection con, String database, String name) throws Exception {
        executeDDL(con, ddlString(database, name));
    }

    /**
     * Returns a file under test resources DDL directory for the specified
     * database.
     */
    private String ddlString(String database, String name) {
        StringBuilder location = new StringBuilder();
        location.append("ddl/").append(database).append("/").append(name);

        InputStream resource = Thread.currentThread().getContextClassLoader().getResourceAsStream(location.toString());

        if (resource == null) {
            throw new CayenneRuntimeException("Can't find DDL file: " + location);
        }

        BufferedReader in = new BufferedReader(new InputStreamReader(resource));
        StringBuilder buf = new StringBuilder();
        try {
            String line;
            while ((line = in.readLine()) != null) {
                buf.append(line).append('\n');
            }
        } catch (IOException e) {
            throw new CayenneRuntimeException("Error reading DDL file: " + location);
        } finally {

            try {
                in.close();
            } catch (IOException e) {

            }
        }
        return buf.toString();
    }

    public boolean handlesNullVsEmptyLOBs() {
        return supportsLobs();
    }

    /**
     * Returns a map of database constraints with table names used as keys,
     * and Collections of constraint names as values.
     */
    protected Map<String, Collection<String>> getConstraints(Connection conn, CompiledMapping mapping, CompiledDataMap map,
                                                             Collection<String> includeTables) throws SQLException {

        Map<String, Collection<String>> constraintMap = new HashMap<>();

        DatabaseMetaData metadata = conn.getMetaData();

        for (String name : includeTables) {
            CompiledTable table = table(mapping, map, name);
            if (table == null) {
                continue;
            }

            // Get all constraints for the table
            try (ResultSet rs = metadata.getExportedKeys(table.catalog(), table.schema(), table.name())) {
                while (rs.next()) {
                    String fk = rs.getString("FK_NAME");
                    String fkTable = rs.getString("FKTABLE_NAME");

                    if (fk != null && fkTable != null) {
                        Collection<String> constraints = constraintMap
                                .computeIfAbsent(fkTable, k -> new HashSet<String>());
                        // use a set to avoid duplicate constraints
                        constraints.add(fk);
                    }
                }
            }
        }

        return constraintMap;
    }

    /**
     * Returns a table of the map by name, or null if the map has no such table.
     */
    protected static CompiledTable table(CompiledMapping mapping, CompiledDataMap map, String name) {
        CompiledTable table = mapping.schema().table(name);
        return table != null && table.map() == map ? table : null;
    }

    /**
     * Returns true if the map declares a procedure with the given name.
     */
    protected static boolean hasProcedure(CompiledMapping mapping, CompiledDataMap map, String name) {
        CompiledProcedure procedure = mapping.schema().procedure(name);
        return procedure != null && procedure.map() == map;
    }

    public boolean isLowerCaseNames() {
        return false;
    }

    public boolean onlyGenericNumberType() {
        return false;
    }

    public boolean supportsTimeSqlType() {
        return true;
    }

    public boolean onlyGenericDateType() {
        return false;
    }

    public boolean supportsNullBoolean() {
        return true;
    }

    public boolean supportsBoolean() {
        return true;
    }

    public boolean supportsGeneratedKeys() {
        return database.supportsGeneratedKeys();
    }

    public boolean supportsGeneratedKeysAdd() {
        return false;
    }

    public boolean supportsGeneratedKeysDrop() {
        return false;
    }

    public boolean supportsEscapeInLike() {
        return true;
    }

    public boolean supportsExpressionInHaving() {
        return true;
    }

    /**
     * Support for select like this:
     * SELECT (intColumn < 10) AS bool FROM table
     */
    public boolean supportsSelectBooleanExpression() {
        return true;
    }

    public boolean supportsExtractPart(ExtractExp.DateTimePart part) {
        return true;
    }

    public boolean supportsSerializableTransactionIsolation() {
        return false;
    }

    public boolean supportsNullComparison() {
        return true;
    }

    /**
     * Support for select like this:
     * SELECT t0.ARTIST_NAME FROM ARTIST t0 WHERE 'abc'
     */
    public boolean supportScalarAsExpression() {
        return false;
    }

    /**
     * Returns true if the target database has time type with fractional seconds.
     */
    public boolean supportsPreciseTime() {
        return true;
    }

    /**
     * Returns a SQL literal for a DATE column value given as "yyyy-MM-dd".
     */
    public String dateLiteral(String value) {
        return "'" + value + "'";
    }

    /**
     * Returns a SQL literal for a TIME column value given as "HH:mm:ss" or "HH:mm:ss.SSS".
     */
    public String timeLiteral(String value) {
        return "'" + value + "'";
    }

    /**
     * Returns a SQL literal for a TIMESTAMP column value given as "yyyy-MM-dd HH:mm:ss".
     */
    public String timestampLiteral(String value) {
        return "'" + value + "'";
    }

    /**
     * Returns an SQL expression to read the timestamp column as a String with {@code ResultSet.getString(..)}. It is
     * the column itself, unless the driver changes the value when it converts it to a String.
     */
    public String timestampAsString(String column) {
        return column;
    }

    /**
     * Returns true if a TIMESTAMP column can hold a wall-clock value that does not exist in the JVM default time
     * zone because of a DST gap (e.g. 2021-03-14 02:35 in America/New_York). False for DBs whose TIMESTAMP is an
     * instant, or whose engine normalizes such values on its own.
     */
    public boolean supportsDstGapTimestamps() {
        return true;
    }

    /**
     * Returns true if a TIMESTAMP column stores an instant rather than a wall-clock value, so that a LocalDateTime
     * is interpreted in the connection's session time zone, fixed when the connection was opened.
     */
    public boolean timestampIsInstant() {
        return false;
    }
}
