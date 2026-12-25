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
import java.util.Set;
import java.util.TreeSet;

import org.apache.cayenne.project.DataSourceDescriptor;
import org.apache.cayenne.dbsync.DbSyncModule;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportAction;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfiguration;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportModule;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.util.Util;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.di.spi.ModuleLoader;
import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.DynamicConfigurator;
import org.apache.tools.ant.Project;
import org.apache.tools.ant.Task;
import org.slf4j.Logger;

public class DbImporterTask extends Task implements DynamicConfigurator {

    // the settings that could be defined in the build file before 6.0. Ant passes the names in lower case
    private static final Set<String> IGNORED_SETTINGS = Set.of(
            "catalog",
            "defaultpackage",
            "excludecolumn",
            "excludeprocedure",
            "excluderelationship",
            "excludetable",
            "forcedatamapcatalog",
            "forcedatamapschema",
            "includecolumn",
            "includeprocedure",
            "includetable",
            "meaningfulpktables",
            "schema",
            "skipprimarykeyloading",
            "skiprelationshipsloading",
            "stripfromtablenames",
            "tabletype");

    private final DbImportConfiguration config;
    private final Set<String> ignoredSettings;

    public DbImporterTask() {
        this.config = new DbImportConfiguration();
        this.ignoredSettings = new TreeSet<>();
    }

    /**
     * Called by Ant for the attributes that have no setters. Ignores the reverse engineering settings that are now
     * defined in the Cayenne project file.
     *
     * @since 6.0
     */
    @Override
    public void setDynamicAttribute(String name, String value) {
        if (!ignore(name)) {
            throw new BuildException("cdbimport doesn't support the \"" + name + "\" attribute");
        }
    }

    /**
     * Called by Ant for the nested elements. Ignores the reverse engineering settings that are now defined in the
     * Cayenne project file.
     *
     * @since 6.0
     */
    @Override
    public Object createDynamicElement(String name) {
        // null results in Ant reporting an unsupported element
        return ignore(name) ? new IgnoredElement() : null;
    }

    private boolean ignore(String name) {
        if (!IGNORED_SETTINGS.contains(name)) {
            return false;
        }

        ignoredSettings.add(name);
        return true;
    }

    @Override
    public void execute() {
        Logger logger = new AntLogger(this);
        validateAttributes();

        if (!ignoredSettings.isEmpty()) {
            logger.warn("The following 'cdbimport' settings are no longer supported in the build file and are ignored: "
                    + String.join(", ", ignoredSettings)
                    + ". Define them in the <dbImport> section of the DataMap in the Cayenne project file.");
        }

        List<Module> modules = new ArrayList<>(
                new ModuleLoader().load(CayenneToolsModuleProvider.class, DbImporterTask.class.getClassLoader()));
        modules.add(new DbSyncModule());
        modules.add(new ToolsModule(logger));
        modules.add(new DbImportModule());
        Injector injector = DIBootstrap.createInjector(modules);

        config.setLogger(logger);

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

    public void setNamingStrategy(String namingStrategy) {
        config.setNamingStrategy(namingStrategy);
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

    /**
     * An ignored element, with any attributes, text and nested elements.
     *
     * @since 6.0
     */
    public static class IgnoredElement implements DynamicConfigurator {

        @Override
        public void setDynamicAttribute(String name, String value) {
        }

        @Override
        public Object createDynamicElement(String name) {
            return new IgnoredElement();
        }

        public void addText(String text) {
        }
    }
}
