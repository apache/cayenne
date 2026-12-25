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

package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.runner;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportAction;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfiguration;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportModule;
import org.apache.cayenne.dbsync.reverse.dbload.DbLoaderDelegate;
import org.apache.cayenne.dbsync.reverse.filters.FiltersConfigBuilder;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.pref.dbconnector.DBConnector;
import org.apache.cayenne.modeler.dbconnector.DBConnectorFactory;
import org.apache.cayenne.modeler.service.classloader.ModelerClassLoader;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.db.DatabaseFactories;

import javax.sql.DataSource;
import java.sql.SQLException;

public class ModelerDbLoaderContext {

    private final ProjectSession session;
    private final DataMap dataMap;
    private final Application application;

    private DbImportConfiguration config;

    // set by the UI and checked by the loader thread
    private volatile boolean stopping;

    public ModelerDbLoaderContext(ProjectSession session, Application application, DataMap dataMap) {
        this.session = session;
        this.application = application;
        this.dataMap = dataMap;
    }

    public DataMap getDataMap() {
        return dataMap;
    }

    public ProjectSession getProjectSession() {
        return session;
    }

    public Application getApplication() {
        return application;
    }

    public boolean isStopping() {
        return stopping;
    }

    public void setStopping(boolean stopping) {
        this.stopping = stopping;
    }

    /**
     * Reads the DB schema and compares it with the DataMap, without changing the DataMap. Should not be called on the
     * event dispatch thread.
     *
     * @return the importer that holds the changes and can apply them
     */
    public ModelerDbImportAction load(DBConnector connectionInfo) throws Exception {
        buildConfig(connectionInfo);

        ModelerDbImportAction importer = (ModelerDbImportAction) application
                .createToolsInjector(new DbImportModule(), new ModelerDbImportModule(this))
                .getInstance(DbImportAction.class);
        importer.execute(config);
        return importer;
    }

    private void buildConfig(DBConnector connectionInfo) throws Exception {
        DbImport dataMapDbImport = dataMap.getDbImport();
        if (dataMapDbImport == null) {
            throw new CayenneRuntimeException("No DB Import configuration in “%s”", dataMap.getName());
        }

        // a copy, as building the filters changes the settings
        DbImport dbImport = new DbImport(dataMapDbImport);

        DbImportConfiguration config = new DbImportConfiguration() {
            @Override
            public DbLoaderDelegate createLoaderDelegate() {
                return new ModelerDbLoaderDelegate(ModelerDbLoaderContext.this);
            }

            @Override
            public DataSource createDataSource() {
                try {
                    // load the driver from the current Modeler classpath
                    return new DBConnectorFactory(application.getClassLoader())
                            .makeDataSource(connectionInfo);
                } catch (SQLException e) {
                    throw new CayenneRuntimeException("Error creating DataSource: %s", e, e.getMessage());
                }
            }
        };
        fillConfig(config, connectionInfo, dbImport);
        config.setDataMapName(dataMap.getName());
        this.config = config;
    }

    private void fillConfig(DbImportConfiguration config, DBConnector connectionInfo,
                            DbImport dbImport) throws Exception {
        config.setDialect(connectionInfo.getDialect());
        config.setUsername(connectionInfo.getUserName());
        config.setPassword(connectionInfo.getPassword());
        config.setDriver(connectionInfo.getJdbcDriver());
        config.setUrl(connectionInfo.getUrl());

        ModelerClassLoader classLoader = application.getClassLoader();
        DatabaseFactories dialects = application.createToolsInjector().getInstance(DatabaseFactories.class);
        config.getDbLoaderConfig().setFiltersConfig(new FiltersConfigBuilder(dbImport)
                .dataSource(new DBConnectorFactory(classLoader).makeDataSource(connectionInfo))
                .database(new DBConnectorFactory(classLoader).makeDatabase(connectionInfo, dialects))
                .build());
        config.setMeaningfulPkTables(dbImport.getMeaningfulPkTables());
        config.setDefaultPackage(dbImport.getDefaultPackage());
        config.setStripFromTableNames(dbImport.getStripFromTableNames());
        config.setUseJava7Types(dbImport.isUseJava7Types());
        config.setForceDataMapCatalog(dbImport.isForceDataMapCatalog());
        config.setForceDataMapSchema(dbImport.isForceDataMapSchema());
        config.setSkipRelationshipsLoading(dbImport.getSkipRelationshipsLoading());
        config.setSkipPrimaryKeyLoading(dbImport.getSkipPrimaryKeyLoading());
        String[] tableTypes = dbImport.getTableTypes();
        if(tableTypes.length != 0) {
            config.setTableTypes(tableTypes);
        } else {
            config.setTableTypes(new String[]{"TABLE", "VIEW"});
        }
    }
}
