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

import org.apache.cayenne.modeler.pref.PreferenceMigration;
import org.apache.cayenne.modeler.pref.PrefsLocator;
import org.apache.cayenne.modeler.pref.adapters.DockPrefs;

import java.util.prefs.Preferences;

/**
 * Opens the log in the main frame dock if the log console was shown before the dock was introduced. Leaves the
 * legacy "showLogConsole" flag intact, as the Modeler 5.0 still reads it from the shared tree.
 *
 * @since 6.0
 */
public class _10_LogConsoleDockMigration implements PreferenceMigration {

    private static final String LEGACY_NODE = "logConsole";
    private static final String LEGACY_KEY = "showLogConsole";

    static final String DOCK_NODE = "ui/frame/dock";
    static final String LOG_ID = "log";

    @Override
    public int version() {
        return 10;
    }

    @Override
    public void apply(PrefsLocator locator) {
        if (locator.appNode(LEGACY_NODE).getBoolean(LEGACY_KEY, false)) {
            Preferences dock = locator.appNode(DOCK_NODE);
            dock.put(DockPrefs.OPEN, LOG_ID);
            dock.put(DockPrefs.SELECTED, LOG_ID);
        }
    }
}
