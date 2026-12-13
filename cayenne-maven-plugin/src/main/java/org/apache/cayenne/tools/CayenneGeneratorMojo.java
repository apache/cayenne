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

import org.apache.cayenne.dbsync.filter.NamePatternMatcher;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.gen.ArtifactsGenerationMode;
import org.apache.cayenne.gen.CgenConfigList;
import org.apache.cayenne.gen.CgenConfiguration;
import org.apache.cayenne.gen.CgenTemplate;
import org.apache.cayenne.gen.ClassGenerationAction;
import org.apache.cayenne.gen.ClassGenerationActionFactory;
import org.apache.cayenne.gen.TemplateType;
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
import java.util.Collections;
import java.util.List;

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
     * Default destination directory for Java classes (ignoring their package names).
     */
    @Parameter(defaultValue = "${project.build.sourceDirectory}")
    private File defaultDir;

    /**
     * Destination directory for Java classes (ignoring their package names).
     */
    @Parameter
    private File destDir;

    /**
     * Specify generated file encoding if different from the default on current
     * platform. Target encoding must be supported by the JVM running Maven
     * build. Standard encodings supported by Java on all platforms are
     * US-ASCII, ISO-8859-1, UTF-8, UTF-16BE, UTF-16LE, UTF-16. See Sun Java
     * Docs for java.nio.charset.Charset for more information.
     */
    @Parameter
    private String encoding;

    /**
     * Entities (expressed as a perl5 regex) to exclude from template
     * generation. (Default is to include all entities in the DataMap).
     */
    @Parameter
    private String excludeEntities;

    /**
     * Entities (expressed as a perl5 regex) to include in template generation.
     * (Default is to include all entities in the DataMap).
     */
    @Parameter
    private String includeEntities;

    /**
     * @since 4.1
     * Embeddables (expressed as a perl5 regex) to exclude from template
     * generation. (Default is to include all embeddables in the DataMap).
     */
    @Parameter
    private String excludeEmbeddables;

    /**
     * If set to <code>true</code>, will generate subclass/superclass pairs,
     * with all generated code included in superclass (default is
     * <code>true</code>).
     */
    @Parameter
    private Boolean makePairs;

    /**
     * Cayenne project file ({@code cayenne-*.xml}) with the DataMap to use.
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

    /**
     * Specifies generator iteration target. &quot;entity&quot; performs one
     * iteration for each selected entity. &quot;datamap&quot; performs one
     * iteration per datamap (This is always one iteration since cgen currently
     * supports specifying one-and-only-one datamap).
     * (Default is &quot;entity&quot;)
     */
    @Parameter
    private String mode;

    /**
     * Name of file for generated output. (Default is &quot;*.java&quot;)
     */
    @Parameter
    private String outputPattern;

    /**
     * If set to <code>true</code>, will overwrite older versions of generated
     * classes. Ignored unless makepairs is set to <code>false</code>.
     */
    @Parameter
    private Boolean overwrite;

    /**
     * Java package name of generated superclasses. Ignored unless
     * <code>makepairs</code> set to <code>true</code>. If omitted, each
     * superclass will be assigned the same package as subclass. Note that
     * having superclass in a different package would only make sense when
     * <code>usepkgpath</code> is set to <code>true</code>. Otherwise classes
     * from different packages will end up in the same directory.
     */
    @Parameter
    private String superPkg;

    /**
     * Location of Velocity template file for Entity superclass generation.
     * Ignored unless <code>makepairs</code> set to <code>true</code>. If
     * omitted, default template is used.
     */
    @Parameter
    private String superTemplate;

    /**
     * Location of Velocity template file for Entity class generation. If
     * omitted, default template is used.
     */
    @Parameter
    private String template;

    /**
     * Location of Velocity template file for Embeddable superclass generation.
     * Ignored unless <code>makepairs</code> set to <code>true</code>. If
     * omitted, default template is used.
     */
    @Parameter
    private String embeddableSuperTemplate;

    /**
     * Location of Velocity template file for Embeddable class generation. If
     * omitted, default template is used.
     */
    @Parameter
    private String embeddableTemplate;

    /**
     * If set to <code>true</code> (default), a directory tree will be generated
     * in "destDir" corresponding to the class package structure, if set to
     * <code>false</code>, classes will be generated in &quot;destDir&quot;
     * ignoring their package.
     */
    @Parameter
    private Boolean usePkgPath;

    /**
     * If set to <code>true</code>, will generate String Property names.
     * Default is <code>false</code>.
     */
    @Parameter
    private Boolean createPropertyNames;

    /**
     * Location of Velocity template file for DataMap class generation.
     * DataMap class provides utilities for usage of the Cayenne queries stored in the DataMap.
     * If omitted, default template is used.
     *
     * @since 5.0 renamed from queryTemplate
     */
    @Parameter
    private String dataMapTemplate;

    /**
     * Location of Velocity template file for DataMap superclass generation.
     * DataMap class provides utilities for usage of the Cayenne queries stored in the DataMap.
     * If omitted, default template is used.
     * Ignored unless <code>makepairs</code> set to <code>true</code>.
     *
     * @since 5.0 renamed from querySuperTemplate
     */
    @Parameter
    private String dataMapSuperTemplate;

    /**
     * If set to <code>true</code>, will generate Properties for PK attributes.
     * Default is <code>false</code>.
     *
     * @see org.apache.cayenne.exp.property.IdProperty and its implementations
     * @since 4.1
     */
    @Parameter
    private Boolean createPKProperties;

    /**
     * Optional path (classpath or filesystem) to external velocity tool configuration file
     *
     * @since 4.2
     */
    @Parameter
    private String externalToolConfig;

    private transient Injector injector;

    private static final Logger LOGGER = LoggerFactory.getLogger(CayenneGeneratorMojo.class);

    private boolean useConfigFromDataMap;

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
        CayenneGeneratorMapLoaderAction loaderAction = new CayenneGeneratorMapLoaderAction(injector);
        loaderAction.setProjectFile(cayenneProject);
        loaderAction.setDataMapName(dataMap);
        loaderAction.setAdditionalProjectFiles(additionalProjects);

        try {
            DataMap dataMap = loaderAction.getMainDataMap();
            for (ClassGenerationAction action : createActions(dataMap, logger)) {
                CayenneGeneratorEntityFilterAction filterEntityAction = new CayenneGeneratorEntityFilterAction();
                filterEntityAction.setNameFilter(NamePatternMatcher.build(logger, includeEntities, excludeEntities));

                CayenneGeneratorEmbeddableFilterAction filterEmbeddableAction = new CayenneGeneratorEmbeddableFilterAction();
                filterEmbeddableAction.setNameFilter(NamePatternMatcher.build(logger, null, excludeEmbeddables));

                if (!hasConfig() && useConfigFromDataMap) {
                    action.prepareArtifacts();
                } else {
                    action.addEntities(filterEntityAction.getFilteredEntities(dataMap));
                    action.addEmbeddables(filterEmbeddableAction.getFilteredEmbeddables(dataMap));
                    action.addDataMap(dataMap);
                }
                action.execute();
            }
        } catch (Exception e) {
            throw new MojoExecutionException("Error generating classes: ", e);
        }
    }

    private boolean hasConfig() {
        return destDir != null || encoding != null || excludeEntities != null || excludeEmbeddables != null || includeEntities != null ||
                makePairs != null || mode != null || outputPattern != null || overwrite != null || superPkg != null ||
                superTemplate != null || template != null || embeddableTemplate != null || embeddableSuperTemplate != null ||
                usePkgPath != null || createPropertyNames != null || dataMapTemplate != null ||
                dataMapSuperTemplate != null || createPKProperties != null || externalToolConfig != null;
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
        if (hasConfig()) {
            LOGGER.info("Using cgen config from pom.xml");
            return Collections.singletonList(cgenConfigFromPom(dataMap));
        } else if (!cgenConfigList.isEmpty()) {
            LOGGER.info("Using cgen config from dataMap");
            useConfigFromDataMap = true;
            return cgenConfigList.getAll();
        } else {
            LOGGER.info("Using default cgen config.");
            CgenConfiguration cgenConfiguration = new CgenConfiguration();
            cgenConfiguration.setDataMap(dataMap);
            cgenConfiguration.setOutputDir(defaultDir.toPath());
            return Collections.singletonList(cgenConfiguration);
        }
    }

    private CgenConfiguration cgenConfigFromPom(DataMap dataMap) {
        CgenConfiguration cgenConfiguration = new CgenConfiguration();
        cgenConfiguration.setDataMap(dataMap);
        cgenConfiguration.setOutputDir(destDir != null ? destDir.toPath() : defaultDir.toPath());
        cgenConfiguration.setEncoding(encoding != null ? encoding : cgenConfiguration.getEncoding());
        cgenConfiguration.setMakePairs(makePairs != null ? makePairs : cgenConfiguration.isMakePairs());
        if (mode != null && mode.equals("datamap")) {
            replaceDatamapGenerationMode();
        }
        cgenConfiguration.setArtifactsGenerationMode(mode != null ? mode : cgenConfiguration.getArtifactsGenerationMode());
        cgenConfiguration.setOutputPattern(outputPattern != null ? outputPattern : cgenConfiguration.getOutputPattern());
        cgenConfiguration.setOverwrite(overwrite != null ? overwrite : cgenConfiguration.isOverwrite());
        cgenConfiguration.setSuperPkg(superPkg != null ? superPkg : cgenConfiguration.getSuperPkg());
        cgenConfiguration.setSuperTemplate(superTemplate != null ? new CgenTemplate(superTemplate, true, TemplateType.ENTITY_SUPERCLASS) : cgenConfiguration.getSuperTemplate());
        cgenConfiguration.setTemplate(template != null ? new CgenTemplate(template, true, TemplateType.ENTITY_SUBCLASS) : cgenConfiguration.getTemplate());
        cgenConfiguration.setEmbeddableSuperTemplate(embeddableSuperTemplate != null ? new CgenTemplate(embeddableSuperTemplate, true, TemplateType.EMBEDDABLE_SUPERCLASS) : cgenConfiguration.getEmbeddableSuperTemplate());
        cgenConfiguration.setEmbeddableTemplate(embeddableTemplate != null ? new CgenTemplate(embeddableTemplate, true, TemplateType.EMBEDDABLE_SUBCLASS) : cgenConfiguration.getEmbeddableTemplate());
        cgenConfiguration.setUsePkgPath(usePkgPath != null ? usePkgPath : cgenConfiguration.isUsePkgPath());
        cgenConfiguration.setCreatePropertyNames(createPropertyNames != null ? createPropertyNames : cgenConfiguration.isCreatePropertyNames());
        cgenConfiguration.setDataMapTemplate(dataMapTemplate != null ? new CgenTemplate(dataMapTemplate, true, TemplateType.DATAMAP_SUBCLASS) : cgenConfiguration.getDataMapTemplate());
        cgenConfiguration.setDataMapSuperTemplate(dataMapSuperTemplate != null ? new CgenTemplate(dataMapSuperTemplate, true, TemplateType.DATAMAP_SUPERCLASS) : cgenConfiguration.getDataMapSuperTemplate());
        cgenConfiguration.setCreatePKProperties(createPKProperties != null ? createPKProperties : cgenConfiguration.isCreatePKProperties());
        cgenConfiguration.setExternalToolConfig(externalToolConfig != null ? externalToolConfig : cgenConfiguration.getExternalToolConfig());
        if (!cgenConfiguration.isMakePairs()) {
            if (template == null) {
                cgenConfiguration.setTemplate(TemplateType.ENTITY_SINGLE_CLASS.defaultTemplate());
            }
            if (embeddableTemplate == null) {
                cgenConfiguration.setEmbeddableTemplate(TemplateType.EMBEDDABLE_SINGLE_CLASS.defaultTemplate());
            }
            if (dataMapTemplate == null) {
                cgenConfiguration.setDataMapTemplate(TemplateType.DATAMAP_SINGLE_CLASS.defaultTemplate());
            }
        }
        return cgenConfiguration;
    }

    private void replaceDatamapGenerationMode() {
        this.mode = ArtifactsGenerationMode.ALL.getLabel();
        this.excludeEntities = "*";
        this.excludeEmbeddables = "*";
        this.includeEntities = "";
    }
}
