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

package org.apache.cayenne.modeler.pref.dbconnector;

import org.apache.cayenne.project.DataSourceDescriptor;
import org.apache.cayenne.project.upgrade.UpgradeHandler_V15;

import java.util.Objects;
import java.util.prefs.Preferences;

/**
 * Configuration record for a named database connection profile stored in user preferences.
 * Holds the five connection parameters (dialect, driver, url, user, password). Runtime
 * operations (creating a live {@code DataSource} or {@code Database}) are in
 * {@code DBConnectorFactory} in the Modeler module.
 */
public class DBConnector {

    public static final String DIALECT_PROPERTY = "dialect";

    // the Database class name stored by the Modeler before 6.0, that shares the preferences with 6.0
    public static final String LEGACY_DB_ADAPTER_PROPERTY = "dbAdapter";

    public static final String JDBC_DRIVER_PROPERTY = "jdbcDriver";
    public static final String PASSWORD_PROPERTY = "password";
    public static final String URL_PROPERTY = "url";
    public static final String USER_NAME_PROPERTY = "userName";

    private String dialect;
    private String jdbcDriver;
    private String password;
    private String url;
    private String userName;

    /**
     * Returns the dialect name of the database, or null if the dialect is to be detected.
     *
     * @since 6.0
     */
    public String getDialect() {
        return dialect;
    }

    /**
     * @since 6.0
     */
    public void setDialect(String dialect) {
        this.dialect = dialect;
    }

    /**
     * Reads the dialect stored in the preferences node. The connectors stored before 6.0 have the Database class
     * name instead, converted to the dialect name, unless it is a custom adapter, that is then detected.
     *
     * @since 6.0
     */
    public static String loadDialect(Preferences prefs) {
        String dialect = prefs.get(DIALECT_PROPERTY, null);
        if (dialect != null) {
            // an empty dialect is stored for "detect", so that the legacy adapter is not read again
            return dialect.isEmpty() ? null : dialect;
        }

        String adapter = prefs.get(LEGACY_DB_ADAPTER_PROPERTY, null);
        return adapter != null ? UpgradeHandler_V15.dialectForAdapter(adapter) : null;
    }

    /**
     * Stores the dialect in the preferences node. The legacy Database class name is left in place for the Modeler
     * versions before 6.0, that share the preferences.
     *
     * @since 6.0
     */
    public static void storeDialect(Preferences prefs, String dialect) {
        prefs.put(DIALECT_PROPERTY, dialect != null ? dialect : "");
    }

    public String getJdbcDriver() {
        return jdbcDriver;
    }

    public void setJdbcDriver(final String jdbcDriver) {
        this.jdbcDriver = jdbcDriver;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(final String password) {
        this.password = password;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(final String url) {
        this.url = url;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(final String userName) {
        this.userName = userName;
    }

    /**
     * Copies this connector's values into another {@link DBConnector}.
     * Returns {@code true} if any field changed.
     */
    public boolean copyTo(DBConnector connector) {
        boolean updated = false;

        if (!Objects.equals(connector.getUrl(), getUrl())) {
            connector.setUrl(getUrl());
            updated = true;
        }

        if (!Objects.equals(connector.getUserName(), getUserName())) {
            connector.setUserName(getUserName());
            updated = true;
        }

        if (!Objects.equals(connector.getPassword(), getPassword())) {
            connector.setPassword(getPassword());
            updated = true;
        }

        if (!Objects.equals(connector.getJdbcDriver(), getJdbcDriver())) {
            connector.setJdbcDriver(getJdbcDriver());
            updated = true;
        }

        if (!Objects.equals(connector.getDialect(), getDialect())) {
            connector.setDialect(getDialect());
            updated = true;
        }

        return updated;
    }

    /**
     * Updates a {@link DataSourceDescriptor} with this connector's values.
     * Returns {@code true} if any field changed.
     */
    public boolean copyTo(final DataSourceDescriptor dataSourceInfo) {
        boolean updated = false;

        if (!Objects.equals(dataSourceInfo.getDataSourceUrl(), getUrl())) {
            dataSourceInfo.setDataSourceUrl(getUrl());
            updated = true;
        }

        if (!Objects.equals(dataSourceInfo.getUserName(), getUserName())) {
            dataSourceInfo.setUserName(getUserName());
            updated = true;
        }

        if (!Objects.equals(dataSourceInfo.getPassword(), getPassword())) {
            dataSourceInfo.setPassword(getPassword());
            updated = true;
        }

        if (!Objects.equals(dataSourceInfo.getJdbcDriver(), getJdbcDriver())) {
            dataSourceInfo.setJdbcDriver(getJdbcDriver());
            updated = true;
        }

        return updated;
    }
}
