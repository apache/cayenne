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

import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.gen.CgenConfigList;
import org.apache.cayenne.gen.CgenConfiguration;
import org.apache.cayenne.gen.ClassGenerationAction;
import org.apache.cayenne.gen.ClassGenerationActionFactory;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.spi.ModuleLoader;
import org.apache.cayenne.di.Module;
import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.DynamicAttribute;
import org.apache.tools.ant.types.Path;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * An Ant task to perform class generation based on CayenneDataMap.
 *
 * @since 3.0
 */
public class CayenneGeneratorTask extends CayenneTask implements DynamicAttribute {

    // the settings that could be defined in the build file before 6.0. Ant passes the names in lower case
    private static final Set<String> IGNORED_SETTINGS = Set.of(
            "createpkproperties",
            "createpropertynames",
            "datamapsupertemplate",
            "datamaptemplate",
            "destdir",
            "embeddablesupertemplate",
            "embeddabletemplate",
            "encoding",
            "excludeembeddablespattern",
            "excludeentities",
            "externaltoolconfig",
            "includeentities",
            "makepairs",
            "mode",
            "outputpattern",
            "overwrite",
            "superpkg",
            "supertemplate",
            "template",
            "usepkgpath");

    private final Set<String> ignoredSettings = new TreeSet<>();

    private AntLogger logger;

    protected File[] additionalProjects;

    private transient Injector injector;

    public CayenneGeneratorTask() {
    }

    /**
     * Executes the task. It will be called by ant framework.
     */
    @Override
    public void execute() throws BuildException {
        validateAttributes();

        ClassLoader loader = Thread.currentThread().getContextClassLoader();

        List<Module> modules = new ArrayList<>(
                new ModuleLoader().load(CayenneToolsModuleProvider.class, CayenneGeneratorTask.class.getClassLoader()));
        modules.add(new ToolsModule(LoggerFactory.getLogger(CayenneGeneratorTask.class)));
        injector = DIBootstrap.createInjector(modules);

        logger = new AntLogger(this);
        if (!ignoredSettings.isEmpty()) {
            logger.warn("The following 'cgen' settings are no longer supported in the build file and are ignored: "
                    + String.join(", ", ignoredSettings)
                    + ". Define them in the <cgen> section of the DataMap in the Cayenne project file.");
        }

        CayenneGeneratorMapLoaderAction loadAction = new CayenneGeneratorMapLoaderAction(injector);

        loadAction.setProjectFile(cayenneProject);
        loadAction.setDataMapName(dataMap);
        loadAction.setAdditionalProjectFiles(additionalProjects);
        try {
            Thread.currentThread().setContextClassLoader(CayenneGeneratorTask.class.getClassLoader());

            DataMap dataMap = loadAction.getMainDataMap();
            for (ClassGenerationAction action : createActions(dataMap)) {
                action.prepareArtifacts();
                action.execute();
            }
        } catch (Exception e) {
            throw new BuildException(e);
        } finally {
            Thread.currentThread().setContextClassLoader(loader);
        }
    }

    private List<ClassGenerationAction> createActions(DataMap dataMap) {
        List<ClassGenerationAction> actions = new ArrayList<>();
        for (CgenConfiguration configuration : buildConfigurations(dataMap)) {
            actions.add(injector.getInstance(ClassGenerationActionFactory.class).createAction(configuration, logger));
        }
        return actions;
    }

    List<CgenConfiguration> buildConfigurations(DataMap dataMap) {
        CgenConfigList cgenConfigList = new CgenConfigList(dataMap);
        if (cgenConfigList.isEmpty()) {
            logger.info("Using default cgen config.");
            return List.of(CgenConfiguration.createDefault(dataMap, null));
        }

        logger.info("Using cgen config from dataMap");
        return cgenConfigList.getAll();
    }

    /**
     * Called by Ant for the attributes that have no setters. Ignores the class generation settings that are now
     * defined in the Cayenne project file.
     *
     * @since 6.0
     */
    @Override
    public void setDynamicAttribute(String name, String value) {
        if (!IGNORED_SETTINGS.contains(name)) {
            throw new BuildException("cgen doesn't support the \"" + name + "\" attribute");
        }

        ignoredSettings.add(name);
    }

    /**
     * Validates attributes that are not related to internal DefaultClassGenerator. Throws
     * BuildException if attributes are invalid.
     */
    protected void validateAttributes() throws BuildException {
        if (cayenneProject == null) {
            throw new BuildException("The 'cayenneProject' attribute must be set.");
        }
    }

    /**
     * Sets the additional Cayenne project files, with the DataMaps the generated DataMap refers to.
     *
     * @since 6.0
     */
    public void setAdditionalProjects(Path additionalProjectsPath) {
        String[] additionalProjectFilenames = additionalProjectsPath.list();
        this.additionalProjects = new File[additionalProjectFilenames.length];

        for (int i = 0; i < additionalProjectFilenames.length; i++) {
            additionalProjects[i] = new File(additionalProjectFilenames[i]);
        }
    }

    /**
     * Not supported since 6.0, as the DataMaps are stored in the project files. Use "additionalProjects".
     *
     * @deprecated since 6.0
     */
    @Deprecated(since = "6.0")
    public void setAdditionalMaps(Path additionalMapsPath) {
        throw removedAttribute("additionalMaps", "'additionalProjects'");
    }
}
