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

package org.apache.cayenne.dbsync.reverse.dbimport;

import org.apache.cayenne.projecttools.DataMapSelector;
import javax.sql.DataSource;
import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.project.dbimport.ReverseEngineering;
import org.apache.cayenne.dba.DbAdapter;
import org.apache.cayenne.dbsync.merge.DataMapMerger;
import org.apache.cayenne.dbsync.reverse.configuration.DbAdapterFactory;
import org.apache.cayenne.dbsync.merge.context.MergerContext;
import org.apache.cayenne.dbsync.merge.factory.MergerTokenFactory;
import org.apache.cayenne.dbsync.merge.factory.MergerTokenFactoryProvider;
import org.apache.cayenne.dbsync.merge.token.MergerToken;
import org.apache.cayenne.dbsync.merge.token.model.AbstractToModelToken;
import org.apache.cayenne.dbsync.naming.ObjectNameGenerator;
import org.apache.cayenne.dbsync.reverse.dbload.DbLoader;
import org.apache.cayenne.dbsync.reverse.dbload.DbLoaderConfiguration;
import org.apache.cayenne.dbsync.reverse.dbload.ModelMergeDelegate;
import org.apache.cayenne.dbsync.reverse.dbload.ProxyModelMergeDelegate;
import org.apache.cayenne.dbsync.reverse.filters.CatalogFilter;
import org.apache.cayenne.dbsync.reverse.filters.FiltersConfigBuilder;
import org.apache.cayenne.dbsync.reverse.filters.SchemaFilter;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.EntityResolver;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.projecttools.ProjectSaver;
import org.apache.cayenne.resource.URLResource;
import org.apache.cayenne.validation.SimpleValidationFailure;
import org.apache.cayenne.validation.ValidationFailure;
import org.apache.cayenne.validation.ValidationResult;
import org.slf4j.Logger;

import static org.apache.cayenne.util.Util.isBlank;

/**
 * A default implementation of {@link DbImportAction} that can load DB schema and merge it to a new or an existing
 * DataMap.
 *
 * @since 4.0
 */
public class DefaultDbImportAction implements DbImportAction {

    private final ProjectSaver projectSaver;
    protected final Logger logger;
    private final DbAdapterFactory adapterFactory;
    private final MergerTokenFactoryProvider mergerTokenFactoryProvider;
    private final ProjectLoader projectLoader;
    private boolean hasChanges;
    private Collection<MergerToken> tokens;
    private DataMap loadedDataMap;

    public DefaultDbImportAction(@Inject Logger logger,
                                 @Inject ProjectSaver projectSaver,
                                 @Inject DbAdapterFactory adapterFactory,
                                 @Inject MergerTokenFactoryProvider mergerTokenFactoryProvider,
                                 @Inject ProjectLoader projectLoader) {
        this.logger = logger;
        this.projectSaver = projectSaver;
        this.adapterFactory = adapterFactory;
        this.mergerTokenFactoryProvider = mergerTokenFactoryProvider;
        this.projectLoader = projectLoader;
    }

    protected static List<MergerToken> sort(List<MergerToken> reverse) {
        Collections.sort(reverse);
        return reverse;
    }

    /**
     * Flattens many-to-many relationships in the generated model.
     */
    public static void flattenManyToManyRelationships(DataMap map, Collection<ObjEntity> loadedObjEntities,
                                                         ObjectNameGenerator objectNameGenerator) {
        if (loadedObjEntities.isEmpty()) {
            return;
        }
        Collection<ObjEntity> entitiesForDelete = new LinkedList<>();

        for (ObjEntity curEntity : loadedObjEntities) {
            ManyToManyCandidateEntity entity = ManyToManyCandidateEntity.build(curEntity);

            if (entity != null) {
                entity.optimizeRelationships(objectNameGenerator);
                entitiesForDelete.add(curEntity);
            }
        }

        // remove needed entities
        for (ObjEntity curDeleteEntity : entitiesForDelete) {
            map.removeObjEntity(curDeleteEntity.getName(), true);
        }
        loadedObjEntities.removeAll(entitiesForDelete);
    }

    @Override
    public void execute(DbImportConfiguration config) throws Exception {
        commit(config, loadDataMap(config));
    }

    protected DbAdapter createAdapter(String adapterType, DataSource dataSource) throws Exception {
        return adapterFactory.createAdapter(adapterType, dataSource);
    }

    protected void commit(DbImportConfiguration config, DataMap sourceDataMap) throws Exception {
        if (hasChanges) {
            DataMap targetDataMap = loadedDataMap;

            syncDataMapProperties(targetDataMap, config);
            applyTokens(targetDataMap, tokens, config);

            saveLoaded(targetDataMap, config);
            this.loadedDataMap = null;
            this.hasChanges = false;
        }
    }

    protected DataMap loadDataMap(DbImportConfiguration config) throws Exception {

        logger.debug("DB connection: {}", config.getDataSourceInfo());
        logger.debug("{}", config);

        DataSource dataSource = config.createDataSource();
        DbAdapter adapter = createAdapter(config.getAdapter(), dataSource);

        DataMap sourceDataMap;
        DataMap targetDataMap = existingTargetMap(config);

        applyDataMapReverseEngineering(targetDataMap, config, dataSource, adapter);

        try (Connection connection = dataSource.getConnection()) {
            sourceDataMap = load(config, adapter, connection);
        }

        if (targetDataMap == null) {

            logger.info("");
            logger.info("DataMap '{}' does not exist. Loaded db model will be saved into '{}'",
                    config.getDataMapName(), config.getCayenneProject());

            hasChanges = true;
            targetDataMap = newTargetDataMap(config);
        }
        this.loadedDataMap = targetDataMap;

        // In that moment our data map fills with source map
        // transform source DataMap before merging
        transformSourceBeforeMerge(sourceDataMap, targetDataMap, config);

        MergerTokenFactory mergerTokenFactory = mergerTokenFactoryProvider.get(adapter);

        DbLoaderConfiguration loaderConfig = config.getDbLoaderConfig();
        tokens = DataMapMerger.builder(mergerTokenFactory)
           .filters(loaderConfig.getFiltersConfig())
           .skipPKTokens(loaderConfig.isSkipPrimaryKeyLoading())
           .skipRelationshipsTokens(loaderConfig.isSkipRelationshipsLoading())
           .build()
           .createMergeTokens(targetDataMap, sourceDataMap);
        tokens = log(sort(reverse(mergerTokenFactory, tokens)));

        hasChanges |= checkDataMapProperties(targetDataMap, config);
        hasChanges |= hasTokensToImport(tokens);
        return sourceDataMap;
    }

    /**
     * Copies the reverse engineering settings of the target DataMap to the import configuration, if
     * {@link DbImportConfiguration#isUseDataMapReverseEngineering()} is true.
     *
     * @param targetDataMap the existing DataMap to import into, or null
     * @since 6.0
     */
    protected void applyDataMapReverseEngineering(DataMap targetDataMap,
                                                  DbImportConfiguration config,
                                                  DataSource dataSource,
                                                  DbAdapter adapter) throws SQLException {
        ReverseEngineering dataMapReverseEngineering = targetDataMap != null
                ? targetDataMap.getReverseEngineering()
                : null;
        if (config.isUseDataMapReverseEngineering() && dataMapReverseEngineering != null) {
            putReverseEngineeringToConfig(dataMapReverseEngineering, config, dataSource, adapter);
        }
        if (dataMapReverseEngineering != null && !config.isUseDataMapReverseEngineering()) {
            logger.warn("Found several dbimport configs. DataMap dbimport config was skipped. " +
                    "Configuration selected from build file");
        }
        if (dataMapReverseEngineering == null && config.isUseDataMapReverseEngineering()) {
            logger.warn("Missing dbimport config. Database is imported completely.");
        }
    }

    private void putReverseEngineeringToConfig(ReverseEngineering reverseEngineering,
                                               DbImportConfiguration config,
                                               DataSource dataSource,
                                               DbAdapter dbAdapter) throws SQLException {
        config.setSkipRelationshipsLoading(reverseEngineering.getSkipRelationshipsLoading());
        config.setSkipPrimaryKeyLoading(reverseEngineering.getSkipPrimaryKeyLoading());
        config.setStripFromTableNames(reverseEngineering.getStripFromTableNames());
        config.setTableTypes(reverseEngineering.getTableTypes());
        config.setMeaningfulPkTables(reverseEngineering.getMeaningfulPkTables());
        config.setNamingStrategy(reverseEngineering.getNamingStrategy());
        config.setFiltersConfig(new FiltersConfigBuilder(
                new ReverseEngineering(reverseEngineering))
                .dataSource(dataSource)
                .dbAdapter(dbAdapter)
                .build());
        config.setForceDataMapCatalog(reverseEngineering.isForceDataMapCatalog());
        config.setForceDataMapSchema(reverseEngineering.isForceDataMapSchema());
        config.setDefaultPackage(reverseEngineering.getDefaultPackage());
        config.setUseJava7Types(reverseEngineering.isUseJava7Types());
    }

    protected void transformSourceBeforeMerge(DataMap sourceDataMap, DataMap targetDataMap, DbImportConfiguration configuration) {
        if (configuration.isForceDataMapCatalog()) {
            String catalog = targetDataMap.getDefaultCatalog();
            for (DbEntity e : sourceDataMap.getDbEntities()) {
                e.setCatalog(catalog);
            }
        }

        if (configuration.isForceDataMapSchema()) {
            String schema = targetDataMap.getDefaultSchema();
            for (DbEntity e : sourceDataMap.getDbEntities()) {
                e.setSchema(schema);
            }
        }
    }

    public boolean hasTokensToImport(Collection<MergerToken> tokens) {

        if (tokens.isEmpty()) {
            logger.info("");
            logger.info("Detected changes: No changes to import.");
            return false;
        }

        return true;

    }

    private boolean checkDataMapProperties(DataMap targetDataMap, DbImportConfiguration config) {
        String defaultPackage = config.getDefaultPackage();
        if (defaultPackage == null || isBlank(defaultPackage)) {
            return false;
        }

        return defaultPackage.equals(targetDataMap.getDefaultPackage());
    }

    private void syncDataMapProperties(DataMap targetDataMap, DbImportConfiguration config) {
        String defaultPackage = config.getDefaultPackage();
        if (defaultPackage == null || isBlank(defaultPackage)) {
            return;
        }

        targetDataMap.setDefaultPackage(defaultPackage);
    }

    private void relationshipsSanity(DataMap executed) {
        for (ObjEntity objEntity : executed.getObjEntities()) {
            List<ObjRelationship> rels = new LinkedList<>(objEntity.getRelationships());
            for (ObjRelationship rel : rels) {
                if (rel.getSourceEntity() == null || rel.getTargetEntity() == null) {
                    logger.error("Incorrect obj relationship source or target entity is null: {}", rel);

                    objEntity.removeRelationship(rel.getName());
                }
            }
        }
    }

    protected Collection<MergerToken> log(List<MergerToken> tokens) {
        logger.info("");
        if (tokens.isEmpty()) {
            logger.info("Detected changes: No changes to import.");
            return tokens;
        }

        logger.info("Detected changes: ");
        for (MergerToken token : tokens) {
            logger.info(String.format("    %-20s %s", token.getTokenName(), token.getTokenValue()));
        }
        logger.info("");

        return tokens;
    }

    /**
     * Returns the DataMap to import into from the Cayenne project, or null if the project or the DataMap does not
     * exist yet. If the configuration has no DataMap name, it is set to the name of the only DataMap of the project.
     */
    protected DataMap existingTargetMap(DbImportConfiguration configuration) throws IOException {

        File projectFile = configuration.getCayenneProject();
        if (projectFile == null) {
            throw new CayenneRuntimeException("Cayenne project file is not set");
        }

        Project project = projectFile.exists() ? loadProject(projectFile) : null;
        if (configuration.getDataMapName() == null) {
            if (project == null) {
                throw new CayenneRuntimeException(
                        "The name of the DataMap to import into is not set, and project '%s' does not exist",
                        projectFile);
            }
            configuration.setDataMapName(DataMapSelector.select(project, null).getName());
        }

        DataMap dataMap = project != null ? project.getDataMap(configuration.getDataMapName()) : null;
        if (dataMap != null) {
            dataMap.setNamespace(new EntityResolver(Collections.singleton(dataMap)));
        }

        return dataMap;
    }

    private Project loadProject(File projectFile) throws MalformedURLException {
        return projectLoader.load(new URLResource(projectFile.toURI().toURL()));
    }

    protected DataMap newTargetDataMap(DbImportConfiguration config) throws IOException {

        DataMap dataMap = new DataMap();

        dataMap.setName(config.getDataMapName());
        dataMap.setNamespace(new EntityResolver(Collections.singleton(dataMap)));

        // update map defaults

        // do not override default package of existing DataMap unless it is
        // explicitly requested by the plugin caller
        String defaultPackage = config.getDefaultPackage();
        if (defaultPackage != null && defaultPackage.length() > 0) {
            dataMap.setDefaultPackage(defaultPackage);
        }

        CatalogFilter[] catalogs = config.getDbLoaderConfig().getFiltersConfig().getCatalogs();
        if (catalogs.length == 1) {
            // do not override default catalog of existing DataMap unless it is
            // explicitly requested by the plugin caller, and the provided catalog is
            // not a pattern
            String catalog = catalogs[0].name;
            if (catalog != null && catalog.length() > 0 && catalog.indexOf('%') < 0) {
                dataMap.setDefaultCatalog(catalog);
            }

            // do not override default schema of existing DataMap unless it is
            // explicitly requested by the plugin caller, and the provided schema is
            // not a pattern
            SchemaFilter[] schemas = catalogs[0].schemas;
            if(schemas.length == 1) {
                String schema = schemas[0].name;
                if (schema != null && schema.length() > 0 && schema.indexOf('%') < 0) {
                    dataMap.setDefaultSchema(schema);
                }
            }
        }

        return dataMap;
    }

    private List<MergerToken> reverse(MergerTokenFactory mergerTokenFactory, Iterable<MergerToken> mergeTokens) {

        List<MergerToken> tokens = new LinkedList<>();
        for (MergerToken token : mergeTokens) {
            if (token instanceof AbstractToModelToken) {
                continue;
            }
            tokens.add(token.createReverse(mergerTokenFactory));
        }
        return tokens;
    }

    private void applyTokens(DataMap targetDataMap, Collection<MergerToken> tokens, DbImportConfiguration config) {

        if (tokens.isEmpty()) {
            logger.info("");
            logger.info("Detected changes: No changes to import.");
        }

        final Collection<ObjEntity> loadedObjEntities = new LinkedList<>();
        ModelMergeDelegate mergeDelegate = new ProxyModelMergeDelegate(config.createMergeDelegate()) {
            @Override
            public void objEntityAdded(ObjEntity ent) {
                loadedObjEntities.add(ent);
                super.objEntityAdded(ent);
            }
        };

        ObjectNameGenerator nameGenerator = config.createNameGenerator();
        MergerContext mergerContext = MergerContext.builder(targetDataMap)
                .delegate(mergeDelegate)
                .nameGenerator(nameGenerator)
                .usingJava7Types(config.isUseJava7Types())
                .meaningfulPKFilter(config.createMeaningfulPKFilter())
                .build();

        for (MergerToken token : tokens) {
            try {
                token.execute(mergerContext);
            } catch (Throwable th) {
                String message = "Migration Error. Can't apply changes from token: " + token.getTokenName()
                        + " (" + token.getTokenValue() + ")";

                logger.error(message, th);
                mergerContext.getValidationResult().addFailure(new SimpleValidationFailure(th, message));
            }
        }

        ValidationResult failures = mergerContext.getValidationResult();
        if (failures.hasFailures()) {
            logger.info("Migration Complete.");
            logger.warn("Migration finished. The following problem(s) were encountered and ignored.");
            for (ValidationFailure failure : failures.getFailures()) {
                logger.warn(failure.toString());
            }
        } else {
            logger.info("Migration Complete Successfully.");
        }

        flattenManyToManyRelationships(targetDataMap, loadedObjEntities, nameGenerator);
        relationshipsSanity(targetDataMap);
    }

    protected void logMessages(List<String> messages) {
        messages.forEach(logger::info);
    }

    /**
     * Saves the Cayenne project with the imported DataMap, creating the project file if it does not exist.
     */
    protected void saveLoaded(DataMap dataMap, DbImportConfiguration config) throws MalformedURLException {
        Project project = dataMap.getProject();

        // a new DataMap
        if (project == null) {
            File projectFile = config.getCayenneProject();
            if (projectFile.exists()) {
                project = loadProject(projectFile);
            } else {
                project = new Project();
                project.setName(getProjectNameFromFileName(projectFile.getName()));
                project.setConfigurationSource(new URLResource(projectFile.toURI().toURL()));
                logger.info("Project file does not exist. New project will be saved into '{}'",
                        projectFile.getAbsolutePath());
            }

            DataMap oldDataMap = project.getDataMap(dataMap.getName());
            if (oldDataMap != null) {
                project.getDataMaps().remove(oldDataMap);
            }

            dataMap.setProject(project);
            project.getDataMaps().add(dataMap);
        }

        projectSaver.save(project);

        logger.info("");
        logger.info("All changes saved.");
    }

    protected String getProjectNameFromFileName(String fileName) {
        int xmlExtPosition = fileName.lastIndexOf(".xml");
        String name = fileName.substring(0, xmlExtPosition == -1 ? fileName.length() : xmlExtPosition);
        if(fileName.startsWith("cayenne-")) {
            name = name.substring("cayenne-".length());
        }
        return name;
    }

    protected DataMap load(DbImportConfiguration config, DbAdapter adapter, Connection connection) throws Exception {
        return createDbLoader(adapter, connection, config).load();
    }

    protected DbLoader createDbLoader(DbAdapter adapter, Connection connection, DbImportConfiguration config) {
        return new DbLoader(adapter, connection,
                config.getDbLoaderConfig(),
                config.createLoaderDelegate(),
                config.createNameGenerator());
    }
}