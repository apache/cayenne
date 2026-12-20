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

import java.util.List;
import java.util.Map;

/**
 * The catalogs, schemas, tables and procedures of a database, as the DB Import tab shows them. A database without
 * catalogs has a single catalog with a null name, and a catalog without schemas a single schema with a null name.
 * The columns of a schema are read separately, when it is first expanded.
 */
record DbMetadata(List<MetaCatalog> catalogs) {

    /**
     * Whether the database has catalogs, as opposed to the single unnamed catalog of a database without them.
     */
    boolean hasCatalogs() {
        return catalogs.stream().anyMatch(c -> c.name() != null);
    }

    record MetaCatalog(String name, List<MetaSchema> schemas) {
    }

    static final class MetaSchema {

        private final String catalog;
        private final String name;
        private final List<String> tables;
        private final List<String> procedures;

        // null until loaded
        private volatile Map<String, List<String>> columns;

        MetaSchema(String catalog, String name, List<String> tables, List<String> procedures) {
            this.catalog = catalog;
            this.name = name;
            this.tables = tables;
            this.procedures = procedures;
        }

        String catalog() {
            return catalog;
        }

        String name() {
            return name;
        }

        List<String> tables() {
            return tables;
        }

        List<String> procedures() {
            return procedures;
        }

        boolean columnsLoaded() {
            return columns != null;
        }

        /**
         * The columns of a table, in their order in the table, or an empty list if not loaded.
         */
        List<String> columns(String table) {
            Map<String, List<String>> columns = this.columns;
            return columns != null ? columns.getOrDefault(table, List.of()) : List.of();
        }

        void setColumns(Map<String, List<String>> columns) {
            this.columns = columns;
        }
    }
}
