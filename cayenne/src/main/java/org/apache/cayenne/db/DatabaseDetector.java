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

import javax.sql.DataSource;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

/**
 * Creates the Database of a single SQL dialect. A detector is registered under its dialect name with
 * {@link org.apache.cayenne.CoreModuleExtender#addDatabaseDetector(String, Class)}. When the dialect is configured
 * explicitly, its detector creates the Database. Otherwise, the detector of the dialect is selected by checking which
 * one supports the database.
 *
 * @since 6.0
 */
public interface DatabaseDetector {

    /**
     * Returns whether the database described by the metadata is of the detector's dialect.
     */
    boolean supportsDatabase(DatabaseMetaData md) throws SQLException;

    /**
     * Creates a Database object of the detector's dialect for the database described by the metadata. Creates it
     * unconditionally, even if the detector does not support the database. It may use the metadata, and its
     * connection, to tune the Database to the DB.
     *
     * @param name        the name of the Database
     * @param dataSource  the DataSource of the Database
     * @param pkGenerator a custom PK generator, or null for the default generator of the database
     * @param md          the metadata of the database, read over a connection of the DataSource
     */
    Database database(String name, DataSource dataSource, PkGenerator pkGenerator, DatabaseMetaData md)
            throws SQLException;
}
