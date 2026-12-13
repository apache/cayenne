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
import org.apache.cayenne.CoreModule;
import org.apache.cayenne.di.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * Creates the Databases, i.e. the Java objects the runtime and the tools access the DBs with, for a DataSource. The
 * Database of an explicit dialect is created by the detector of that dialect, otherwise the dialect is detected by
 * checking which detector supports the DB. The detectors are the built-in ones and those contributed by the user with
 * {@link org.apache.cayenne.CoreModuleExtender#addDatabaseDetector(String, Class)}. A user detector registered under
 * a built-in dialect name replaces the built-in detector.
 *
 * @since 6.0
 */
public class DatabaseFactory {

    private static final Logger LOGGER = LoggerFactory.getLogger(DatabaseFactory.class);

    // in detection order: the user detectors, then the built-in ones not replaced by the user, then "generic", that
    // matches any database
    private final Map<String, DatabaseDetector> detectors;

    public DatabaseFactory(
            @Inject(CoreModule.BUILT_IN_DATABASE_DETECTORS_MAP) Map<String, DatabaseDetector> builtInDetectors,
            @Inject(CoreModule.DATABASE_DETECTORS_MAP) Map<String, DatabaseDetector> userDetectors) {

        this.detectors = new LinkedHashMap<>(userDetectors);
        builtInDetectors.forEach(this.detectors::putIfAbsent);

        DatabaseDetector fallback = this.detectors.remove(Dialects.GENERIC);
        if (fallback != null) {
            this.detectors.put(Dialects.GENERIC, fallback);
        }
    }

    /**
     * Returns a new Database for the DataSource: of the given dialect, if it is not null, or detected otherwise. Reads
     * the database metadata over a connection of its own, outside the current transaction, if any.
     *
     * @param name        the name of the Database, may be null for a Database that is not a part of a runtime
     * @param pkGenerator a custom PK generator, or null to use the default generator of the database
     * @throws CayenneRuntimeException if the dialect is not registered, no detector supports the database, or the
     *                                 database can't be accessed
     */
    public Database database(String dialect, String name, DataSource dataSource, PkGenerator pkGenerator) {
        try (Connection c = dataSource.getConnection()) {
            DatabaseMetaData md = c.getMetaData();
            return dialect != null
                    ? databaseForDialect(dialect, name, dataSource, pkGenerator, md)
                    : detectDatabase(name, dataSource, pkGenerator, md);
        } catch (SQLException e) {
            throw new CayenneRuntimeException("Error reading the database metadata: " + e.getLocalizedMessage(), e);
        }
    }

    /**
     * Throws if the dialect is not registered. Allows to validate an explicit dialect before there is a database
     * connection to create the Database.
     */
    public void checkRegistered(String dialect) {
        if (!detectors.containsKey(dialect)) {
            throw new CayenneRuntimeException("Unknown dialect '%s'. Registered dialects: %s", dialect,
                    new TreeSet<>(detectors.keySet()));
        }
    }

    private Database databaseForDialect(
            String dialect,
            String name,
            DataSource dataSource,
            PkGenerator pkGenerator,
            DatabaseMetaData md) {

        checkRegistered(dialect);
        try {
            return checkDialect(dialect, detectors.get(dialect).database(name, dataSource, pkGenerator, md));
        } catch (SQLException e) {
            throw new CayenneRuntimeException("Error creating the Database of dialect '%s': %s", e, dialect,
                    e.getLocalizedMessage());
        }
    }

    // the user detectors are tried first, then the built-in ones. The "generic" dialect is the fallback for a
    // database not matched by any other detector
    private Database detectDatabase(String name, DataSource dataSource, PkGenerator pkGenerator, DatabaseMetaData md) {
        try {
            for (Map.Entry<String, DatabaseDetector> e : detectors.entrySet()) {
                if (e.getValue().supportsDatabase(md)) {
                    Database database = checkDialect(
                            e.getKey(),
                            e.getValue().database(name, dataSource, pkGenerator, md));
                    LOGGER.info("Detected database '{}', created {}", md.getDatabaseProductName(),
                            database.getClass().getName());
                    return database;
                }
            }

            throw new CayenneRuntimeException("No DatabaseDetector supports the database: %s %s",
                    md.getDatabaseProductName(), md.getDatabaseProductVersion());
        } catch (SQLException e) {
            throw new CayenneRuntimeException("Error detecting database type: " + e.getLocalizedMessage(), e);
        }
    }

    // the database's own dialect selects the dialect SQL of the queries, so it must match the name it is registered
    // with
    private static Database checkDialect(String dialect, Database database) {
        if (!dialect.equals(database.getDialect())) {
            throw new CayenneRuntimeException(
                    "The detector of dialect '%s' created Database %s, whose getDialect() is '%s'",
                    dialect, database.getClass().getName(), database.getDialect());
        }
        return database;
    }
}
