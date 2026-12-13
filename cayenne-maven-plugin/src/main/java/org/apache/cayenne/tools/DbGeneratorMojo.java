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

import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.projecttools.DataMapSelector;
import org.apache.cayenne.access.DbGenerator;
import org.apache.cayenne.map.compiled.CompiledSchema;
import org.apache.cayenne.map.compiled.SchemaCompiler;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.datasource.CayenneDataSource;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.dbsync.DbSyncModule;
import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.di.ClassLoaderManager;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.log.NoopSQLLogger;
import org.apache.cayenne.map.DataMap;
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
 * Maven mojo that generates database schema based on Cayenne mapping.
 * It is a logical counterpart of cdbimport mojo.
 *
 * @since 3.0
 */
@Mojo(name = "cdbgen", defaultPhase = LifecyclePhase.PRE_INTEGRATION_TEST, requiresDependencyResolution = ResolutionScope.COMPILE)
public class DbGeneratorMojo extends AbstractMojo {

    /**
     * Cayenne project file ({@code cayenne-*.xml}) with the DataMap to use.
     *
     * @since 6.0
     */
    @Parameter(required = true)
    private File cayenneProject;

    /**
     * The name of the DataMap of the project to use. Optional, if the project has a single DataMap.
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
     * Defines whether cdbgen should drop the tables before attempting to create
     * new ones. Default is <code>false</code>.
     */
    @Parameter(defaultValue = "false")
    private boolean dropTables;

    /**
     * Defines whether cdbgen should drop Cayenne primary key support objects.
     * Default is <code>false</code>.
     */
    @Parameter(defaultValue = "false")
    private boolean dropPK;

    /**
     * Defines whether cdbgen should create new tables. Default is
     * <code>true</code>.
     */
    @Parameter(defaultValue = "true")
    private boolean createTables;

    /**
     * Defines whether cdbgen should create Cayenne-specific auto PK objects.
     * Default is <code>true</code>.
     */
    @Parameter(defaultValue = "true")
    private boolean createPK;

    /**
     * Defines whether cdbgen should create foreign key copnstraints. Default is
     * <code>true</code>.
     */
    @Parameter(defaultValue = "true")
    private boolean createFK;

    @Parameter(defaultValue = "${project}")
    private MavenProject project;

    public void execute() throws MojoExecutionException, MojoFailureException {

        DbImporterMojo.checkRemovedParameter(map, "map", "'cayenneProject' and 'dataMap'");
        DbImporterMojo.checkAdapterParameter(adapter);
        Logger logger = new MavenLogger(this);

        // check missing data source parameters
        dataSource.validate();

        // the modules extending the tools (e.g. with custom dialects) are loaded from the project dependencies
        MavenPluginClassLoaderManager classLoaderManager = new MavenPluginClassLoaderManager(project);
        List<Module> modules = new ArrayList<>(
                new ModuleLoader().load(CayenneToolsModuleProvider.class, classLoaderManager.getClassLoader("")));
        modules.add(new DbSyncModule());
        modules.add(new ToolsModule(logger));
        modules.add(binder -> binder.bind(ClassLoaderManager.class).toInstance(classLoaderManager));
        Injector injector = DIBootstrap.createInjector(modules);

        logger.info("connection settings - [driver: {}, url: {}, username: {}]", dataSource.getDriver(), dataSource.getUrl(), dataSource.getUsername());
        logger.info("generator options - [dropTables: {}, dropPK: {}, createTables: {}, createPK: {}, createFK: {}]", dropTables, dropPK, createTables, createPK, createFK);

        try {
            // load driver taking custom CLASSPATH into account...
            DataSource ds = CayenneDataSource.of(dataSource.getUrl())
                    .driverClass(dataSource.getDriver())
                    .userName(dataSource.getUsername())
                    .password(dataSource.getPassword())
                    .build();

            Database database = database(injector, ds);

            // Load the data map and run the db generator.
            Project project = injector.getInstance(ProjectLoader.class)
                    .load(cayenneProject.toURI().toURL());
            DataMap dataMap = DataMapSelector.select(project, this.dataMap);
            CompiledSchema schema = SchemaCompiler.compile(project.getDataMaps());
            DbGenerator generator = new DbGenerator(database, schema, dataMap.getName(), NoopSQLLogger.getInstance());
            generator.setShouldCreateFKConstraints(createFK);
            generator.setShouldCreatePKSupport(createPK);
            generator.setShouldCreateTables(createTables);
            generator.setShouldDropPKSupport(dropPK);
            generator.setShouldDropTables(dropTables);

            generator.runGenerator(ds);
        } catch (Exception ex) {
            Throwable th = Util.unwindException(ex);
            String message = "Error generating database";
            if (th.getLocalizedMessage() != null) {
                message += ": " + th.getLocalizedMessage();
            }
            logger.error(message);
            throw new MojoExecutionException(message, th);
        }
    }

    private Database database(Injector injector, DataSource dataSource) {
        return injector.getInstance(DatabaseFactories.class).database(dialect, null, dataSource, null);
    }

}
