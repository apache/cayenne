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

import org.apache.cayenne.modeler.pref.PreferenceMigration;
import org.apache.cayenne.modeler.pref.PrefsLocator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Removes the "superclassPackage" key from the DataMap preferences. The Modeler used to write it on every change of
 * the DataMap default package, but nothing ever read it. Neither the Modeler 5.0 nor 6.0 reads it, so removing it
 * from the shared tree is safe for both.
 *
 * @since 6.0
 */
public class _9_RemoveSuperclassPackageMigration implements PreferenceMigration {

    private static final Logger LOGGER = LoggerFactory.getLogger(_9_RemoveSuperclassPackageMigration.class);

    private static final String DATAMAP_ROOT_NODE = "datamap";
    private static final String SUPERCLASS_PACKAGE_KEY = "superclassPackage";

    @Override
    public int version() {
        return 9;
    }

    @Override
    public void apply(PrefsLocator locator) {
        Preferences modelerRoot = locator.modelerRoot();
        try {
            if (!modelerRoot.nodeExists(DATAMAP_ROOT_NODE)) {
                return;
            }

            Preferences root = modelerRoot.node(DATAMAP_ROOT_NODE);
            for (String childName : root.childrenNames()) {
                root.node(childName).remove(SUPERCLASS_PACKAGE_KEY);
            }
        } catch (BackingStoreException e) {
            LOGGER.warn("Error removing '{}' from the DataMap preferences", SUPERCLASS_PACKAGE_KEY, e);
        }
    }
}
