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
package org.apache.cayenne.modeler.pref.migration.toV6;

import org.apache.cayenne.modeler.pref.InMemoryPreferences;
import org.apache.cayenne.modeler.pref.PrefsLocator;
import org.junit.jupiter.api.Test;

import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class _10_LogConsoleDockMigrationTest {

    private final PrefsLocator locator = new PrefsLocator(new InMemoryPreferences());

    @Test
    public void consoleShown() {
        locator.appNode("logConsole").putBoolean("showLogConsole", true);

        new _10_LogConsoleDockMigration().apply(locator);

        Preferences dock = locator.appNode("ui/frame/dock");
        assertEquals("log", dock.get("open", null));
        assertEquals("log", dock.get("selected", null));
        assertTrue(locator.appNode("logConsole").getBoolean("showLogConsole", false));
    }

    @Test
    public void consoleNotShown() {
        locator.appNode("logConsole").putBoolean("showLogConsole", false);

        new _10_LogConsoleDockMigration().apply(locator);

        assertNull(locator.appNode("ui/frame/dock").get("open", null));
    }

    @Test
    public void noConsolePrefs() {
        new _10_LogConsoleDockMigration().apply(locator);

        assertNull(locator.appNode("ui/frame/dock").get("open", null));
    }
}
