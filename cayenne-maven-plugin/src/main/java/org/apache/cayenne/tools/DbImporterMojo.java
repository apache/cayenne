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

import org.apache.cayenne.dbsync.DbSyncModule;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportAction;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfiguration;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportModule;
import org.apache.cayenne.di.ClassLoaderManager;
import org.apache.cayenne.di.Injector;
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
import org.codehaus.plexus.configuration.PlexusConfiguration;
import org.slf4j.Logger;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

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
     * Cayenne project file to import into. Created if it does not exist.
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
     * Contains a single optional "namingStrategy" tag, with the name of a Java class implementing
     * {@link org.apache.cayenne.dbsync.naming.ObjectNameGenerator}. The rest of the reverse engineering settings are
     * defined in the Cayenne project file. If present here, they are ignored with a warning.
     */
    @Parameter(name = "dbimport", alias = "dbImport")
    private PlexusConfiguration dbImportConfig;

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

        DbImportConfiguration config = createConfig(logger);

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

        DbImportConfiguration config = new DbImportConfiguration();
        config.setDialect(dialect);
        config.setDriver(dataSource.getDriver());
        config.setLogger(logger);
        config.setNamingStrategy(namingStrategy(logger));
        config.setPassword(dataSource.getPassword());
        config.setCayenneProject(cayenneProject);
        config.setDataMapName(dataMap);
        config.setUrl(dataSource.getUrl());
        config.setUsername(dataSource.getUsername());

        return config;
    }

    // reads the only supported tag of "dbimport", and warns about the rest of them
    private String namingStrategy(Logger logger) {
        if (dbImportConfig == null) {
            return null;
        }

        String namingStrategy = null;
        Set<String> ignored = new TreeSet<>();
        for (PlexusConfiguration child : dbImportConfig.getChildren()) {
            if ("namingStrategy".equals(child.getName())) {
                namingStrategy = child.getValue();
            } else {
                ignored.add(child.getName());
            }
        }

        if (!ignored.isEmpty()) {
            logger.warn("The following 'cdbimport' settings are no longer supported in the build file and are ignored: "
                    + String.join(", ", ignored)
                    + ". Define them in the <dbImport> section of the DataMap in the Cayenne project file.");
        }

        return namingStrategy;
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

    public void setDbimport(PlexusConfiguration dbImportConfig) {
        this.dbImportConfig = dbImportConfig;
    }

    public void setDbImport(PlexusConfiguration dbImportConfig) {
        this.dbImportConfig = dbImportConfig;
    }

    public DbImportDataSourceConfig getDataSource() {
        return dataSource;
    }
}


