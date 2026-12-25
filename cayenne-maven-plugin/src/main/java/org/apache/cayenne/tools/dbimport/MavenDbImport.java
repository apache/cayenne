/*
 *    Licensed to the Apache Software Foundation (ASF) under one
 *    or more contributor license agreements.  See the NOTICE file
 *    distributed with this work for additional information
 *    regarding copyright ownership.  The ASF licenses this file
 *    to you under the Apache License, Version 2.0 (the
 *    "License"); you may not use this file except in compliance
 *    with the License.  You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing,
 *    software distributed under the License is distributed on an
 *    "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *    KIND, either express or implied.  See the License for the
 *    specific language governing permissions and limitations
 *    under the License.
 */
package org.apache.cayenne.tools.dbimport;

import java.util.ArrayList;
import java.util.List;

import org.apache.cayenne.dbsync.naming.DefaultObjectNameGenerator;
import org.apache.cayenne.project.dbimport.Catalog;
import org.apache.cayenne.project.dbimport.DbImport;

/**
 * Maven configuration of the {@code <dbimport>} section of the "cdbimport" goal. Converted to
 * {@link DbImport} for the import.
 *
 * @since 6.0
 */
public class MavenDbImport extends MavenSchemaContainer {

    private final List<MavenSchemaContainer> catalogs = new ArrayList<>();
    private final List<String> tableTypes = new ArrayList<>();
    private boolean skipRelationshipsLoading;
    private boolean skipPrimaryKeyLoading;
    private String defaultPackage;
    private boolean forceDataMapCatalog;
    private boolean forceDataMapSchema;
    private String meaningfulPkTables;
    private String namingStrategy = DefaultObjectNameGenerator.class.getName();
    private String stripFromTableNames = "";
    private boolean useJava7Types;

    public void addCatalog(MavenSchemaContainer catalog) {
        catalogs.add(catalog);
    }

    public void addTableType(String type) {
        tableTypes.add(type);
    }

    public void setTableTypes(List<String> tableTypes) {
        this.tableTypes.clear();
        this.tableTypes.addAll(tableTypes);
    }

    public void setSkipRelationshipsLoading(boolean skipRelationshipsLoading) {
        this.skipRelationshipsLoading = skipRelationshipsLoading;
    }

    public void setSkipPrimaryKeyLoading(boolean skipPrimaryKeyLoading) {
        this.skipPrimaryKeyLoading = skipPrimaryKeyLoading;
    }

    public void setDefaultPackage(String defaultPackage) {
        this.defaultPackage = defaultPackage;
    }

    public void setForceDataMapCatalog(boolean forceDataMapCatalog) {
        this.forceDataMapCatalog = forceDataMapCatalog;
    }

    public void setForceDataMapSchema(boolean forceDataMapSchema) {
        this.forceDataMapSchema = forceDataMapSchema;
    }

    public void setMeaningfulPkTables(String meaningfulPkTables) {
        this.meaningfulPkTables = meaningfulPkTables;
    }

    public String getNamingStrategy() {
        return namingStrategy;
    }

    public void setNamingStrategy(String namingStrategy) {
        this.namingStrategy = namingStrategy;
    }

    public void setStripFromTableNames(String stripFromTableNames) {
        this.stripFromTableNames = stripFromTableNames;
    }

    public void setUseJava7Types(boolean useJava7Types) {
        this.useJava7Types = useJava7Types;
    }

    public DbImport toDbImport() {
        DbImport dbImport = fill(new DbImport());
        catalogs.forEach(c -> dbImport.addCatalog(c.fill(new Catalog())));
        dbImport.setTableTypes(tableTypes);
        dbImport.setSkipRelationshipsLoading(skipRelationshipsLoading);
        dbImport.setSkipPrimaryKeyLoading(skipPrimaryKeyLoading);
        dbImport.setDefaultPackage(defaultPackage);
        dbImport.setForceDataMapCatalog(forceDataMapCatalog);
        dbImport.setForceDataMapSchema(forceDataMapSchema);
        dbImport.setMeaningfulPkTables(meaningfulPkTables);
        dbImport.setStripFromTableNames(stripFromTableNames);
        dbImport.setUseJava7Types(useJava7Types);
        return dbImport;
    }
}
