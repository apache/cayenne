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

import org.apache.cayenne.CayenneRuntime.DatabaseHolder;
import org.apache.cayenne.access.DataDomain;
import org.apache.cayenne.access.DataRowStore;
import org.apache.cayenne.access.DataRowStoreFactory;
import org.apache.cayenne.access.ObjectContextFactoryFactory;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.access.lifecycle.LifecycleEventManager;
import org.apache.cayenne.access.lifecycle.LifecycleEventsManager;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.di.Key;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.di.spi.ModuleLoader;
import org.apache.cayenne.lifecycle.PostAddAware;
import org.apache.cayenne.lifecycle.PostLoadAware;
import org.apache.cayenne.lifecycle.PostPersistAware;
import org.apache.cayenne.lifecycle.PostRemoveAware;
import org.apache.cayenne.lifecycle.PostUpdateAware;
import org.apache.cayenne.lifecycle.PrePersistAware;
import org.apache.cayenne.lifecycle.PreRemoveAware;
import org.apache.cayenne.lifecycle.PreUpdateAware;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledSchema;
import org.apache.cayenne.map.compiled.MappingCompiler;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.project.ProjectMerger;
import org.apache.cayenne.resource.ResourceLocator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A convenience class to assemble custom {@link CayenneRuntime}. It allows to easily
 * configure custom modules, multiple project locations, or quickly create a
 * global {@link DataSource}.
 *
 * @since 5.0 renamed from ServerRuntimeBuilder and moved to {@code org.apache.cayenne} package
 */
public class CayenneRuntimeBuilder {

    // the prefix of the names of the nodes created from a bare DataSource
    static final String AUTO_NODE_NAME_PREFIX = "cayenne-";

    private static final Logger LOGGER = LoggerFactory.getLogger(CayenneRuntimeBuilder.class);

    private final Collection<String> projectLocations;
    private final List<Module> modules;
    private boolean autoLoadModules;
    private boolean sharedCache;
    private boolean validatingOnCommit;

    private int autoNodeSuffix;
    private Database.Builder defaultDatabase;
    private final Map<Database.Builder, Set<String>> mapsByDatabase;

    /**
     * @since 6.0
     */
    protected CayenneRuntimeBuilder() {
        this.projectLocations = new LinkedHashSet<>();
        this.modules = new ArrayList<>();
        this.autoLoadModules = true;
        this.sharedCache = true;
        this.validatingOnCommit = true;
        this.mapsByDatabase = new LinkedHashMap<>();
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
     * Turns off the snapshot cache shared by all ObjectContexts of the runtime, so that each context caches the
     * snapshots of its objects on its own. The shared cache is on by default.
     *
     * @since 6.0
     */
    public CayenneRuntimeBuilder disableSharedCache() {
        this.sharedCache = false;
        return this;
    }

    /**
     * Turns off the validation of the objects by the ObjectContexts of the runtime before commit. The validation is
     * on by default.
     *
     * @since 6.0
     */
    public CayenneRuntimeBuilder disableValidationOnCommit() {
        this.validatingOnCommit = false;
        return this;
    }

    /**
     * Will create a default Database based on the provided DataSource that will handle all DataMaps not explicitly
     * linked to other Databases.
     */
    public CayenneRuntimeBuilder defaultDatabase(DataSource dataSource) {
        return defaultDatabase(Database.of(nextAutoNodeName()).dataSource(dataSource));
    }

    /**
     * Adds a Database that will handle all DataMaps not explicitly linked to other Databases. The runtime creates
     * the Database from the builder on the first access to it. A builder is obtained via {@link Database#of(String)}:
     *
     * <pre>{@code
     * Database.of("main")
     *     .dataSource(dataSource)
     *     .dialect(Dialects.POSTGRES) // optional, detected from the DB if not set
     *     .createSchemaIfNeeded()
     * }</pre>
     *
     * @since 6.0
     */
    public CayenneRuntimeBuilder defaultDatabase(Database.Builder database) {
        this.defaultDatabase = database;
        return this;
    }

    public CayenneRuntimeBuilder addDatabase(DataSource dataSource, String... linkedDataMaps) {
        return addDatabase(Database.of(nextAutoNodeName()).dataSource(dataSource), linkedDataMaps);
    }

    /**
     * Adds a Database that will handle the queries of the linked DataMaps. The runtime creates the Database from the
     * builder on the first access to it. A builder is obtained via {@link Database#of(String)}:
     *
     * <pre>{@code
     * Database.of("main")
     *     .dataSource(dataSource)
     *     .dialect(Dialects.POSTGRES) // optional, detected from the DB if not set
     *     .createSchemaIfNeeded()
     * }</pre>
     *
     * @since 6.0
     */
    public CayenneRuntimeBuilder addDatabase(Database.Builder database, String... linkedDataMaps) {
        mapsByDatabase.put(database, Set.of(linkedDataMaps));
        return this;
    }

    private String nextAutoNodeName() {
        return AUTO_NODE_NAME_PREFIX + autoNodeSuffix++;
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

    /**
     * Creates the runtime: starts its DI injector, loads the projects, and assembles the runtime from the loaded
     * mapping, the services of the injector and the settings of this builder. The projects are loaded here, so this
     * method fails if a project XML is missing or invalid. The database is not accessed until the runtime is used.
     */
    public CayenneRuntime build() {

        Injector injector = DIBootstrap.createInjector(modules());
        try {
            return assemble(injector);
        } catch (RuntimeException e) {
            // the runtime that would own the injector was not created, so shut the injector down here
            injector.shutdown();
            throw e;
        }
    }

    private CayenneRuntime assemble(Injector injector) {

        Project project = loadProject(injector);

        CompiledMapping mapping = injector.getInstance(MappingCompiler.class).compile(project.getDataMaps());

        List<DatabaseHolder> databases = new ArrayList<>();
        Map<String, String> databaseNamesByDataMapName = new HashMap<>();
        String defaultDatabaseName = addDatabases(injector, mapping.schema(), databases, databaseNamesByDataMapName);

        DataRowStore snapshotCache = sharedCache
                ? injector.getInstance(DataRowStoreFactory.class).createDataRowStore()
                : null;

        // TODO: create CayenneRuntime instead when DataDomain is removed
        DataDomain runtime = new DataDomain(
                injector,
                mapping,
                databases,
                databaseNamesByDataMapName,
                defaultDatabaseName,
                snapshotCache,
                injector.getInstance(ObjectContextFactoryFactory.class).create(snapshotCache, validatingOnCommit));

        registerEntityCallbacks(runtime.getLifecycleEventsManager(), mapping);

        injector.getInstance(Key.getListOf(DataChannelQueryFilter.class)).forEach(runtime::addQueryFilter);
        injector.getInstance(Key.getListOf(DataChannelSyncFilter.class)).forEach(runtime::addSyncFilter);
        domainListeners(injector).forEach(l -> l.accept(runtime.getLifecycleEventsManager()));

        return runtime;
    }

    private Collection<Module> modules() {

        Collection<Module> allModules = new ArrayList<>();

        // CoreModule always goes first...
        allModules.add(new CoreModule());

        // autoloaded modules override CoreModule...
        if (autoLoadModules) {
            allModules.addAll(new ModuleLoader().load(CayenneRuntimeModuleProvider.class));
        }

        // custom modules override CoreModule and autoloaded modules...
        allModules.addAll(this.modules);

        return allModules;
    }

    private Project loadProject(Injector injector) {

        if (projectLocations.isEmpty()) {
            return new Project();
        }

        long t0 = System.currentTimeMillis();
        LOGGER.debug("starting project loading: {}", projectLocations);

        ResourceLocator resourceLocator = injector.getInstance(ResourceLocator.class);
        ProjectLoader loader = injector.getInstance(ProjectLoader.class);

        Project[] projects = projectLocations.stream()
                .map(l -> loader.load(projectUrl(resourceLocator, l)))
                .toArray(Project[]::new);

        Project merged = injector.getInstance(ProjectMerger.class).merge(projects);

        LOGGER.debug("finished project loading in {} ms.", System.currentTimeMillis() - t0);
        return merged;
    }

    private static URL projectUrl(ResourceLocator resourceLocator, String location) {

        Collection<URL> urls = resourceLocator.findResources(location);
        if (urls.isEmpty()) {
            throw new CayenneRuntimeException("Project XML \"%s\" is not found.", location);
        }

        URL url = urls.iterator().next();

        // no support for multiple projects in one location yet, but this is not a hard error
        if (urls.size() > 1) {
            LOGGER.info("found {} project XML files for {}, will use the first one: {}", urls.size(), location, url);
        }

        return url;
    }

    // returns the name of the default Database, or null if there is none
    private String addDatabases(
            Injector injector,
            CompiledSchema schema,
            List<DatabaseHolder> databases,
            Map<String, String> databaseNamesByDataMapName) {

        mapsByDatabase.forEach((builder, mapNames) -> {
            List<String> maps = new ArrayList<>();
            List<String> missingMaps = new ArrayList<>();
            for (String mn : mapNames) {
                (schema.map(mn) != null ? maps : missingMaps).add(mn);
            }

            DatabaseHolder holder = addDatabase(injector, builder, schema, maps, databases, databaseNamesByDataMapName);
            missingMaps.forEach(mn -> LOGGER.info(
                    "Database '{}' is linked to a non-existing DataMap '{}', ignoring", holder.getName(), mn));
        });

        if (defaultDatabase == null) {
            return null;
        }

        // the default Database takes ownership of every DataMap not explicitly linked to another Database
        Set<String> linkedMapNames = new HashSet<>();
        mapsByDatabase.values().forEach(linkedMapNames::addAll);

        List<String> maps = schema.maps().stream()
                .map(CompiledDataMap::name)
                .filter(name -> !linkedMapNames.contains(name))
                .toList();

        DatabaseHolder holder = addDatabase(injector, defaultDatabase, schema, maps, databases,
                databaseNamesByDataMapName);
        LOGGER.info("setting Database '{}' as default, used by all unlinked DataMaps", holder.getName());
        return holder.getName();
    }

    private static DatabaseHolder addDatabase(
            Injector injector,
            Database.Builder builder,
            CompiledSchema schema,
            List<String> maps,
            List<DatabaseHolder> databases,
            Map<String, String> databaseNamesByDataMapName) {

        DatabaseHolder holder = builder.build(injector, schema, maps);
        databases.add(holder);
        maps.forEach(m -> databaseNamesByDataMapName.put(m, holder.getName()));
        return holder;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<Consumer<LifecycleEventsManager>> domainListeners(Injector injector) {
        return (List) injector.getInstance(Key.getListOf(Consumer.class, CoreModule.DOMAIN_LISTENERS_LIST));
    }

    // registers the lifecycle callbacks of the mapped entities, i.e. the "org.apache.cayenne.lifecycle" interfaces
    // implemented by their classes. Listeners contributed via DI are added after the entity callbacks
    static void registerEntityCallbacks(LifecycleEventsManager eventManager, CompiledMapping mapping) {

        // listeners of a class are invoked for its subclasses too, so a callback is registered once per class
        // hierarchy, on the topmost class implementing the interface, which may be an unmapped superclass shared by
        // several entities. The set tracks the classes registered with each event manager
        Map<LifecycleEventManager, Set<Class<?>>> registered = new HashMap<>();

        for (CompiledEntity entity : mapping.entities()) {
            Class<?> entityClass = entity.objectClass();
            if (entityClass == null) {
                // the class could not be loaded; the compiler has logged it
                continue;
            }

            addEntityCallback(eventManager.postAdd(), registered, entityClass, PostAddAware.class,
                    o -> ((PostAddAware) o).onPostAdd());
            addEntityCallback(eventManager.prePersist(), registered, entityClass, PrePersistAware.class,
                    o -> ((PrePersistAware) o).onPrePersist());
            addEntityCallback(eventManager.postPersist(), registered, entityClass, PostPersistAware.class,
                    o -> ((PostPersistAware) o).onPostPersist());
            addEntityCallback(eventManager.preUpdate(), registered, entityClass, PreUpdateAware.class,
                    o -> ((PreUpdateAware) o).onPreUpdate());
            addEntityCallback(eventManager.postUpdate(), registered, entityClass, PostUpdateAware.class,
                    o -> ((PostUpdateAware) o).onPostUpdate());
            addEntityCallback(eventManager.preRemove(), registered, entityClass, PreRemoveAware.class,
                    o -> ((PreRemoveAware) o).onPreRemove());
            addEntityCallback(eventManager.postRemove(), registered, entityClass, PostRemoveAware.class,
                    o -> ((PostRemoveAware) o).onPostRemove());
            addEntityCallback(eventManager.postLoad(), registered, entityClass, PostLoadAware.class,
                    o -> ((PostLoadAware) o).onPostLoad());
        }
    }

    private static void addEntityCallback(
            LifecycleEventManager eventManager,
            Map<LifecycleEventManager, Set<Class<?>>> registered,
            Class<?> entityClass,
            Class<?> callbackType,
            Consumer<Persistent> callback) {

        if (!callbackType.isAssignableFrom(entityClass)) {
            return;
        }

        Class<?> topmost = entityClass;
        while (callbackType.isAssignableFrom(topmost.getSuperclass())
                && Persistent.class.isAssignableFrom(topmost.getSuperclass())) {
            topmost = topmost.getSuperclass();
        }

        if (registered.computeIfAbsent(eventManager, m -> new HashSet<>()).add(topmost)) {
            eventManager.addListener(callback, topmost.asSubclass(Persistent.class));
        }
    }
}
