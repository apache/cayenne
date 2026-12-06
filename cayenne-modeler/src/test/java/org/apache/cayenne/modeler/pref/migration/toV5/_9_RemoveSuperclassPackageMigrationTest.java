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
package org.apache.cayenne.modeler.pref.migration.toV5;

import org.apache.cayenne.modeler.pref.InMemoryPreferences;
import org.apache.cayenne.modeler.pref.PrefsLocator;
import org.junit.jupiter.api.Test;

import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class _9_RemoveSuperclassPackageMigrationTest {

    private final PrefsLocator locator = new PrefsLocator(new InMemoryPreferences());

    @Test
    public void removesSuperclassPackage() {
        Preferences map1 = locator.modelerRoot().node("datamap/" + "map1");
        map1.put("superclassPackage", "org.example.auto");
        map1.put("url", "jdbc:x");
        Preferences map2 = locator.modelerRoot().node("datamap/" + "map2");
        map2.put("superclassPackage", "org.example2.auto");

        new _9_RemoveSuperclassPackageMigration().apply(locator);

        assertNull(map1.get("superclassPackage", null));
        assertEquals("jdbc:x", map1.get("url", null));
        assertNull(map2.get("superclassPackage", null));
    }

    @Test
    public void noDataMapPrefs() {
        new _9_RemoveSuperclassPackageMigration().apply(locator);
    }
}
