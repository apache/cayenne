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

import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.di.Injector;
import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.Task;
import org.apache.tools.ant.types.Path;
import org.apache.tools.ant.types.Reference;

import javax.sql.DataSource;
import java.io.File;

/**
 * Base task for all Cayenne ant tasks, providing support for common configuration items.
 *
 * @since 1.2
 */
public abstract class CayenneTask extends Task {
    protected Path classpath;

    protected String dialect;
    protected File cayenneProject;
    protected String dataMap;
    protected String driver;
    protected String url;
    protected String userName;
    protected String password;

    /**
     * Sets the classpath used by the task.
     *
     * @param path The classpath to set.
     */
    public void setClasspath(Path path) {
        createClasspath().append(path);
    }

    /**
     * Sets the classpath reference used by the task.
     *
     * @param reference The classpath reference to set.
     */
    public void setClasspathRef(Reference reference) {
        createClasspath().setRefid(reference);
    }

    /**
     * Convenience method for creating a classpath instance to be used for the task.
     */
    private Path createClasspath() {
        if (null == classpath) {
            classpath = new Path(getProject());
        }

        return classpath.createPath();
    }

    /**
     * Sets the Cayenne project file ({@code cayenne-*.xml}) with the DataMap to use.
     *
     * @since 6.0
     */
    public void setCayenneProject(File cayenneProject) {
        this.cayenneProject = cayenneProject;
    }

    /**
     * Sets the name of the DataMap of the project to use. Optional, if the project has a single DataMap.
     *
     * @since 6.0
     */
    public void setDataMap(String dataMap) {
        this.dataMap = dataMap;
    }

    // fails on the "adapter" attribute of the build files written before 6.0
    static BuildException renamedAdapterAttribute() {
        return new BuildException("'adapter' attribute is no longer supported since 6.0. Use 'dialect' with the "
                + "dialect name of the database (e.g. 'postgres') instead.");
    }

    /**
     * Not supported since 6.0, as the DataMaps are stored in the project file. Use "cayenneProject" and "dataMap".
     *
     * @deprecated since 6.0
     */
    @Deprecated(since = "6.0")
    public void setMap(File map) {
        throw removedAttribute("map", "'cayenneProject' and 'dataMap'");
    }

    // fails on the attributes of the build files written for the projects with separate DataMap files
    static BuildException removedAttribute(String name, String replacement) {
        return new BuildException("'" + name + "' attribute is no longer supported, as the DataMaps are stored in "
                + "the Cayenne project file since 6.0. Use " + replacement + " instead.");
    }

    /**
     * Sets the SQL dialect name of the database, e.g. "postgres" or "mysql". Optional. When it is not set, Cayenne
     * detects the DB type and picks the dialect accordingly.
     *
     * @since 6.0
     */
    public void setDialect(String dialect) {
        this.dialect = dialect;
    }

    /**
     * Not supported since 6.0, replaced with "dialect".
     *
     * @deprecated since 6.0
     */
    @Deprecated(since = "6.0")
    public void setAdapter(String adapter) {
        throw renamedAdapterAttribute();
    }

    /**
     * Sets the JDBC driver used to connect to the database server.
     */
    public void setDriver(String driver) {
        this.driver = driver;
    }

    /**
     * Sets the JDBC URL used to connect to the database server.
     */
    public void setUrl(String url) {
        this.url = url;
    }

    /**
     * Sets the username used to connect to the database server.
     */
    public void setUserName(String username) {
        this.userName = username;
    }

    /**
     * Sets the password used to connect to the database server.
     */
    public void setPassword(String password) {
        this.password = password;
    }

    protected Database getDatabase(Injector injector, DataSource dataSource) {

        return injector.getInstance(DatabaseFactories.class).database(dialect, null, dataSource, null);
    }
}
