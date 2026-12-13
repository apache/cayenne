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

package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport;

import javax.swing.tree.TreePath;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.IntrospectionHints;
import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.modeler.dbconnector.DBConnectorFactory;
import org.apache.cayenne.modeler.pref.dbconnector.DBConnector;
import org.apache.cayenne.modeler.service.classloader.ModelerClassLoader;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.tree.DbImportTreeNode;
import org.apache.cayenne.project.dbimport.Catalog;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.project.dbimport.FilterContainer;
import org.apache.cayenne.project.dbimport.IncludeColumn;
import org.apache.cayenne.project.dbimport.IncludeProcedure;
import org.apache.cayenne.project.dbimport.IncludeTable;
import org.apache.cayenne.project.dbimport.PatternParam;
import org.apache.cayenne.project.dbimport.Schema;
import org.apache.cayenne.project.dbimport.SchemaContainer;

public class DatabaseSchemaLoader {

    private static final String INCLUDE_ALL_PATTERN = "%";

    private final DbImport dbImportFromDatabase;
    private final DatabaseFactories databaseFactories;

    public DatabaseSchemaLoader(DatabaseFactories databaseFactories) {
        this.databaseFactories = databaseFactories;
        this.dbImportFromDatabase = new DbImport();
    }

    public DbImport load(DBConnector connectionInfo,
                                   ModelerClassLoader loadingService) throws Exception {
        Database database = new DBConnectorFactory(loadingService).makeDatabase(connectionInfo, databaseFactories);
        try (Connection connection = new DBConnectorFactory(loadingService).makeDataSource(connectionInfo).getConnection()) {
            processCatalogs(connection, database.getIntrospectionHints());
        }

        if (dbImportFromDatabase.getSchemas().isEmpty() && dbImportFromDatabase.getCatalogs().isEmpty()) {
            loadTables(connectionInfo, loadingService, null, null);
        }

        sort();
        return dbImportFromDatabase;
    }

    private void sort() {
        dbImportFromDatabase.getCatalogs().forEach(catalog -> {
            catalog.getSchemas().forEach(this::sort);
            sort(catalog);
        });
        sort(dbImportFromDatabase);
    }

    private void sort(FilterContainer filterContainer) {
        Comparator<PatternParam> comparator = Comparator.comparing(PatternParam::getPattern);
        filterContainer.getIncludeTables().sort(comparator);
        filterContainer.getIncludeTables().forEach(table -> table.getIncludeColumns().sort(comparator));
        filterContainer.getIncludeProcedures().sort(comparator);
    }

    private void processCatalogs(Connection connection, IntrospectionHints hints) throws SQLException {
        try (ResultSet rsCatalog = connection.getMetaData().getCatalogs()) {
            boolean hasCatalogs = false;
            List<String> systemCatalogs = hints.systemCatalogs();
            boolean crossCatalogAccess = hints.supportsCrossCatalogAccess();
            while (rsCatalog.next() && crossCatalogAccess) {
                hasCatalogs = true;
                String catalog = rsCatalog.getString("TABLE_CAT");
                if (!systemCatalogs.contains(catalog)) {
                    processSchemas(connection, catalog, hints);
                }
            }
            if (!hasCatalogs) {
                processSchemas(connection, null, hints);
            }
        }
    }

    private void processSchemas(Connection connection,
                                String catalog,
                                IntrospectionHints hints) throws SQLException {
        DatabaseMetaData metaData = connection.getMetaData();
        boolean hasSchemas = false;
        if (metaData.supportsSchemasInTableDefinitions()) {
            try (ResultSet rsSchema = metaData.getSchemas(catalog, null)) {
                List<String> systemSchemas = hints.systemSchemas();
                while (rsSchema.next()) {
                    hasSchemas = true;
                    String schema = rsSchema.getString("TABLE_SCHEM");
                    if (!systemSchemas.contains(schema)) {
                        packFilterContainer(catalog, schema);
                    }
                }
            }
        }

        if (catalog != null && !hasSchemas) {
            packFilterContainer(catalog, null);
        }
    }

    public DbImport loadTables(DBConnector connectionInfo,
                                         ModelerClassLoader loadingService,
                                         TreePath path,
                                         String[] tableTypesFromConfig) throws Exception {
        int pathIndex = 1;
        String catalogName = null, schemaName = null;
        Database database = new DBConnectorFactory(loadingService).makeDatabase(connectionInfo, databaseFactories);

        Object userObject = getUserObjectOrNull(path, pathIndex);
        if (userObject != null) {
            if (userObject instanceof Catalog) {
                Catalog catalog = (Catalog) userObject;
                catalogName = catalog.getName();
                if (!catalog.getSchemas().isEmpty()) {
                    userObject = getUserObjectOrNull(path, ++pathIndex);
                    if (userObject instanceof Schema) {
                        schemaName = ((Schema) userObject).getName();
                    }
                }
            } else if (userObject instanceof Schema) {
                schemaName = ((Schema) userObject).getName();
            }
        }

        try (Connection connection = new DBConnectorFactory(loadingService).makeDataSource(connectionInfo).getConnection()) {
            String[] types = tableTypesFromConfig != null && tableTypesFromConfig.length != 0 ?
                    tableTypesFromConfig :
                    new String[]{"TABLE", "VIEW", "SYSTEM TABLE",
                            "GLOBAL TEMPORARY", "LOCAL TEMPORARY", "ALIAS", "SYNONYM"};
            try (ResultSet resultSet = connection.getMetaData()
                    .getTables(catalogName, schemaName, INCLUDE_ALL_PATTERN, types)) {
                boolean hasTables = false;
                boolean crossCatalogAccess = database.getIntrospectionHints().supportsCrossCatalogAccess();
                while (resultSet.next()) {
                    hasTables = true;
                    String table = resultSet.getString("TABLE_NAME");
                    String schema = resultSet.getString("TABLE_SCHEM");
                    String catalog = resultSet.getString("TABLE_CAT");
                    String realCatalogName = catalog == null || !crossCatalogAccess ? catalogName : catalog;
                    packTable(table, realCatalogName, schema, null);
                }
                if (!hasTables && (catalogName != null || schemaName != null)) {
                    packFilterContainer(catalogName, schemaName);
                }
                packProcedures(connection);
            }
        }
        return dbImportFromDatabase;
    }

    public DbImport loadColumns(DBConnector connectionInfo,
                                          ModelerClassLoader loadingService,
                                          TreePath path) throws SQLException {
        int pathIndex = 1;
        String catalogName = null, schemaName = null;

        Object userObject = getUserObjectOrNull(path, pathIndex);
        if (userObject instanceof Catalog) {
            catalogName = ((Catalog) userObject).getName();
            userObject = getUserObjectOrNull(path, ++pathIndex);
        }
        if (userObject instanceof Schema) {
            schemaName = ((Schema) userObject).getName();
            userObject = getUserObjectOrNull(path, ++pathIndex);
        }

        String tableName = processTable(userObject);
        try (Connection connection = new DBConnectorFactory(loadingService).makeDataSource(connectionInfo).getConnection()) {
            try (ResultSet rs = connection.getMetaData().getColumns(catalogName, schemaName, tableName, null)) {
                while (rs.next()) {
                    String column = rs.getString("COLUMN_NAME");
                    packTable(tableName, catalogName, schemaName, column);
                }
            }
        }
        sort();
        return dbImportFromDatabase;
    }

    private FilterContainer packFilterContainer(String catalogName, String schemaName) {
        SchemaContainer parentCatalog;
        if (catalogName == null) {
            parentCatalog = dbImportFromDatabase;
        } else {
            parentCatalog = getCatalogByName(dbImportFromDatabase.getCatalogs(), catalogName);
            if (parentCatalog == null) {
                parentCatalog = new Catalog();
                parentCatalog.setName(catalogName);
                dbImportFromDatabase.addCatalog((Catalog) parentCatalog);
            }
        }

        Schema parentSchema = null;
        if (schemaName != null) {
            parentSchema = getSchemaByName(parentCatalog.getSchemas(), schemaName);
            if (parentSchema == null) {
                parentSchema = new Schema();
                parentSchema.setName(schemaName);
                parentCatalog.addSchema(parentSchema);
            }
        }

        return parentSchema == null ? parentCatalog : parentSchema;
    }

    private Object getUserObjectOrNull(TreePath path, int pathIndex) {
        if (path == null) {
            return null;
        }
        return ((DbImportTreeNode) path.getPathComponent(pathIndex)).getUserObject();
    }

    private String processTable(Object userObject) {
        if (userObject instanceof IncludeTable) {
            return ((IncludeTable) userObject).getPattern();
        }
        return null;
    }

    private void packProcedures(Connection connection) throws SQLException {
        Collection<Catalog> catalogs = dbImportFromDatabase.getCatalogs();
        for (Catalog catalog : catalogs) {
            Collection<Schema> schemas = catalog.getSchemas();
            if (!schemas.isEmpty()) {
                for (Schema schema : schemas) {
                    ResultSet procResultSet = getProcedures(connection, catalog.getName(), schema.getName());
                    packProcedures(procResultSet, schema);
                }
            } else {
                ResultSet procResultSet = getProcedures(connection, catalog.getName(), null);
                packProcedures(procResultSet, catalog);
            }
        }

        Collection<Schema> schemas = dbImportFromDatabase.getSchemas();
        for (Schema schema : schemas) {
            ResultSet procResultSet = getProcedures(connection, null, schema.getName());
            packProcedures(procResultSet, schema);
        }
    }

    private ResultSet getProcedures(Connection connection, String catalog, String schema) throws SQLException {
        return connection.getMetaData().getProcedures(catalog, schema, "%");
    }

    private void packProcedures(ResultSet resultSet, FilterContainer filterContainer) throws SQLException {
        while (resultSet.next()) {
            IncludeProcedure includeProcedure =
                    new IncludeProcedure(resultSet.getString("PROCEDURE_NAME"));
            if (!filterContainer.getIncludeProcedures().contains(includeProcedure)) {
                filterContainer.addIncludeProcedure(includeProcedure);
            }
        }
    }

    private void packTable(String tableName, String catalogName, String schemaName, String columnName) {
        IncludeTable table = new IncludeTable();
        table.setPattern(tableName);

        if (catalogName == null && schemaName == null) {
            if (!dbImportFromDatabase.getIncludeTables().contains(table)) {
                dbImportFromDatabase.addIncludeTable(table);
            }
            addColumn(null, table, columnName);
            return;
        }

        FilterContainer filterContainer = packFilterContainer(catalogName, schemaName);
        addTable(filterContainer, table);
        addColumn(filterContainer, table, columnName);
    }

    private void addTable(FilterContainer parentFilter, IncludeTable table) {
        if (!parentFilter.getIncludeTables().contains(table)) {
            parentFilter.addIncludeTable(table);
        }
    }

    private void addColumn(FilterContainer filterContainer, IncludeTable table, String columnName) {
        if (columnName == null) {
            return;
        }

        filterContainer = filterContainer == null ? dbImportFromDatabase : filterContainer;
        IncludeTable foundTable = getTableByName(filterContainer.getIncludeTables(), table.getPattern());
        table = foundTable != null ? foundTable : table;
        IncludeColumn includeColumn = new IncludeColumn(columnName);
        table.addIncludeColumn(includeColumn);
    }

    private Catalog getCatalogByName(Collection<Catalog> catalogs, String catalogName) {
        return catalogs.stream()
                .filter(catalog -> catalog.getName().equals(catalogName))
                .findAny()
                .orElse(null);
    }

    private IncludeTable getTableByName(Collection<IncludeTable> tables, String catalogName) {
        return tables.stream()
                .filter(table -> table.getPattern().equals(catalogName))
                .findAny()
                .orElse(null);
    }

    private Schema getSchemaByName(Collection<Schema> schemas, String schemaName) {
        return schemas.stream()
                .filter(schema -> schema.getName().equals(schemaName))
                .findAny()
                .orElse(null);
    }
}
