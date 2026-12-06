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
package org.apache.cayenne.tools;

import org.apache.cayenne.CayenneRuntimeException;
import java.net.MalformedURLException;
import org.apache.cayenne.resource.URLResource;
import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.projecttools.DataMapSelector;
import java.io.File;

import org.apache.cayenne.di.Injector;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.EntityResolver;
import org.apache.cayenne.project.Project;

/**
 * Loads a DataMap from a Cayenne project, with an entity namespace shared by all the DataMaps of the project and of
 * the additional projects.
 *
 * @since 3.0
 */
class CayenneGeneratorMapLoaderAction {

    private File projectFile;
    private String dataMapName;
    private File[] additionalProjectFiles;
    private DataMap mainDataMap;

    private transient Injector injector;

    CayenneGeneratorMapLoaderAction(Injector injector) {
        this.injector = injector;
    }

    DataMap getMainDataMap() {
        if (mainDataMap == null) {
            Project project = loadProject(projectFile);
            DataMap mainDataMap = DataMapSelector.select(project, dataMapName);

            EntityResolver entityResolver = new EntityResolver();
            addDataMaps(entityResolver, project);
            if (additionalProjectFiles != null) {
                for (File additionalProjectFile : additionalProjectFiles) {
                    addDataMaps(entityResolver, loadProject(additionalProjectFile));
                }
            }

            this.mainDataMap = mainDataMap;
        }

        return mainDataMap;
    }

    private Project loadProject(File file) {
        try {
            return injector.getInstance(ProjectLoader.class).load(new URLResource(file.toURI().toURL()));
        } catch (MalformedURLException e) {
            throw new CayenneRuntimeException("Invalid Cayenne project file: '%s'", e, file);
        }
    }

    private static void addDataMaps(EntityResolver entityResolver, Project project) {
        for (DataMap dataMap : project.getDataMaps()) {
            entityResolver.addDataMap(dataMap);
            dataMap.setNamespace(entityResolver);
        }
    }

    void setProjectFile(File projectFile) {
        this.projectFile = projectFile;
    }

    void setDataMapName(String dataMapName) {
        this.dataMapName = dataMapName;
    }

    void setAdditionalProjectFiles(File[] additionalProjectFiles) {
        this.additionalProjectFiles = additionalProjectFiles;
    }
}
