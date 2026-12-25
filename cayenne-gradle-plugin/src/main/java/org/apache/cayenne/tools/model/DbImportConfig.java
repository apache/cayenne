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

package org.apache.cayenne.tools.model;

import groovy.lang.MissingMethodException;
import groovy.lang.MissingPropertyException;

import java.util.Set;
import java.util.TreeSet;

/**
 * The "dbImport" block of the "cdbimport" task. The naming strategy is its only setting. The rest of the reverse
 * engineering settings are defined in the Cayenne project file.
 *
 * @since 4.0
 */
public class DbImportConfig {

    // the settings that could be defined in the build file before 6.0
    private static final Set<String> IGNORED_SETTINGS = Set.of(
            "catalog",
            "defaultPackage",
            "excludeColumn",
            "excludeColumns",
            "excludeProcedure",
            "excludeProcedures",
            "excludeRelationship",
            "excludeRelationships",
            "excludeTable",
            "excludeTables",
            "forceDataMapCatalog",
            "forceDataMapSchema",
            "includeColumn",
            "includeColumns",
            "includeProcedure",
            "includeProcedures",
            "includeTable",
            "includeTables",
            "meaningfulPkTables",
            "schema",
            "skipPrimaryKeyLoading",
            "skipRelationshipsLoading",
            "stripFromTableNames",
            "tableType",
            "tableTypes");

    private final Set<String> ignoredSettings = new TreeSet<>();

    /**
     * The name of a Java class implementing "org.apache.cayenne.dbsync.naming.ObjectNameGenerator". The default is
     * "org.apache.cayenne.dbsync.naming.DefaultObjectNameGenerator".
     */
    private String namingStrategy;

    public String getNamingStrategy() {
        return namingStrategy;
    }

    public void setNamingStrategy(String namingStrategy) {
        this.namingStrategy = namingStrategy;
    }

    public void namingStrategy(String namingStrategy) {
        setNamingStrategy(namingStrategy);
    }

    /**
     * Returns the names of the settings found in the build file, that are now defined in the Cayenne project file.
     *
     * @since 6.0
     */
    public Set<String> getIgnoredSettings() {
        return ignoredSettings;
    }

    /**
     * Called by Groovy when assigning an unknown property.
     *
     * @since 6.0
     */
    public void propertyMissing(String name, Object value) {
        if (!ignore(name)) {
            throw new MissingPropertyException(name, DbImportConfig.class);
        }
    }

    /**
     * Called by Groovy when calling an unknown method.
     *
     * @since 6.0
     */
    public Object methodMissing(String name, Object args) {
        if (!ignore(name)) {
            throw new MissingMethodException(name, DbImportConfig.class, (Object[]) args);
        }

        return null;
    }

    private boolean ignore(String name) {
        if (!IGNORED_SETTINGS.contains(name)) {
            return false;
        }

        ignoredSettings.add(name);
        return true;
    }
}
