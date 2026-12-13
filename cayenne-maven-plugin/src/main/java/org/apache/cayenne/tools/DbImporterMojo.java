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

import org.apache.cayenne.db.Database;
import org.apache.cayenne.dbsync.DbSyncModule;
import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportAction;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfiguration;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfigurationValidator;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportModule;
import org.apache.cayenne.dbsync.reverse.filters.FiltersConfigBuilder;
import org.apache.cayenne.di.ClassLoaderManager;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.tools.dbimport.MavenDbImport;
import org.apache.cayenne.util.Util;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.di.spi.ModuleLoader;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.slf4j.Logger;

import javax.sql.DataSource;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Maven mojo to reverse engineer datamap from DB.
 *
 * @since 3.0
 */
@Mojo(name = "cdbimport", defaultPhase = LifecyclePhase.GENERATE_SOURCES, requiresDependencyResolution = ResolutionScope.COMPILE)
public class DbImporterMojo extends AbstractMojo {

    /**
     * The SQL dialect name of the database, e.g. "postgres" or "mysql". This parameter is optional. When it is not
     * set, Cayenne detects the DB type and picks the dialect accordingly.
     *
     * @since 6.0
     */
    @Parameter
    private String dialect;

    /**
     * Not supported since 6.0, replaced with "dialect". Kept to fail with a clear message.
     */
    @Parameter
    @Deprecated(since = "6.0")
    private String adapter;

    /**
     * Connection properties.
     *
     * @see DbImportDataSourceConfig
     * @since 4.0
     */
    @Parameter
    private DbImportDataSourceConfig dataSource = new DbImportDataSourceConfig();

    /**
     * Cayenne project file ({@code cayenne-*.xml}) to import into. Created if it does not exist.
     *
     * @since 4.1
     */
    @Parameter(required = true)
    private File cayenneProject;

    /**
     * The name of the DataMap of the project to import into. Created if it does not exist. Optional, if the project
     * has a single DataMap.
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
     * An object that contains reverse engineering rules.
     */
    @Parameter(name = "dbimport", property = "dbimport", alias = "dbImport")
    private MavenDbImport dbImportConfig = new MavenDbImport();

    @Parameter(defaultValue = "${project}" )
    private MavenProject project;

    public void execute() throws MojoExecutionException, MojoFailureException {

        checkRemovedParameter(map, "map", "'cayenneProject' and 'dataMap'");
        checkAdapterParameter(adapter);
        final Logger logger = new MavenLogger(this);

        if (project == null) {
            throw new MojoExecutionException("Can't load MavenProject.");
        }

        // check missing data source parameters
        dataSource.validate();
        // the modules extending the tools (e.g. with custom dialects) are loaded from the project dependencies
        MavenPluginClassLoaderManager classLoaderManager = new MavenPluginClassLoaderManager(project);
        List<Module> modules = new ArrayList<>(
                new ModuleLoader().load(CayenneToolsModuleProvider.class, classLoaderManager.getClassLoader("")));
        modules.add(new DbSyncModule());
        modules.add(new ToolsModule(logger));
        modules.add(new DbImportModule());
        modules.add(binder -> binder.bind(ClassLoaderManager.class).toInstance(classLoaderManager));
        Injector injector = DIBootstrap.createInjector(modules);

        DbImport dbImport = getDbImport();
        final DbImportConfiguration config = createConfig(dbImport, logger);

        DatabaseFactories databaseFactories = injector.getInstance(DatabaseFactories.class);
        try {
            DataSource dataSource = config.createDataSource();
            Database database = databaseFactories.database(config.getDialect(), null, dataSource, null);
            config.setFiltersConfig(new FiltersConfigBuilder(dbImport)
                    .dataSource(dataSource)
                    .database(database)
                    .build());
        } catch (Exception e) {
            throw new MojoExecutionException("Error getting dataSource", e);
        }

        final DbImportConfigurationValidator validator = new DbImportConfigurationValidator(
                dbImport, config, injector);

        // TODO: "validator.validate()" creates an adapter (detecting the DB type), then "DbImportAction.execute()"
        //   does it again. The adapter should be created once and shared to avoid this extra operation

        try {
            validator.validate();
        } catch (Exception ex) {
            throw new MojoExecutionException(ex.getMessage(), ex);
        }

        try {
            injector.getInstance(DbImportAction.class).execute(config);
        } catch (Exception ex) {
           final Throwable th = Util.unwindException(ex);

            String message = "Error importing database schema";

            if (th.getLocalizedMessage() != null) {
                message += ": " + th.getLocalizedMessage();
            }

            getLog().error(message);
            throw new MojoExecutionException(message, th);
        }
    }

    DbImportConfiguration createConfig(Logger logger) {
        return createConfig(getDbImport(), logger);
    }

    DbImportConfiguration createConfig(DbImport dbImport, Logger logger) {

        DbImportConfiguration config = new DbImportConfiguration();
        if (dbImport.getCatalogs().size() == 0 && dbImport.isEmptyContainer()) {
            config.setUseDataMapDbImport(true);
        }
        config.setDialect(dialect);
        config.setDefaultPackage(dbImport.getDefaultPackage());
        config.setDriver(dataSource.getDriver());
        config.setForceDataMapCatalog(dbImport.isForceDataMapCatalog());
        config.setForceDataMapSchema(dbImport.isForceDataMapSchema());
        config.setLogger(logger);
        config.setMeaningfulPkTables(dbImport.getMeaningfulPkTables());
        config.setNamingStrategy(dbImport.getNamingStrategy());
        config.setPassword(dataSource.getPassword());
        config.setSkipRelationshipsLoading(dbImport.getSkipRelationshipsLoading());
        config.setSkipPrimaryKeyLoading(dbImport.getSkipPrimaryKeyLoading());
        config.setStripFromTableNames(dbImport.getStripFromTableNames());
        config.setTableTypes(dbImport.getTableTypes());
        config.setCayenneProject(cayenneProject);
        config.setDataMapName(dataMap);
        config.setUrl(dataSource.getUrl());
        config.setUsername(dataSource.getUsername());
        config.setUseJava7Types(dbImport.isUseJava7Types());

        return config;
    }


    public File getCayenneProject() {
        return cayenneProject;
    }

    public void setCayenneProject(File cayenneProject) {
        this.cayenneProject = cayenneProject;
    }

    // fails on the parameters of the build files written for the projects with separate DataMap files
    static void checkRemovedParameter(Object value, String name, String replacement) throws MojoFailureException {
        if (value != null) {
            throw new MojoFailureException("'" + name + "' parameter is no longer supported, as the DataMaps are "
                    + "stored in the Cayenne project file since 6.0. Use " + replacement + " instead.");
        }
    }

    // fails on the "adapter" parameter of the build files written before 6.0
    static void checkAdapterParameter(String adapter) throws MojoFailureException {
        if (adapter != null) {
            throw new MojoFailureException("'adapter' parameter is no longer supported since 6.0. Use 'dialect' "
                    + "with the dialect name of the database (e.g. 'postgres') instead.");
        }
    }

    public void setDbimport(MavenDbImport dbImportConfig) {
        this.dbImportConfig = dbImportConfig;
    }

    public void setDbImport(MavenDbImport dbImportConfig) {
        this.dbImportConfig = dbImportConfig;
    }

    /**
     * @since 6.0
     */
    public MavenDbImport getDbImportConfig() {
        return dbImportConfig;
    }

    /**
     * Returns reverse engineering settings built from the "dbimport" configuration.
     */
    public DbImport getDbImport() {
        return dbImportConfig.toDbImport();
    }

    public DbImportDataSourceConfig getDataSource() {
        return dataSource;
    }
}


