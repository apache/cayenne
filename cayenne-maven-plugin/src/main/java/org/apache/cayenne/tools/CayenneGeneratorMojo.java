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
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Maven mojo to perform class generation from data cgenConfiguration. This class is an Maven
 * adapter to DefaultClassGenerator class.
 *
 * @since 3.0
 */
@Mojo(name = "cgen", defaultPhase = LifecyclePhase.GENERATE_SOURCES)
public class CayenneGeneratorMojo extends AbstractMojo {

    /**
     * Not supported since 6.0, as the DataMaps are stored in the project files. Use "additionalProjects". Kept to
     * fail with a clear message.
     */
    @Parameter
    @Deprecated(since = "6.0")
    private File additionalMaps;

    /**
     * Additional Cayenne project files, with the DataMaps the generated DataMap refers to.
     *
     * @since 6.0
     */
    @Parameter
    private File[] additionalProjects;

    /**
     * Destination directory for Java classes of the DataMaps without cgen configuration.
     */
    @Parameter(defaultValue = "${project.build.sourceDirectory}", readonly = true)
    private File defaultDir;

    /**
     * Cayenne project file with the DataMap to use.
     *
     * @since 6.0
     */
    @Parameter(required = true)
    private File cayenneProject;

    /**
     * The name of the DataMap of the project to use. Optional, if the project has a single DataMap.
     *
     * @since 6.0
     */
    @Parameter
    private String dataMap;

    /**
     * Not supported since 6.0, as the DataMaps are stored in the project file. Use "cayenneProject" and "dataMap".
     * Kept to fail with a clear message.
     */
    @Parameter
    @Deprecated(since = "6.0")
    private File map;

    // The parameters below are not supported since 6.0 and are defined in the Cayenne project file instead. Maven
    // doesn't report unknown parameters to the plugin, so these are only kept to print a warning when they are present.

    @Parameter
    @Deprecated(since = "6.0")
    private String createPKProperties;

    @Parameter
    @Deprecated(since = "6.0")
    private String createPropertyNames;

    @Parameter
    @Deprecated(since = "6.0")
    private String dataMapSuperTemplate;

    @Parameter
    @Deprecated(since = "6.0")
    private String dataMapTemplate;

    @Parameter
    @Deprecated(since = "6.0")
    private String destDir;

    @Parameter
    @Deprecated(since = "6.0")
    private String embeddableSuperTemplate;

    @Parameter
    @Deprecated(since = "6.0")
    private String embeddableTemplate;

    @Parameter
    @Deprecated(since = "6.0")
    private String encoding;

    @Parameter
    @Deprecated(since = "6.0")
    private String excludeEmbeddables;

    @Parameter
    @Deprecated(since = "6.0")
    private String excludeEntities;

    @Parameter
    @Deprecated(since = "6.0")
    private String externalToolConfig;

    @Parameter
    @Deprecated(since = "6.0")
    private String includeEntities;

    @Parameter
    @Deprecated(since = "6.0")
    private String makePairs;

    @Parameter
    @Deprecated(since = "6.0")
    private String mode;

    @Parameter
    @Deprecated(since = "6.0")
    private String outputPattern;

    @Parameter
    @Deprecated(since = "6.0")
    private String overwrite;

    @Parameter
    @Deprecated(since = "6.0")
    private String superPkg;

    @Parameter
    @Deprecated(since = "6.0")
    private String superTemplate;

    @Parameter
    @Deprecated(since = "6.0")
    private String template;

    @Parameter
    @Deprecated(since = "6.0")
    private String usePkgPath;

    private transient Injector injector;

    private static final Logger LOGGER = LoggerFactory.getLogger(CayenneGeneratorMojo.class);

    public void execute() throws MojoExecutionException, MojoFailureException {
        // Create the destination directory if necessary.
        // TODO: (KJM 11/2/06) The destDir really should be added as a
        // compilation resource for maven.

        List<Module> modules = new ArrayList<>(
                new ModuleLoader().load(CayenneToolsModuleProvider.class, CayenneGeneratorMojo.class.getClassLoader()));
        modules.add(new ToolsModule(LoggerFactory.getLogger(CayenneGeneratorMojo.class)));
        injector = DIBootstrap.createInjector(modules);

        DbImporterMojo.checkRemovedParameter(map, "map", "'cayenneProject' and 'dataMap'");
        DbImporterMojo.checkRemovedParameter(additionalMaps, "additionalMaps", "'additionalProjects'");

        Logger logger = new MavenLogger(this);
        warnOfIgnoredParameters(logger);

        CayenneGeneratorMapLoaderAction loaderAction = new CayenneGeneratorMapLoaderAction(injector);
        loaderAction.setProjectFile(cayenneProject);
        loaderAction.setDataMapName(dataMap);
        loaderAction.setAdditionalProjectFiles(additionalProjects);

        try {
            DataMap dataMap = loaderAction.getMainDataMap();
            for (ClassGenerationAction action : createActions(dataMap, logger)) {
                action.prepareArtifacts();
                action.execute();
            }
        } catch (Exception e) {
            throw new MojoExecutionException("Error generating classes: ", e);
        }
    }

    private void warnOfIgnoredParameters(Logger logger) {
        Map<String, String> parameters = new TreeMap<>();
        parameters.put("createPKProperties", createPKProperties);
        parameters.put("createPropertyNames", createPropertyNames);
        parameters.put("dataMapSuperTemplate", dataMapSuperTemplate);
        parameters.put("dataMapTemplate", dataMapTemplate);
        parameters.put("destDir", destDir);
        parameters.put("embeddableSuperTemplate", embeddableSuperTemplate);
        parameters.put("embeddableTemplate", embeddableTemplate);
        parameters.put("encoding", encoding);
        parameters.put("excludeEmbeddables", excludeEmbeddables);
        parameters.put("excludeEntities", excludeEntities);
        parameters.put("externalToolConfig", externalToolConfig);
        parameters.put("includeEntities", includeEntities);
        parameters.put("makePairs", makePairs);
        parameters.put("mode", mode);
        parameters.put("outputPattern", outputPattern);
        parameters.put("overwrite", overwrite);
        parameters.put("superPkg", superPkg);
        parameters.put("superTemplate", superTemplate);
        parameters.put("template", template);
        parameters.put("usePkgPath", usePkgPath);
        parameters.values().removeIf(Objects::isNull);

        if (!parameters.isEmpty()) {
            logger.warn("The following 'cgen' settings are no longer supported in the build file and are ignored: "
                    + String.join(", ", parameters.keySet())
                    + ". Define them in the <cgen> section of the DataMap in the Cayenne project file.");
        }
    }

    private List<ClassGenerationAction> createActions(DataMap dataMap, Logger logger) {
        List<ClassGenerationAction> actions = new ArrayList<>();
        for (CgenConfiguration configuration : buildConfigurations(dataMap)) {
            actions.add(injector.getInstance(ClassGenerationActionFactory.class).createAction(configuration, logger));
        }
        return actions;
    }

    List<CgenConfiguration> buildConfigurations(DataMap dataMap) {
        CgenConfigList cgenConfigList = new CgenConfigList(dataMap);
        if (cgenConfigList.isEmpty()) {
            LOGGER.info("Using default cgen config.");
            return List.of(CgenConfiguration.createDefault(dataMap, defaultDir.toPath()));
        }

        LOGGER.info("Using cgen config from dataMap");
        return cgenConfigList.getAll();
    }
}
