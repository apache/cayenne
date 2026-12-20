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
package org.apache.cayenne.modeler.pref.adapters;

import org.apache.cayenne.modeler.pref.dbconnector.DBConnector;
import org.apache.cayenne.modeler.pref.PrefsAdapter;

import java.util.prefs.Preferences;

public final class DataMapPrefs extends PrefsAdapter {

    public DataMapPrefs(Preferences prefs) {
        super(prefs);
    }

    /**
     * Returns connection info stored in this DataMap's preferences, or null if no
     * connection has been configured (URL not set).
     */
    public DBConnector getConnector() {
        if (prefs.get(DBConnector.URL_PROPERTY, null) == null) {
            return null;
        }
        DBConnector connector = new DBConnector();
        connector.setDialect(DBConnector.loadDialect(prefs));
        connector.setUrl(prefs.get(DBConnector.URL_PROPERTY, null));
        connector.setUserName(prefs.get(DBConnector.USER_NAME_PROPERTY, null));
        connector.setPassword(prefs.get(DBConnector.PASSWORD_PROPERTY, null));
        connector.setJdbcDriver(prefs.get(DBConnector.JDBC_DRIVER_PROPERTY, null));
        return connector;
    }

    public void setConnector(DBConnector connector) {
        DBConnector.storeDialect(prefs, connector.getDialect());
        putOrRemove(DBConnector.URL_PROPERTY, connector.getUrl());
        putOrRemove(DBConnector.USER_NAME_PROPERTY, connector.getUserName());
        putOrRemove(DBConnector.PASSWORD_PROPERTY, connector.getPassword());
        putOrRemove(DBConnector.JDBC_DRIVER_PROPERTY, connector.getJdbcDriver());
    }

    /**
     * Removes the connection settings of the DataMap.
     */
    public void removeConnector() {
        prefs.remove(DBConnector.DIALECT_PROPERTY);
        prefs.remove(DBConnector.LEGACY_DB_ADAPTER_PROPERTY);
        prefs.remove(DBConnector.URL_PROPERTY);
        prefs.remove(DBConnector.USER_NAME_PROPERTY);
        prefs.remove(DBConnector.PASSWORD_PROPERTY);
        prefs.remove(DBConnector.JDBC_DRIVER_PROPERTY);
    }

    /**
     * Returns whether a connector was stored for the DataMap, by this or an older Modeler version.
     *
     * @since 6.0
     */
    public boolean hasDialect() {
        return prefs != null && (prefs.get(DBConnector.DIALECT_PROPERTY, null) != null
                || prefs.get(DBConnector.LEGACY_DB_ADAPTER_PROPERTY, null) != null);
    }
}
