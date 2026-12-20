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

package org.apache.cayenne.modeler.dbconnector;

import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.datasource.CayenneDataSource;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.modeler.pref.dbconnector.DBConnector;
import org.apache.cayenne.modeler.service.classloader.ModelerClassLoader;
import org.apache.cayenne.util.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Driver;
import java.sql.SQLException;

/**
 * Creates live {@code DataSource} and {@code Database} instances from a {@link DBConnector}
 * configuration, using a {@link ModelerClassLoader} to load the JDBC driver at runtime.
 */
public class DBConnectorFactory {

    private static final Logger LOGGER = LoggerFactory.getLogger(DBConnectorFactory.class);

    private final ModelerClassLoader classLoader;

    public DBConnectorFactory(ModelerClassLoader classLoader) {
        this.classLoader = classLoader;
    }

    public Database makeDatabase(DBConnector connector, DatabaseFactories databaseFactories) throws Exception {
        return databaseFactories.database(connector.getDialect(), null, makeDataSource(connector), null);
    }

    public DataSource makeDataSource(DBConnector connector) throws SQLException {
        try {
            return CayenneDataSource.of(connector.getUrl())
                    .driver(loadDriver(connector))
                    .userName(connector.getUserName())
                    .password(connector.getPassword())
                    .build();
        } catch (SQLException e) {
            LOGGER.warn("DataSource error.", e);
            throw e;
        }
    }

    private Driver loadDriver(DBConnector connector) throws SQLException {
        if (connector.getJdbcDriver() == null) {
            throw new SQLException("No JDBC driver set.");
        }

        if (connector.getUrl() == null) {
            throw new SQLException("No DB URL set.");
        }

        if (!Util.isBlank(connector.getPassword()) && Util.isBlank(connector.getUserName())) {
            throw new SQLException("No username when password is set.");
        }

        try {
            return classLoader.loadClass(Driver.class, connector.getJdbcDriver())
                    .getDeclaredConstructor()
                    .newInstance();
        } catch (Throwable th) {
            throw new SQLException("Driver load error: " + Util.unwindException(th).getLocalizedMessage());
        }
    }
}
