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

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.sql.DataSource;

import org.apache.cayenne.db.IntrospectionHints;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbMetadata.MetaCatalog;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbMetadata.MetaSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads the DB metadata shown in the DB Import tab: catalogs, schemas, tables and procedures first, and the columns
 * of a schema on demand. System catalogs and schemas are skipped.
 */
class DbMetadataLoader {

    private static final Logger LOGGER = LoggerFactory.getLogger(DbMetadataLoader.class);

    private final DataSource dataSource;
    private final IntrospectionHints hints;

    DbMetadataLoader(DataSource dataSource, IntrospectionHints hints) {
        this.dataSource = dataSource;
        this.hints = hints;
    }

    DbMetadata load(String[] tableTypes) throws SQLException {
        LOGGER.info("Reading the catalogs, schemas, tables and procedures");
        long start = System.currentTimeMillis();

        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();

            List<MetaCatalog> catalogs = new ArrayList<>();
            for (String catalog : catalogNames(metaData)) {
                List<MetaSchema> schemas = new ArrayList<>();
                for (String schema : schemaNames(metaData, catalog)) {
                    schemas.add(new MetaSchema(
                            catalog,
                            schema,
                            tables(metaData, catalog, schema, tableTypes),
                            procedures(metaData, catalog, schema)));
                }
                catalogs.add(new MetaCatalog(catalog, schemas));
            }

            LOGGER.info("Read the catalogs, schemas, tables and procedures in {} ms",
                    System.currentTimeMillis() - start);
            return new DbMetadata(catalogs);
        }
    }

    /**
     * Reads the columns of all tables of a schema in one query, and stores them in the schema.
     */
    void loadColumns(MetaSchema schema) throws SQLException {
        LOGGER.info("Reading the columns of {}", schemaLabel(schema));
        long start = System.currentTimeMillis();

        Map<String, List<String>> columns = new LinkedHashMap<>();

        try (Connection connection = dataSource.getConnection();
             ResultSet rs = connection.getMetaData().getColumns(schema.catalog(), schema.name(), "%", "%")) {
            while (rs.next()) {

                // the schema is a pattern, where "_" matches any character, so check that it is this very schema
                if (schema.name() != null && !schema.name().equals(rs.getString("TABLE_SCHEM"))) {
                    continue;
                }

                columns.computeIfAbsent(rs.getString("TABLE_NAME"), t -> new ArrayList<>())
                        .add(rs.getString("COLUMN_NAME"));
            }
        }

        schema.setColumns(columns);
        LOGGER.info("Read the columns of {} in {} ms", schemaLabel(schema), System.currentTimeMillis() - start);
    }

    private static String schemaLabel(MetaSchema schema) {
        if (schema.catalog() == null) {
            return schema.name() != null ? "schema " + schema.name() : "the DB";
        }

        return schema.name() != null
                ? "schema " + schema.catalog() + "." + schema.name()
                : "catalog " + schema.catalog();
    }

    // a list with a null name, if the DB has no catalogs, or doesn't support reading across them
    private List<String> catalogNames(DatabaseMetaData metaData) throws SQLException {
        List<String> names = new ArrayList<>();

        if (hints.supportsCrossCatalogAccess()) {
            List<String> systemCatalogs = hints.systemCatalogs();
            try (ResultSet rs = metaData.getCatalogs()) {
                while (rs.next()) {
                    String name = rs.getString("TABLE_CAT");
                    if (!systemCatalogs.contains(name)) {
                        names.add(name);
                    }
                }
            }
        }

        if (names.isEmpty()) {
            names.add(null);
        }
        return names;
    }

    // a list with a null name, if the DB has no schemas
    private List<String> schemaNames(DatabaseMetaData metaData, String catalog) throws SQLException {
        List<String> names = new ArrayList<>();

        if (metaData.supportsSchemasInTableDefinitions()) {
            List<String> systemSchemas = hints.systemSchemas();
            try (ResultSet rs = metaData.getSchemas(catalog, null)) {
                while (rs.next()) {
                    String name = rs.getString("TABLE_SCHEM");
                    if (!systemSchemas.contains(name)) {
                        names.add(name);
                    }
                }
            }
        }

        if (names.isEmpty()) {
            names.add(null);
        }
        return names;
    }

    private static List<String> tables(DatabaseMetaData metaData, String catalog, String schema, String[] types)
            throws SQLException {
        List<String> names = new ArrayList<>();
        try (ResultSet rs = metaData.getTables(catalog, schema, "%", types)) {
            while (rs.next()) {
                if (schema == null || Objects.equals(schema, rs.getString("TABLE_SCHEM"))) {
                    names.add(rs.getString("TABLE_NAME"));
                }
            }
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    private static List<String> procedures(DatabaseMetaData metaData, String catalog, String schema)
            throws SQLException {
        List<String> names = new ArrayList<>();
        try (ResultSet rs = metaData.getProcedures(catalog, schema, "%")) {
            while (rs.next()) {
                if (schema == null || Objects.equals(schema, rs.getString("PROCEDURE_SCHEM"))) {
                    names.add(rs.getString("PROCEDURE_NAME"));
                }
            }
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }
}
