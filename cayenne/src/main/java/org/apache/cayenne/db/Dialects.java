/*****************************************************************
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 * <p/>
 * https://www.apache.org/licenses/LICENSE-2.0
 * <p/>
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 ****************************************************************/
package org.apache.cayenne.db;

import org.apache.cayenne.CayenneRuntimeException;

import java.util.regex.Pattern;

/**
 * Names of the SQL dialects of the databases supported by Cayenne. A dialect name identifies a database type wherever
 * it has to be named: when configuring a Database, in the per-database SQL of a query, in the tools configuration.
 * The names listed here are those of the built-in dialects. Custom dialects can be registered with
 * {@link org.apache.cayenne.CoreModuleExtender#addDatabaseDetector(String, Class)}.
 *
 * @since 6.0
 */
public final class Dialects {

    /**
     * A generic dialect of any JDBC database, used when no specific dialect matches the database.
     */
    public static final String GENERIC = "generic";

    public static final String DB2 = "db2";
    public static final String DERBY = "derby";
    public static final String FIREBIRD = "firebird";
    public static final String FRONTBASE = "frontbase";
    public static final String H2 = "h2";
    public static final String HSQLDB = "hsqldb";
    public static final String INGRES = "ingres";
    public static final String MYSQL = "mysql";
    public static final String ORACLE = "oracle";
    public static final String POSTGRES = "postgres";
    public static final String SQLITE = "sqlite";
    public static final String SQLSERVER = "sqlserver";
    public static final String SYBASE = "sybase";

    private static final Pattern NAME_PATTERN = Pattern.compile("[a-z][a-z0-9_-]*");

    private Dialects() {
    }

    /**
     * Checks that the String is a well-formed dialect name, i.e. a short lowercase name like "postgres", returning
     * the name unchanged. This catches the Database class names that identified databases before Cayenne 6.0.
     *
     * @throws CayenneRuntimeException if the name is not well-formed
     */
    public static String checkName(String dialect) {
        if (dialect == null || !NAME_PATTERN.matcher(dialect).matches()) {
            throw new CayenneRuntimeException(
                    "Invalid dialect name '%s'. Expected a lowercase name like '%s' (a DbAdapter class name is no "
                            + "longer accepted)", dialect, POSTGRES);
        }
        return dialect;
    }
}
