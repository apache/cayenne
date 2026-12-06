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

package org.apache.cayenne.projecttools;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.project.Project;

import java.util.List;

/**
 * Selects the DataMap of a project that a build tool works with: the one named in the tool configuration, or the only
 * DataMap of the project, if the name is not set.
 *
 * @since 6.0
 */
public final class DataMapSelector {

    private DataMapSelector() {
    }

    /**
     * Returns the DataMap of the project with the name, or the only DataMap of the project if the name is null.
     *
     * @throws CayenneRuntimeException if there's no such DataMap, or if the name is null, and the project has no or
     *                                 more than one DataMap.
     */
    public static DataMap select(Project project, String dataMapName) {
        if (dataMapName != null) {
            DataMap dataMap = project.getDataMap(dataMapName);
            if (dataMap == null) {
                throw new CayenneRuntimeException("No DataMap '%s' in project '%s'", dataMapName, location(project));
            }
            return dataMap;
        }

        List<String> names = project.getDataMaps().stream().map(DataMap::getName).sorted().toList();
        return switch (names.size()) {
            case 1 -> project.getDataMaps().iterator().next();
            case 0 -> throw new CayenneRuntimeException("Project '%s' has no DataMaps", location(project));
            default -> throw new CayenneRuntimeException(
                    "Project '%s' has more than one DataMap: %s. Set the name of the DataMap to use",
                    location(project), names);
        };
    }

    private static Object location(Project project) {
        return project.getConfigurationSource() != null ? project.getConfigurationSource().getURL() : project.getName();
    }
}
