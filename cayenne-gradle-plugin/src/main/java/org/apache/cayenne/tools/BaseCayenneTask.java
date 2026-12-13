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

import java.io.File;

import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.InvalidUserDataException;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Optional;

/**
 * @since 4.0
 */
public class BaseCayenneTask extends DefaultTask {

    /**
     * Cayenne project file ({@code cayenne-*.xml}) with the DataMap to use.
     */
    private File cayenneProject;

    private String cayenneProjectFileName;

    /**
     * The name of the DataMap of the project to use. Optional, if the project has a single DataMap.
     */
    private String dataMap;

    /**
     * @since 6.0
     */
    @Internal
    public File getCayenneProject() {
        return cayenneProject;
    }

    /**
     * @since 6.0
     */
    public void setCayenneProject(File cayenneProject) {
        this.cayenneProject = cayenneProject;
    }

    /**
     * @since 6.0
     */
    public void setCayenneProject(String cayenneProjectFileName) {
        this.cayenneProjectFileName = cayenneProjectFileName;
    }

    /**
     * @since 6.0
     */
    public void cayenneProject(File cayenneProject) {
        setCayenneProject(cayenneProject);
    }

    /**
     * @since 6.0
     */
    public void cayenneProject(String cayenneProjectFileName) {
        setCayenneProject(cayenneProjectFileName);
    }

    /**
     * @since 6.0
     */
    @Input
    @Optional
    public String getDataMap() {
        return dataMap;
    }

    /**
     * @since 6.0
     */
    public void setDataMap(String dataMap) {
        this.dataMap = dataMap;
    }

    /**
     * @since 6.0
     */
    public void dataMap(String dataMap) {
        setDataMap(dataMap);
    }

    /**
     * Not supported since 6.0, as the DataMaps are stored in the project file. Use "cayenneProject" and "dataMap".
     *
     * @deprecated since 6.0
     */
    @Deprecated(since = "6.0")
    public void setMap(Object map) {
        throw removedProperty("map", "'cayenneProject' and 'dataMap'");
    }

    /**
     * @deprecated since 6.0
     */
    @Deprecated(since = "6.0")
    public void map(Object map) {
        setMap(map);
    }

    /**
     * Returns the Cayenne project file of the task, or the default one of the "cayenne" extension.
     *
     * @since 6.0
     */
    @Internal
    public File getCayenneProjectFile() {
        if (cayenneProject != null) {
            return cayenneProject;
        }

        if (cayenneProjectFileName == null) {
            cayenneProjectFileName = getProject().getExtensions().getByType(GradleCayenneExtension.class)
                    .getDefaultProject();
        }

        if (cayenneProjectFileName != null) {
            return getProject().file(cayenneProjectFileName);
        }

        throw new InvalidUserDataException("No Cayenne project configured in task or in cayenne.defaultProject.");
    }

    // fails on the properties of the build files written for the projects with separate DataMap files
    static GradleException removedProperty(String name, String replacement) {
        return new GradleException("'" + name + "' property is no longer supported, as the DataMaps are stored in "
                + "the Cayenne project file since 6.0. Use " + replacement + " instead.");
    }

    // fails on the "adapter" property of the build files written before 6.0
    static GradleException renamedAdapterProperty() {
        return new GradleException("'adapter' property is no longer supported since 6.0. Use 'dialect' with the "
                + "dialect name of the database (e.g. 'postgres') instead.");
    }
}
