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
import org.apache.cayenne.access.dbsync.SchemaUpdateStrategy;
import org.apache.cayenne.access.dbsync.SkipSchemaUpdateStrategy;
import org.apache.cayenne.access.lifecycle.LifecycleEventManager;
import org.apache.cayenne.access.lifecycle.LifecycleEventsManager;
import org.apache.cayenne.datasource.CayenneDataSource;
import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.di.AdhocObjectFactory;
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
import org.apache.cayenne.project.DatabaseDescriptor;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.project.ProjectMerger;
import org.apache.cayenne.resource.ResourceLocator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.net.URL;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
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

    private int autoNodeSuffix;
    private DatabaseDescriptor defaultNode;
    private final Map<DatabaseDescriptor, Set<String>> mapsByNode;

    /**
     * @since 6.0
     */
    protected CayenneRuntimeBuilder() {
        this.projectLocations = new LinkedHashSet<>();
        this.modules = new ArrayList<>();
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
     * Will create a default Database based on the provided DataSource that will handle all DataMaps not explicitly
     * linked to other Databases.
     */
    public CayenneRuntimeBuilder defaultDatabase(DataSource dataSource) {
        return defaultDatabase(DatabaseDescriptor.of(nextAutoNodeName()).dataSource(dataSource).build());
    }

    public CayenneRuntimeBuilder addDatabase(DatabaseDescriptor node, String... linkedDataMaps) {
        mapsByNode.put(node, Set.of(linkedDataMaps));
        return this;
    }

    public CayenneRuntimeBuilder addDatabase(DataSource dataSource, String... linkedDataMaps) {
        DatabaseDescriptor node = DatabaseDescriptor.of(nextAutoNodeName()).dataSource(dataSource).build();
        mapsByNode.put(node, Set.of(linkedDataMaps));
        return this;
    }

    public CayenneRuntimeBuilder defaultDatabase(DatabaseDescriptor defaultNode) {
        this.defaultNode = defaultNode;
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
        addDatabases(injector, mapping.schema(), databases, databaseNamesByDataMapName);

        DataRowStore snapshotCache = project.isSharedCacheEnabled()
                ? injector.getInstance(DataRowStoreFactory.class).createDataRowStore()
                : null;

        // TODO: create CayenneRuntime instead when DataDomain is removed
        DataDomain runtime = new DataDomain(
                injector,
                mapping,
                databases,
                databaseNamesByDataMapName,
                defaultNode != null ? defaultNode.name() : null,
                snapshotCache,
                injector.getInstance(ObjectContextFactoryFactory.class).create(project, snapshotCache));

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

    private void addDatabases(
            Injector injector,
            CompiledSchema schema,
            List<DatabaseHolder> databases,
            Map<String, String> databaseNamesByDataMapName) {

        mapsByNode.forEach((descriptor, mapNames) -> {
            List<String> maps = new ArrayList<>();
            for (String mn : mapNames) {
                if (schema.map(mn) == null) {
                    LOGGER.info("Database '{}' is linked to a non-existing DataMap '{}', ignoring",
                            descriptor.name(),
                            mn);
                } else {
                    maps.add(mn);
                }
            }

            addDatabase(injector, descriptor, schema, maps, databases, databaseNamesByDataMapName);
        });

        if (defaultNode != null) {
            LOGGER.info("setting Database '{}' as default, used by all unlinked DataMaps", defaultNode.name());

            // the default node takes ownership of every DataMap not explicitly linked to another node
            Set<String> linkedMapNames = new HashSet<>();
            mapsByNode.values().forEach(linkedMapNames::addAll);

            List<String> maps = schema.maps().stream()
                    .map(CompiledDataMap::name)
                    .filter(name -> !linkedMapNames.contains(name))
                    .toList();

            addDatabase(injector, defaultNode, schema, maps, databases, databaseNamesByDataMapName);
        }
    }

    private static void addDatabase(
            Injector injector,
            DatabaseDescriptor descriptor,
            CompiledSchema schema,
            List<String> maps,
            List<DatabaseHolder> databases,
            Map<String, String> databaseNamesByDataMapName) {

        databases.add(database(injector, descriptor, schema, maps));
        maps.forEach(m -> databaseNamesByDataMapName.put(m, descriptor.name()));
    }

    // creates no Database yet, as the Database creation needs a DB connection, but fails on an unknown explicit
    // dialect right away
    private static DatabaseHolder database(
            Injector injector,
            DatabaseDescriptor descriptor,
            CompiledSchema schema,
            List<String> maps) {

        DatabaseFactories databaseFactories = injector.getInstance(DatabaseFactories.class);
        String dialect = descriptor.dialect();
        if (dialect != null) {
            databaseFactories.checkRegistered(dialect);
        }

        // a DataSource created here (and pooled if so configured) is owned by the slot, and is closed on shutdown
        DataSource ownedDataSource = descriptor.dataSource() == null
                ? dataSourceFromProperties(injector, descriptor)
                : null;
        DataSource dataSource = ownedDataSource != null ? ownedDataSource : descriptor.dataSource();

        SchemaUpdateStrategy schemaUpdateStrategy = schemaUpdateStrategy(injector, descriptor);
        String[] mapNames = maps.toArray(String[]::new);

        return new DatabaseHolder(descriptor.name(), () -> {
            Database database;
            try {
                database = databaseFactories.database(dialect, descriptor.name(), dataSource, descriptor.pkGenerator());
            } catch (CayenneRuntimeException e) {
                throw new CayenneRuntimeException("Error creating Database '%s': %s", e, descriptor.name(),
                        e.getUnlabeledMessage());
            }

            try {
                schemaUpdateStrategy.updateSchema(database, dataSource, schema, mapNames);
            } catch (SQLException e) {
                throw new CayenneRuntimeException("Error updating the schema of Database '%s': %s", e,
                        descriptor.name(), e.getLocalizedMessage());
            }

            return database;
        }, ownedDataSource);
    }

    private static DataSource dataSourceFromProperties(Injector injector, DatabaseDescriptor descriptor) {
        Map<String, String> props = injector.getInstance(RuntimeProperties.class).toMap();
        warnOnLegacyProperties(props, descriptor.name());
        return CayenneDataSource.fromProperties(props, descriptor.name()).build();
    }

    // Before 6.0 the node properties were keyed by the runtime and the node names ("cayenne.jdbc.url.myruntime.mynode").
    // Such keys are no longer supported
    @Deprecated
    private static void warnOnLegacyProperties(Map<String, String> props, String databaseName) {
        List<String> jdbcProperties = List.of(
                RuntimeProperties.JDBC_DRIVER_PROPERTY,
                RuntimeProperties.JDBC_URL_PROPERTY,
                RuntimeProperties.JDBC_USERNAME_PROPERTY,
                RuntimeProperties.JDBC_PASSWORD_PROPERTY,
                RuntimeProperties.JDBC_MIN_CONNECTIONS_PROPERTY,
                RuntimeProperties.JDBC_MAX_CONNECTIONS_PROPERTY);

        String end = "." + databaseName;
        for (String key : props.keySet()) {

            // the map includes all the system properties, so skip the unrelated ones early
            if (!key.startsWith("cayenne.jdbc.")) {
                continue;
            }

            for (String property : jdbcProperties) {
                String prefix = property + ".";
                if (key.startsWith(prefix) && key.endsWith(end) && key.length() > prefix.length() + end.length()) {
                    LOGGER.warn("Ignoring property '{}' with an unsupported '<runtime name>.<node name>' suffix. "
                            + "Use '{}{}' instead", key, prefix, databaseName);
                }
            }
        }
    }

    private static SchemaUpdateStrategy schemaUpdateStrategy(Injector injector, DatabaseDescriptor descriptor) {
        Class<? extends SchemaUpdateStrategy> type = descriptor.schemaUpdateStrategyType();
        return type != null
                ? injector.getInstance(AdhocObjectFactory.class).newInstance(SchemaUpdateStrategy.class, type, false)
                : new SkipSchemaUpdateStrategy();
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
