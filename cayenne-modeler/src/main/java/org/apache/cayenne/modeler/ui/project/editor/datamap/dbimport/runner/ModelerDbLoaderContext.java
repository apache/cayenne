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
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfiguration;
import org.apache.cayenne.dbsync.reverse.dbload.DbLoaderDelegate;
import org.apache.cayenne.dbsync.reverse.filters.FiltersConfigBuilder;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.pref.dbconnector.DBConnector;
import org.apache.cayenne.modeler.dbconnector.DBConnectorFactory;
import org.apache.cayenne.modeler.service.classloader.ModelerClassLoader;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.util.Util;
import org.apache.cayenne.db.DatabaseFactories;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import javax.swing.*;
import java.sql.Connection;
import java.sql.SQLException;

public class ModelerDbLoaderContext {

    private static final Logger LOGGER = LoggerFactory.getLogger(ModelerDbLoaderContext.class);

    private final ProjectSession session;
    private final DataMap dataMap;
    private final Application application;

    private DbImportConfiguration config;
    private Connection connection;
    private boolean stopping;
    private String loadStatusNote;
    private volatile boolean isInterrupted;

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

    void setConfig(DbImportConfiguration config) {
        this.config = config;
    }

    public DbImportConfiguration getConfig() {
        return config;
    }

    public void setConnection(Connection connection) {
        this.connection = connection;
    }

    public Connection getConnection() {
        return connection;
    }

    public boolean isStopping() {
        return stopping;
    }

    public void setStopping(boolean stopping) {
        this.stopping = stopping;
    }

    public String getStatusNote() {
        return loadStatusNote;
    }

    public void setStatusNote(String loadStatusNote) {
        this.loadStatusNote = loadStatusNote;
    }

    public boolean buildConfig(DBConnector connectionInfo) {
        if (connectionInfo == null) {
            return false;
        }
        DbImport dataMapDbImport = dataMap.getDbImport();
        if(dataMapDbImport == null) {
            return false;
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
        setConfig(config);

        prepareDataMap();

        return true;
    }

    private void fillConfig(DbImportConfiguration config, DBConnector connectionInfo,
                            DbImport dbImport) {
        config.setDialect(connectionInfo.getDialect());
        config.setUsername(connectionInfo.getUserName());
        config.setPassword(connectionInfo.getPassword());
        config.setDriver(connectionInfo.getJdbcDriver());
        config.setUrl(connectionInfo.getUrl());

        try {
            ModelerClassLoader classLoader = application.getClassLoader();
            DatabaseFactories dialects = application.createToolsInjector().getInstance(DatabaseFactories.class);
            config.getDbLoaderConfig().setFiltersConfig(new FiltersConfigBuilder(dbImport)
                    .dataSource(new DBConnectorFactory(classLoader).makeDataSource(connectionInfo))
                    .database(new DBConnectorFactory(classLoader).makeDatabase(connectionInfo, dialects))
                    .build());
        } catch (Exception e) {
            processException(e, "Fail while building configs.");
        }
        config.setMeaningfulPkTables(dbImport.getMeaningfulPkTables());
        config.setNamingStrategy(dbImport.getNamingStrategy());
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

    private void prepareDataMap() {
        getConfig().setDataMapName(dataMap.getName());
    }

    public void processException(final Throwable th, final String message) {
        LOGGER.info("Exception on reverse engineering", Util.unwindException(th));
        isInterrupted = true;
        SwingUtilities.invokeLater(() -> JOptionPane
                .showMessageDialog(session.app().getFrame(), th.getMessage(), message, JOptionPane.ERROR_MESSAGE));
    }

    public boolean isInterrupted() {
        return isInterrupted;
    }
}
