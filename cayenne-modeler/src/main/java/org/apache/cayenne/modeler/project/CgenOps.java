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

package org.apache.cayenne.modeler.project;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.gen.CgenConfigList;
import org.apache.cayenne.gen.CgenConfiguration;
import org.apache.cayenne.gen.ClassGenerationAction;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.pref.adapters.GeneralPrefs;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.cgen.CgenPaths;

import java.nio.file.Path;
import java.util.Optional;
import java.util.prefs.Preferences;

public class CgenOps {

    static final int MAX_NAME_ATTEMPTS = 1000;

    /**
     * Returns a name for a new configuration that doesn't clash with the existing ones, following the
     * same "Default", "Default1", "Default2" pattern used for newly created ObjEntities. Gives up with
     * an exception after {@link #MAX_NAME_ATTEMPTS} suffixes.
     */
    public static String createUniqueConfigName(CgenConfigList configurations) {
        String name = CgenConfigList.DEFAULT_CONFIG_NAME;
        for (int i = 1; configurations.isExist(name); i++) {
            if (i > MAX_NAME_ATTEMPTS) {
                throw new CayenneRuntimeException("Can't create a unique cgen configuration name after %d attempts",
                        MAX_NAME_ATTEMPTS);
            }
            name = CgenConfigList.DEFAULT_CONFIG_NAME + i;
        }
        return name;
    }

    public static CgenConfiguration createDefaultCgenConfiguration(DataMap map, ProjectSession session) {
        return CgenConfiguration.createDefault(map, baseDir(session).orElse(null));
    }

    /**
     * Applies the Modeler preferences to an action about to generate classes. They are only used for the settings that
     * are not defined in the project.
     */
    public static void applyPreferences(ClassGenerationAction action, ProjectSession session) {
        Preferences preferences = session.app().getPrefsLocator().appNode(GeneralPrefs.NODE);
        String encoding = new GeneralPrefs(preferences).getEncoding();
        action.setDefaultEncoding(encoding == null || encoding.isEmpty() ? null : encoding);
    }

    /**
     * Default cgen output directory: the project directory, mapped through the standard Maven layout when it applies.
     * Empty for a project that has not been saved yet.
     */
    public static Optional<Path> baseDir(ProjectSession session) {
        Project project = session.project();
        if (project == null) {
            return Optional.empty();
        }

        return CgenPaths.resourceDir(project.getLocation())
                .map(projectRoot -> CgenPaths.mavenSourceDir(projectRoot).orElse(projectRoot));
    }
}
