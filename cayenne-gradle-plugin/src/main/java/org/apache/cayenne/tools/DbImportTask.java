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

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import groovy.lang.Closure;
import org.apache.cayenne.dbsync.DbSyncModule;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportAction;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfiguration;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportModule;
import org.apache.cayenne.di.ClassLoaderManager;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.tools.model.DataSourceConfig;
import org.apache.cayenne.tools.model.DbImportConfig;
import org.apache.cayenne.util.Util;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;
import org.gradle.api.tasks.TaskExecutionException;
import org.apache.cayenne.di.spi.DefaultClassLoaderManager;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.di.spi.ModuleLoader;

/**
 * @since 4.0
 */
public class DbImportTask extends BaseCayenneTask {

    /**
     * The SQL dialect name of the database, e.g. "postgres" or "mysql". This property is optional. When it is not
     * set, Cayenne detects the DB type and picks the dialect accordingly.
     *
     * @since 6.0
     */
    @Input
    @Optional
    private String dialect;

    /**
     * Connection properties.
     *
     * @since 4.0
     */
    @Internal
    private DataSourceConfig dataSource = new DataSourceConfig();

    @Internal
    private DbImportConfig config = new DbImportConfig();

    public DbImportTask() {
        // this task should be executed every invocation, so it is never up to date.
        getOutputs().upToDateWhen(task -> false);
    }

    @TaskAction
    public void runImport() {
        // check missing data source parameters
        dataSource.validate();

        List<Module> modules = new ArrayList<>(
                new ModuleLoader().load(CayenneToolsModuleProvider.class, DbImportTask.class.getClassLoader()));
        modules.add(new DbSyncModule());
        modules.add(new ToolsModule(getLogger()));
        modules.add(new DbImportModule());
        modules.add(binder -> binder.bind(ClassLoaderManager.class).toInstance(new DefaultClassLoaderManager()));
        Injector injector = DIBootstrap.createInjector(modules);

        final DbImportConfiguration config = createConfig();

        if (!this.config.getIgnoredSettings().isEmpty()) {
            getLogger().warn("The following 'cdbimport' settings are no longer supported in the build file and are "
                    + "ignored: "
                    + String.join(", ", this.config.getIgnoredSettings())
                    + ". Define them in the <dbImport> section of the DataMap in the Cayenne project file.");
        }

        try {
            injector.getInstance(DbImportAction.class).execute(config);
        } catch (Exception ex) {
            final Throwable th = Util.unwindException(ex);

            String message = "Error importing database schema";

            if (th.getLocalizedMessage() != null) {
                message += ": " + th.getLocalizedMessage();
            }

            getLogger().error(message);
            throw new TaskExecutionException(this, th);
        }
    }

    DbImportConfiguration createConfig() {

        DbImportConfiguration config = new DbImportConfiguration();
        config.setDialect(dialect);
        config.setDriver(dataSource.getDriver());
        config.setLogger(getLogger());
        config.setPassword(dataSource.getPassword());
        config.setUrl(dataSource.getUrl());
        config.setUsername(dataSource.getUsername());
        config.setNamingStrategy(this.config.getNamingStrategy());
        config.setCayenneProject(getCayenneProjectFile());
        config.setDataMapName(getDataMap());

        return config;
    }

    @OutputFile
    public File getCayenneProjectFile() {
        return super.getCayenneProjectFile();
    }

    public void dbImport(final Closure<?> closure) {
        getProject().configure(config, closure);
    }

    public void dbimport(final Closure<?> closure) {
        dbImport(closure);
    }

    public void dataSource(final Closure<?> closure) {
        getProject().configure(dataSource, closure);
    }

    public DataSourceConfig getDataSource() {
        return dataSource;
    }

    public DbImportConfig getConfig() {
        return config;
    }

    /**
     * @since 6.0
     */
    public String getDialect() {
        return dialect;
    }

    /**
     * @since 6.0
     */
    public void setDialect(String dialect) {
        this.dialect = dialect;
    }

    /**
     * @since 6.0
     */
    public void dialect(String dialect) {
        setDialect(dialect);
    }

    /**
     * Not supported since 6.0, replaced with "dialect".
     *
     * @deprecated since 6.0
     */
    @Deprecated(since = "6.0")
    public void setAdapter(String adapter) {
        throw renamedAdapterProperty();
    }

    /**
     * @deprecated since 6.0
     */
    @Deprecated(since = "6.0")
    public void adapter(String adapter) {
        setAdapter(adapter);
    }
}