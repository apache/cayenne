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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DataMapPrefsTest {

    private final Preferences root = Preferences.userRoot()
            .node("cayenne-test/" + UUID.randomUUID().toString().replace("-", ""));
    private final DataMapPrefs prefs = new DataMapPrefs(root);

    @AfterEach
    public void cleanup() throws BackingStoreException {
        root.removeNode();
    }

    // --- connector ---

    @Test
    public void getConnectorReturnsNullWhenNoUrlSet() {
        assertNull(prefs.getConnector());
    }

    @Test
    public void getConnectorReturnsConnectorWhenUrlIsSet() {
        root.put(DBConnector.URL_PROPERTY, "jdbc:h2:mem");
        assertNotNull(prefs.getConnector());
    }

    @Test
    public void getConnectorRoundtrip() {
        DBConnector c = new DBConnector();
        c.setUrl("jdbc:h2:mem:test");
        c.setUserName("sa");
        c.setPassword("secret");
        c.setJdbcDriver("org.h2.Driver");
        c.setDialect("h2");
        prefs.setConnector(c);

        DBConnector loaded = prefs.getConnector();
        assertNotNull(loaded);
        assertEquals("jdbc:h2:mem:test", loaded.getUrl());
        assertEquals("sa", loaded.getUserName());
        assertEquals("secret", loaded.getPassword());
        assertEquals("org.h2.Driver", loaded.getJdbcDriver());
        assertEquals("h2", loaded.getDialect());
    }

    @Test
    public void setConnectorNullFieldsRemoveKeys() {
        DBConnector c = new DBConnector();
        c.setUrl("jdbc:h2:mem");
        c.setUserName("sa");
        prefs.setConnector(c);

        DBConnector sparse = new DBConnector();
        sparse.setUrl("jdbc:h2:mem");
        prefs.setConnector(sparse);

        assertNull(root.get(DBConnector.USER_NAME_PROPERTY, null));
    }

    @Test
    public void removeConnector() {
        DBConnector c = new DBConnector();
        c.setUrl("jdbc:h2:mem");
        c.setUserName("sa");
        c.setDialect("h2");
        prefs.setConnector(c);

        prefs.removeConnector();

        assertNull(prefs.getConnector());
        assertFalse(prefs.hasDialect());
        assertNull(root.get(DBConnector.USER_NAME_PROPERTY, null));
    }

    // --- hasDialect ---

    @Test
    public void hasDialectFalseWhenNotSet() {
        assertFalse(prefs.hasDialect());
    }

    @Test
    public void hasDialectTrueWhenSet() {
        root.put(DBConnector.DIALECT_PROPERTY, "h2");
        assertTrue(prefs.hasDialect());
    }

    @Test
    public void hasDialectTrueWhenLegacyAdapterSet() {
        root.put(DBConnector.URL_PROPERTY, "jdbc:h2:mem");
        root.put(DBConnector.LEGACY_DB_ADAPTER_PROPERTY, "org.apache.cayenne.dba.h2.H2Adapter");
        assertTrue(prefs.hasDialect());
        assertEquals("h2", prefs.getConnector().getDialect());
    }
}
