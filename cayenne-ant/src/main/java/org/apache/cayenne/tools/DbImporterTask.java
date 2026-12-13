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

import javax.sql.DataSource;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.apache.cayenne.project.DataSourceDescriptor;
import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.dbsync.DbSyncModule;
import org.apache.cayenne.dbsync.naming.DefaultObjectNameGenerator;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportAction;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfiguration;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfigurationValidator;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportModule;
import org.apache.cayenne.dbsync.reverse.filters.FiltersConfigBuilder;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.project.dbimport.Catalog;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.tools.dbimport.AntFilterContainer;
import org.apache.cayenne.tools.dbimport.AntIncludeTable;
import org.apache.cayenne.tools.dbimport.AntPatternParam;
import org.apache.cayenne.tools.dbimport.AntSchemaContainer;
import org.apache.cayenne.tools.dbimport.AntTextElement;
import org.apache.cayenne.util.Util;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.di.spi.ModuleLoader;
import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.Project;
import org.apache.tools.ant.Task;
import org.slf4j.Logger;

public class DbImporterTask extends Task {

    private final DbImportConfiguration config;

    // reverse engineering config is flattened into the task
    private final AntSchemaContainer filters;
    private final List<AntSchemaContainer> catalogs;
    private final List<String> tableTypes;
    private boolean skipRelationshipsLoading;
    private boolean skipPrimaryKeyLoading;

    public DbImporterTask() {
        this.config = new DbImportConfiguration();
        this.config.setUseJava7Types(false);
        this.config.setNamingStrategy(DefaultObjectNameGenerator.class.getName());

        this.filters = new AntSchemaContainer();
        this.catalogs = new ArrayList<>();
        this.tableTypes = new ArrayList<>();
    }

    public void addConfiguredIncludeColumn(AntPatternParam includeColumn) {
        filters.addConfiguredIncludeColumn(includeColumn);
    }

    public void addConfiguredExcludeColumn(AntPatternParam excludeColumn) {
        filters.addConfiguredExcludeColumn(excludeColumn);
    }

    public void addConfiguredIncludeTable(AntIncludeTable includeTable) {
        filters.addConfiguredIncludeTable(includeTable);
    }

    public void addConfiguredExcludeTable(AntPatternParam excludeTable) {
        filters.addConfiguredExcludeTable(excludeTable);
    }

    /**
     * @since 4.1
     */
    public void addConfiguredExcludeRelationship(AntPatternParam excludeRelationship) {
        filters.addConfiguredExcludeRelationship(excludeRelationship);
    }

    public void addConfiguredIncludeProcedure(AntPatternParam includeProcedure) {
        filters.addConfiguredIncludeProcedure(includeProcedure);
    }

    public void addConfiguredExcludeProcedure(AntPatternParam excludeProcedure) {
        filters.addConfiguredExcludeProcedure(excludeProcedure);
    }

    public void setSkipRelationshipsLoading(boolean skipRelationshipsLoading) {
        this.skipRelationshipsLoading = skipRelationshipsLoading;
    }

    public void setSkipPrimaryKeyLoading(boolean skipPrimaryKeyLoading) {
        this.skipPrimaryKeyLoading = skipPrimaryKeyLoading;
    }

    public void addConfiguredTableType(AntTextElement type) {
        tableTypes.add(type.getName());
    }

    public void addConfiguredSchema(AntFilterContainer schema) {
        filters.addConfiguredSchema(schema);
    }

    public void addConfiguredCatalog(AntSchemaContainer catalog) {
        catalogs.add(catalog);
    }

    @Override
    public void execute() {
        Logger logger = new AntLogger(this);
        DbImport dbImport = getDbImport();
        List<Module> modules = new ArrayList<>(
                new ModuleLoader().load(CayenneToolsModuleProvider.class, DbImporterTask.class.getClassLoader()));
        modules.add(new DbSyncModule());
        modules.add(new ToolsModule(logger));
        modules.add(new DbImportModule());
        Injector injector = DIBootstrap.createInjector(modules);

        if (dbImport.getCatalogs().size() == 0 && dbImport.isEmptyContainer()) {
            config.setUseDataMapDbImport(true);
        }

        try {
            DataSource dataSource = config.createDataSource();
            Database database = injector.getInstance(DatabaseFactories.class)
                    .database(config.getDialect(), null, dataSource, null);
            config.setFiltersConfig(new FiltersConfigBuilder(dbImport)
                    .dataSource(dataSource)
                    .database(database)
                    .build());
        } catch (Exception e) {
            throw new BuildException("Error getting dataSource", e);
        }

        validateAttributes();

        config.setLogger(logger);
        config.setSkipRelationshipsLoading(dbImport.getSkipRelationshipsLoading());
        config.setSkipPrimaryKeyLoading(dbImport.getSkipPrimaryKeyLoading());
        config.setTableTypes(dbImport.getTableTypes());

        DbImportConfigurationValidator validator = new DbImportConfigurationValidator(dbImport, config, injector);
        try {
            validator.validate();
        } catch (Exception ex) {
            throw new BuildException(ex.getMessage(), ex);
        }

        try {
            injector.getInstance(DbImportAction.class).execute(config);
        } catch (Exception ex) {
            Throwable th = Util.unwindException(ex);

            String message = "Error importing database schema";

            if (th.getLocalizedMessage() != null) {
                message += ": " + th.getLocalizedMessage();
            }

            log(message, Project.MSG_ERR);
            throw new BuildException(message, th);
        } finally {
            injector.shutdown();
        }
    }

    /**
     * Validates attributes that are not related to internal
     * DefaultClassGenerator. Throws BuildException if attributes are invalid.
     */
    protected void validateAttributes() throws BuildException {
        StringBuilder error = new StringBuilder("");

        if (config.getCayenneProject() == null) {
            error.append("The 'cayenneProject' attribute must be set.\n");
        }

        DataSourceDescriptor dataSourceInfo = config.getDataSourceInfo();
        if (dataSourceInfo.getJdbcDriver() == null) {
            error.append("The 'driver' attribute must be set.\n");
        }

        if (dataSourceInfo.getDataSourceUrl() == null) {
            error.append("The 'url' attribute must be set.\n");
        }

        if (error.length() > 0) {
            throw new BuildException(error.toString());
        }
    }

    /**
     * @since 4.0
     */
    public void setDefaultPackage(String defaultPackage) {
        config.setDefaultPackage(defaultPackage);
    }

    /**
     * @since 4.0
     */
    public void setMeaningfulPkTables(String meaningfulPkTables) {
        config.setMeaningfulPkTables(meaningfulPkTables);
    }

    public void setNamingStrategy(String namingStrategy) {
        config.setNamingStrategy(namingStrategy);
    }

    /**
     * @since 4.0
     */
    public void setStripFromTableNames(String pattern) {
        config.setStripFromTableNames(pattern);
    }

    /**
     * Sets the SQL dialect name of the database, e.g. "postgres" or "mysql". Optional. When it is not set, Cayenne
     * detects the DB type and picks the dialect accordingly.
     *
     * @since 6.0
     */
    public void setDialect(String dialect) {
        config.setDialect(dialect);
    }

    /**
     * Not supported since 6.0, replaced with "dialect".
     *
     * @deprecated since 6.0
     */
    @Deprecated(since = "6.0")
    public void setAdapter(String adapter) {
        throw CayenneTask.renamedAdapterAttribute();
    }

    public void setDriver(String driver) {
        config.setDriver(driver);
    }

    public void setPassword(String password) {
        config.setPassword(password);
    }

    public void setUrl(String url) {
        config.setUrl(url);
    }

    public void setUserName(String username) {
        config.setUsername(username);
    }

    /**
     * @since 4.0
     */
    public void setUseJava7Types(boolean flag) {
        config.setUseJava7Types(flag);
    }

    public void setForceDataMapCatalog(boolean flag) {
        config.setForceDataMapCatalog(flag);
    }

    public void setForceDataMapSchema(boolean flag) {
        config.setForceDataMapSchema(flag);
    }

    /**
     * Returns reverse engineering settings built from the task configuration.
     */
    public DbImport getDbImport() {
        DbImport dbImport = filters.fill(new DbImport());
        catalogs.forEach(c -> dbImport.addCatalog(c.fill(new Catalog())));
        tableTypes.forEach(dbImport::addTableType);
        dbImport.setSkipRelationshipsLoading(skipRelationshipsLoading);
        dbImport.setSkipPrimaryKeyLoading(skipPrimaryKeyLoading);
        return dbImport;
    }

    /**
     * Not supported since 6.0, as the DataMaps are stored in the project file. Use "cayenneProject" and "dataMap".
     *
     * @deprecated since 6.0
     */
    @Deprecated(since = "6.0")
    public void setMap(File map) {
        throw CayenneTask.removedAttribute("map", "'cayenneProject' and 'dataMap'");
    }

    /**
     * @since 6.0
     */
    public String getDataMap() {
        return config.getDataMapName();
    }

    /**
     * Sets the name of the DataMap of the project to import into. Optional, if the project has a single DataMap.
     *
     * @since 6.0
     */
    public void setDataMap(String dataMap) {
        config.setDataMapName(dataMap);
    }

    /**
     * @since 4.1
     */
    public File getCayenneProject() {
        return config.getCayenneProject();
    }

    /**
     * @since 4.1
     */
    public void setCayenneProject(File cayenneProject) {
        config.setCayenneProject(cayenneProject);
    }

    public DbImportConfiguration toParameters() {
        return config;
    }
}
