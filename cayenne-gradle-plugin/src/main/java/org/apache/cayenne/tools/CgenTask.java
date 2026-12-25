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

import groovy.lang.MissingMethodException;
import groovy.lang.MissingPropertyException;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.gen.CgenConfiguration;
import org.apache.cayenne.gen.CgenConfigList;
import org.apache.cayenne.gen.ClassGenerationAction;
import org.apache.cayenne.gen.ClassGenerationActionFactory;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.spi.ModuleLoader;
import org.apache.cayenne.di.Module;
import org.gradle.api.GradleException;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskAction;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * @since 4.0
 */
public class CgenTask extends BaseCayenneTask {

    // the settings that could be defined in the build file before 6.0
    private static final Set<String> IGNORED_SETTINGS = Set.of(
            "createPKProperties",
            "createPropertyNames",
            "dataMapSuperTemplate",
            "dataMapTemplate",
            "destDir",
            "embeddableSuperTemplate",
            "embeddableTemplate",
            "encoding",
            "excludeEmbeddables",
            "excludeEntities",
            "externalToolConfig",
            "includeEntities",
            "makePairs",
            "mode",
            "outputPattern",
            "overwrite",
            "superPkg",
            "superTemplate",
            "template",
            "usePkgPath");

    /**
     * Additional Cayenne project files, with the DataMaps the generated DataMap refers to.
     */
    private List<File> additionalProjects = new ArrayList<>();

    private final Set<String> ignoredSettings = new TreeSet<>();

    private transient Injector injector;

    public CgenTask() {
        // the output directory and the templates are defined in the Cayenne project, so Gradle can't track them. The
        // files that didn't change are not rewritten.
        getOutputs().upToDateWhen(task -> false);
    }

    @TaskAction
    public void generate() {

        if (!ignoredSettings.isEmpty()) {
            getLogger().warn("The following 'cgen' settings are no longer supported in the build file and are ignored: "
                    + String.join(", ", ignoredSettings)
                    + ". Define them in the <cgen> section of the DataMap in the Cayenne project file.");
        }

        List<Module> modules = new ArrayList<>(
                new ModuleLoader().load(CayenneToolsModuleProvider.class, CgenTask.class.getClassLoader()));
        modules.add(new ToolsModule(LoggerFactory.getLogger(CgenTask.class)));
        injector = DIBootstrap.createInjector(modules);

        CayenneGeneratorMapLoaderAction loaderAction = new CayenneGeneratorMapLoaderAction(injector);
        loaderAction.setProjectFile(getCayenneProjectFile());
        loaderAction.setDataMapName(getDataMap());
        loaderAction.setAdditionalProjectFiles(additionalProjects.toArray(new File[0]));
        try {

            DataMap dataMap = loaderAction.getMainDataMap();
            for (ClassGenerationAction generator : this.createGenerators(dataMap)) {
                generator.prepareArtifacts();
                generator.execute();
            }
        } catch (Exception exception) {
            throw new GradleException("Error generating classes: ", exception);
        }
    }

    List<ClassGenerationAction> createGenerators(DataMap dataMap) {
        List<ClassGenerationAction> generators = new ArrayList<>();
        for (CgenConfiguration configuration : buildConfigurations(dataMap)) {
            generators.add(injector.getInstance(ClassGenerationActionFactory.class)
                    .createAction(configuration, getLogger()));
        }
        return generators;
    }

    List<CgenConfiguration> buildConfigurations(DataMap dataMap) {
        CgenConfigList cgenConfigList = new CgenConfigList(dataMap);
        if (cgenConfigList.isEmpty()) {
            getLogger().info("Using default cgen config.");
            File defaultDir = defaultDir();
            return List.of(CgenConfiguration.createDefault(dataMap, defaultDir != null ? defaultDir.toPath() : null));
        }

        getLogger().info("Using cgen config from " + dataMap.getName());
        return cgenConfigList.getAll();
    }

    // the main Java source directory, or null if this is not a Java project
    private File defaultDir() {
        SourceSetContainer sourceSets = getProject().getExtensions().findByType(SourceSetContainer.class);
        SourceSet main = sourceSets != null ? sourceSets.findByName(SourceSet.MAIN_SOURCE_SET_NAME) : null;
        if (main == null) {
            return null;
        }

        // find java directory, if there is no such dir, take first
        Set<File> sourceDirs = main.getJava().getSrcDirs();
        return sourceDirs.stream()
                .filter(dir -> dir.getName().endsWith("java"))
                .findFirst()
                .orElseGet(() -> sourceDirs.stream().findFirst().orElse(null));
    }

    @InputFile
    public File getCayenneProjectFile() {
        return super.getCayenneProjectFile();
    }

    @InputFiles
    public List<File> getAdditionalProjects() {
        return additionalProjects;
    }

    /**
     * @since 6.0
     */
    public void setAdditionalProjects(List<File> additionalProjects) {
        this.additionalProjects = additionalProjects;
    }

    /**
     * @since 6.0
     */
    public void additionalProjects(Object... additionalProjects) {
        for (Object additionalProject : additionalProjects) {
            this.additionalProjects.add(getProject().file(additionalProject));
        }
    }

    /**
     * Not supported since 6.0, as the DataMaps are stored in the project files. Use "additionalProjects".
     *
     * @deprecated since 6.0
     */
    @Deprecated(since = "6.0")
    public void setAdditionalMaps(File additionalMaps) {
        throw removedProperty("additionalMaps", "'additionalProjects'");
    }

    /**
     * @deprecated since 6.0
     */
    @Deprecated(since = "6.0")
    public void additionalMaps(File additionalMaps) {
        setAdditionalMaps(additionalMaps);
    }

    /**
     * Called by Groovy when assigning an unknown property. Ignores the settings that are now defined in the Cayenne
     * project file.
     *
     * @since 6.0
     */
    public void propertyMissing(String name, Object value) {
        if (!ignore(name)) {
            throw new MissingPropertyException(name, CgenTask.class);
        }
    }

    /**
     * Called by Groovy when calling an unknown method. Ignores the settings that are now defined in the Cayenne
     * project file.
     *
     * @since 6.0
     */
    public Object methodMissing(String name, Object args) {
        if (!ignore(name)) {
            throw new MissingMethodException(name, CgenTask.class, (Object[]) args);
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
