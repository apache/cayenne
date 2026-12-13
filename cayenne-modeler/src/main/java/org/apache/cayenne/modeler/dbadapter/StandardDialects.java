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

package org.apache.cayenne.modeler.dbadapter;

import org.apache.cayenne.db.Dialects;

import java.util.List;

/**
 * The dialects built into Cayenne. The UI shows their database names as labels, and converts them to the dialect
 * names when storing the selection. A custom dialect is entered and shown by its name, and is resolved only when a
 * DB operation is performed, with the tools extensions found on the Modeler classpath at that time. Also provides
 * the sample JDBC driver and URL of each dialect, to pre-fill a new DB connector.
 */
public final class StandardDialects {

    /**
     * The label of no explicit dialect (a null dialect), that is detected from the database.
     */
    public static final String AUTOMATIC = "Automatic";

    private record StandardDialect(String name, String label, String jdbcDriver, String jdbcUrl) {
    }

    // sorted by label
    private static final List<StandardDialect> DIALECTS = List.of(
            new StandardDialect(Dialects.DB2, "DB2",
                    "com.ibm.db2.jcc.DB2Driver",
                    "jdbc:db2://localhost:port/database"),
            // TODO: embedded Derby Mode... change to client-server once we figure it out
            new StandardDialect(Dialects.DERBY, "Derby",
                    "org.apache.derby.jdbc.EmbeddedDriver",
                    "jdbc:derby:testdb;create=true"),
            new StandardDialect(Dialects.FIREBIRD, "Firebird",
                    "org.firebirdsql.jdbc.FBDriver",
                    "jdbc:firebirdsql:localhost/3050:database.fdb"),
            new StandardDialect(Dialects.FRONTBASE, "FrontBase",
                    "jdbc.FrontBase.FBJDriver",
                    "jdbc:FrontBase://localhost/database"),
            new StandardDialect(Dialects.GENERIC, "Generic", null, null),
            new StandardDialect(Dialects.H2, "H2",
                    "org.h2.Driver",
                    "jdbc:h2:mem:database;MVCC=TRUE"),
            new StandardDialect(Dialects.HSQLDB, "HSQLDB",
                    "org.hsqldb.jdbcDriver",
                    "jdbc:hsqldb:hsql://localhost/database"),
            new StandardDialect(Dialects.INGRES, "Ingres",
                    "com.ingres.jdbc.IngresDriver",
                    "jdbc:ingres://127.0.0.1:II7/database"),
            new StandardDialect(Dialects.MYSQL, "MySQL / MariaDB",
                    "com.mysql.cj.jdbc.Driver",
                    "jdbc:mysql://localhost/database"),
            new StandardDialect(Dialects.ORACLE, "Oracle",
                    "oracle.jdbc.driver.OracleDriver",
                    "jdbc:oracle:thin:@//localhost:1521/database"),
            new StandardDialect(Dialects.POSTGRES, "PostgreSQL",
                    "org.postgresql.Driver",
                    "jdbc:postgresql://localhost:5432/database"),
            new StandardDialect(Dialects.SQLITE, "SQLite",
                    "org.sqlite.JDBC",
                    "jdbc:sqlite:testdb"),
            new StandardDialect(Dialects.SQLSERVER, "SQL Server",
                    "com.microsoft.sqlserver.jdbc.SQLServerDriver",
                    "jdbc:sqlserver://localhost:1433;databaseName=database;SelectMethod=cursor"),
            new StandardDialect(Dialects.SYBASE, "Sybase",
                    "com.sybase.jdbc2.jdbc.SybDriver",
                    "jdbc:sybase:Tds:localhost:port/database"));

    private StandardDialects() {
    }

    /**
     * Returns the labels of the standard dialects, sorted.
     */
    public static String[] labels() {
        return DIALECTS.stream().map(StandardDialect::label).toArray(String[]::new);
    }

    /**
     * Returns the dialect names of the standard dialects, in the order of their labels.
     */
    public static String[] names() {
        return DIALECTS.stream().map(StandardDialect::name).toArray(String[]::new);
    }

    /**
     * Returns the label of a standard dialect, {@link #AUTOMATIC} for a null dialect, or the name of any other one.
     */
    public static String label(String name) {
        if (name == null) {
            return AUTOMATIC;
        }

        StandardDialect dialect = byName(name);
        return dialect != null ? dialect.label() : name;
    }

    /**
     * Returns the dialect name for a combo box text: the name of a standard dialect for its label, null for
     * {@link #AUTOMATIC} or a blank text, or the trimmed text itself, that is the name of a custom dialect.
     */
    public static String name(String text) {
        if (text == null || text.isBlank() || AUTOMATIC.equals(text)) {
            return null;
        }

        for (StandardDialect dialect : DIALECTS) {
            if (dialect.label().equals(text)) {
                return dialect.name();
            }
        }
        return text.trim();
    }

    /**
     * Returns the sample JDBC driver class of a standard dialect, or null if there is none.
     */
    public static String jdbcDriver(String name) {
        StandardDialect dialect = byName(name);
        return dialect != null ? dialect.jdbcDriver() : null;
    }

    /**
     * Returns the sample JDBC URL of a standard dialect, or null if there is none.
     */
    public static String jdbcUrl(String name) {
        StandardDialect dialect = byName(name);
        return dialect != null ? dialect.jdbcUrl() : null;
    }

    private static StandardDialect byName(String name) {
        for (StandardDialect dialect : DIALECTS) {
            if (dialect.name().equals(name)) {
                return dialect;
            }
        }
        return null;
    }
}
