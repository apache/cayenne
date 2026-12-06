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
package org.apache.cayenne;

import org.apache.cayenne.project.DataNodeDescriptor;
import org.apache.cayenne.project.DataNodeDescriptors;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.di.spi.ModuleLoader;
import org.apache.cayenne.resource.ResourceLocator;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A convenience class to assemble custom {@link CayenneRuntime}. It allows to easily
 * configure custom modules, multiple project locations, or quickly create a
 * global {@link DataSource}.
 *
 * @since 5.0 renamed from ServerRuntimeBuilder and moved to {@code org.apache.cayenne} package
 */
public class CayenneRuntimeBuilder {

    static final String DEFAULT_NAME = "cayenne";

    private final String name;
    private final Collection<String> projectLocations;
    private final List<Module> modules;
    private boolean autoLoadModules;

    private int autoNodeSuffix;
    private DataNodeDescriptor defaultNode;
    private final Map<DataNodeDescriptor, Set<String>> mapsByNode;

    /**
     * Creates a builder with a fixed name of the DataDomain of the resulting
     * CayenneRuntime. Specifying explicit name is often needed for consistency
     * in runtimes merged from multiple projects, each having its own name.
     */
    protected CayenneRuntimeBuilder(String name) {
        this.projectLocations = new LinkedHashSet<>();
        this.modules = new ArrayList<>();
        this.name = name;
        this.autoLoadModules = true;
        this.mapsByNode = new HashMap<>();
    }

    /**
     * Disables DI module autoloading. By default, autoloading is enabled based on {@link ModuleLoader} service provider
     * interface. If you decide to disable it, make sure you explicitly provide all the modules that you need.
     */
    public CayenneRuntimeBuilder disableModulesAutoLoading() {
        this.autoLoadModules = false;
        return this;
    }

    /**
     * Will create a default DataNode based on the provided DataSource that will handle all DataMaps not explicitly
     * linked to other DataNodes.
     */
    public CayenneRuntimeBuilder defaultDataNode(DataSource dataSource) {
        return defaultDataNode(DataNodeDescriptor.of(nextAutoNodeName()).dataSource(dataSource).build());
    }

    public CayenneRuntimeBuilder addDataNode(DataNodeDescriptor node, String... linkedDataMaps) {
        mapsByNode.put(node, Set.of(linkedDataMaps));
        return this;
    }

    public CayenneRuntimeBuilder addDataNode(DataSource dataSource, String... linkedDataMaps) {
        DataNodeDescriptor node = DataNodeDescriptor.of(nextAutoNodeName()).dataSource(dataSource).build();
        mapsByNode.put(node, Set.of(linkedDataMaps));
        return this;
    }

    public CayenneRuntimeBuilder defaultDataNode(DataNodeDescriptor defaultNode) {
        this.defaultNode = defaultNode;
        return this;
    }

    private String nextAutoNodeName() {
        String base = this.name != null ? this.name : CayenneRuntimeBuilder.DEFAULT_NAME;
        return base + "-" + autoNodeSuffix++;
    }

    /**
     * Adds a location of a project XML file, resolved via the {@link ResourceLocator}
     * (by default, against the classpath).
     *
     * @since 6.0
     */
    public CayenneRuntimeBuilder addProject(String location) {
        projectLocations.add(location);
        return this;
    }

    /**
     * Adds locations of project XML files, resolved via the {@link ResourceLocator}
     * (by default, against the classpath).
     *
     * @since 6.0
     */
    public CayenneRuntimeBuilder addProjects(String... locations) {
        if (locations != null) {
            projectLocations.addAll(List.of(locations));
        }
        return this;
    }

    /**
     * Adds locations of project XML files, resolved via the {@link ResourceLocator}
     * (by default, against the classpath).
     *
     * @since 6.0
     */
    public CayenneRuntimeBuilder addProjects(Collection<String> locations) {
        projectLocations.addAll(locations);
        return this;
    }

    /**
     * @deprecated in favor of {@link #addProject(String)}
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public CayenneRuntimeBuilder addConfig(String configurationLocation) {
        return addProject(configurationLocation);
    }

    /**
     * @deprecated in favor of {@link #addProjects(String...)}
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public CayenneRuntimeBuilder addConfigs(String... configurationLocations) {
        return addProjects(configurationLocations);
    }

    /**
     * @deprecated in favor of {@link #addProjects(Collection)}
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public CayenneRuntimeBuilder addConfigs(Collection<String> configurationLocations) {
        return addProjects(configurationLocations);
    }

    public CayenneRuntimeBuilder addModule(Module module) {
        modules.add(module);
        return this;
    }

    public CayenneRuntimeBuilder addModules(Collection<Module> modules) {
        this.modules.addAll(modules);
        return this;
    }

    public CayenneRuntime build() {

        Collection<Module> allModules = new ArrayList<>();

        // CoreModule always goes first...
        allModules.add(new CoreModule());

        // autoloaded modules override CoreModule...
        if (autoLoadModules) {
            allModules.addAll(new ModuleLoader().load(CayenneRuntimeModuleProvider.class));
        }

        // custom modules override CoreModule and autoloaded modules...
        allModules.addAll(this.modules);

        // builder modules override CoreModule, autoloaded and custom modules...
        allModules.addAll(builderModules());

        return new CayenneRuntime(allModules);
    }

    private Collection<? extends Module> builderModules() {

        Collection<Module> modules = new ArrayList<>();

        if (!projectLocations.isEmpty()) {
            modules.add(b -> {
                CoreModuleExtender extender = CoreModule.extend(b);
                projectLocations.forEach(extender::addProject);
            });
        }

        String nameOverride = name;
        if (nameOverride == null) {
            // check if we need to force the default name ... we do when no projects or multiple projects are supplied
            if (projectLocations.size() != 1) {
                nameOverride = DEFAULT_NAME;
            }
        }

        if (nameOverride != null) {
            String finalNameOverride = nameOverride;
            modules.add(b -> CoreModule.extend(b)
                    .setProperty(RuntimeProperties.DOMAIN_NAME_PROPERTY, finalNameOverride));
        }

        modules.add(b -> b.bind(DataNodeDescriptors.class).toInstance(new DataNodeDescriptors(mapsByNode, defaultNode)));

        return modules;
    }
}
