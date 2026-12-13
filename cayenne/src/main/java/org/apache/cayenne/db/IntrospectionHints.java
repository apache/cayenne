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

package org.apache.cayenne.db;

import org.apache.cayenne.db.generic.GenericIntrospectionHints;

import java.util.List;

/**
 * How to read the existing schema of a database from its JDBC metadata ("introspection"): which table types are
 * tables and views, which catalogs and schemas are system ones, whether a connection sees more than one catalog, and
 * how to correct the column types the driver reports imprecisely. Used by DB import (reverse engineering), the
 * schema comparison of the dbsync tools, and the runtime schema update strategies that check for existing tables.
 * Covers reading the schema only: the DDL to change it is in {@link DDLGenerator}, and the runtime capabilities of
 * the database (e.g. generated keys) are in {@link Database}.
 * <p>
 * {@link GenericIntrospectionHints} has the generic hints, and is the superclass of the database-specific ones. A
 * {@link Database} creates its hints on demand, as the runtime rarely needs them.
 *
 * @see Database#getIntrospectionHints()
 * @since 6.0
 */
public interface IntrospectionHints {

    /**
     * Returns true if a connection can access the objects of more than one catalog of the database. If not (e.g.
     * PostgreSQL, whose catalogs are separate databases), the catalog is left out of the imported DataMap, as the
     * connection can only see the catalog it is connected to.
     */
    boolean supportsCrossCatalogAccess();

    /**
     * Returns the name of the table type (as returned by <code>DatabaseMetaData.getTableTypes</code>) for a simple
     * user table.
     */
    String tableType();

    /**
     * Returns the name of the table type (as returned by <code>DatabaseMetaData.getTableTypes</code>) for a view.
     */
    String viewType();

    /**
     * Returns the system catalogs, that are excluded from the import.
     */
    List<String> systemCatalogs();

    /**
     * Returns the system schemas, that are excluded from the import.
     */
    List<String> systemSchemas();

    /**
     * Returns the type to import a column with, given its type reported by the JDBC driver. Corrects the types that
     * the driver of the database reports imprecisely. The generic hints return the reported type unchanged.
     */
    JdbcColumnType translateColumnType(JdbcColumnType reported);
}
