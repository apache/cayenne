/*
 * Licensed to the Apache Software Foundation (ASF) under one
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
package org.apache.cayenne.dbsync.reverse.filters;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.IntrospectionHints;
import org.apache.cayenne.project.dbimport.Catalog;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.project.dbimport.ExcludeColumn;
import org.apache.cayenne.project.dbimport.ExcludeProcedure;
import org.apache.cayenne.project.dbimport.ExcludeRelationship;
import org.apache.cayenne.project.dbimport.ExcludeTable;
import org.apache.cayenne.project.dbimport.FilterContainer;
import org.apache.cayenne.project.dbimport.IncludeColumn;
import org.apache.cayenne.project.dbimport.IncludeProcedure;
import org.apache.cayenne.project.dbimport.IncludeTable;
import org.apache.cayenne.project.dbimport.PatternParam;
import org.apache.cayenne.project.dbimport.Schema;

/**
 * @since 4.0
 */
public final class FiltersConfigBuilder {

    private final DbImport engineering;
    private DataSource dataSource;
    private Database database;

    public FiltersConfigBuilder(DbImport engineering) {
        this.engineering = engineering;
    }

    public FiltersConfigBuilder dataSource(DataSource dataSource) {
        this.dataSource = dataSource;
        return this;
    }

    public FiltersConfigBuilder database(Database database) {
        this.database = database;
        return this;
    }

    /**
     * Builds the filters from the DbImport config. The config itself is not changed.
     */
    public FiltersConfig build() throws SQLException {

        // flatten a copy, so that the caller's config stays as it is, and remember where each rule of the copy came
        // from in the caller's config
        Origins origins = new Origins(engineering);
        DbImport flat = origins.copy();

        if(dataSource != null && database != null && isEmptyConfig(flat)) {
            preBuildFilters(flat, dataSource, database);
        }

        flatten(flat);

        return new FiltersConfig(transformCatalogs(flat.getCatalogs(), origins), origins.rules, origins.listedFilters);
    }

    private static boolean isEmptyConfig(DbImport engineering) {
        return engineering.getCatalogs().isEmpty() && engineering.getSchemas().isEmpty();
    }

    private static void preBuildFilters(DbImport engineering, DataSource dataSource, Database database)
            throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData databaseMetaData = connection.getMetaData();
            processCatalogs(engineering, databaseMetaData, database);
        }
    }

    private static void processCatalogs(DbImport engineering, DatabaseMetaData databaseMetaData, Database database)
            throws SQLException {
        try (ResultSet catalogRs = databaseMetaData.getCatalogs()) {
            IntrospectionHints hints = database.getIntrospectionHints();
            List<String> systemCatalogs = hints.systemCatalogs();
            List<String> systemSchemas = hints.systemSchemas();
            boolean hasCatalogs = false;
            while(catalogRs.next()) {
                hasCatalogs = true;
                String catalogName = catalogRs.getString("TABLE_CAT");
                if(!systemCatalogs.contains(catalogName)) {
                    Catalog catalog = new Catalog(catalogName);
                    List<Schema> schemas = processSchemas(databaseMetaData, catalogName, systemSchemas);
                    catalog.getSchemas().addAll(schemas);
                    engineering.addCatalog(catalog);
                }
            }
            if(!hasCatalogs) {
                List<Schema> schemas = processSchemas(databaseMetaData, null, systemSchemas);
                engineering.getSchemas().addAll(schemas);
            }
        }
    }

    private static List<Schema> processSchemas(DatabaseMetaData databaseMetaData,
                                        String catalogName,
                                        List<String> systemSchemas) throws SQLException {

        if(!databaseMetaData.supportsSchemasInTableDefinitions()) {
            return Collections.emptyList();
        }

        List<Schema> schemas = new ArrayList<>();
        try(ResultSet schemaRs = databaseMetaData.getSchemas(catalogName, null)) {
            while(schemaRs.next()) {
                String schemaName = schemaRs.getString("TABLE_SCHEM");
                if(!systemSchemas.contains(schemaName)) {
                    Schema schema = new Schema(schemaName);
                    schemas.add(schema);
                }
            }
        }
        return schemas;
    }

    private static CatalogFilter[] transformCatalogs(Collection<Catalog> catalogs, Origins origins) {
        CatalogFilter[] catalogFilters = new CatalogFilter[catalogs.size()];
        int i = 0;
        for (Catalog catalog : catalogs) {
            catalogFilters[i] = new CatalogFilter(catalog.getName(), transformSchemas(catalog.getSchemas(), origins));
            origins.listedFilter(catalog, catalogFilters[i]);
            i++;
        }

        return catalogFilters;
    }

    private static SchemaFilter[] transformSchemas(Collection<Schema> schemas, Origins origins) {
        SchemaFilter[] schemaFilters = new SchemaFilter[schemas.size()];
        int i = 0;
        for (Schema schema : schemas) {
            schemaFilters[i] = new SchemaFilter(schema.getName(),
                    new TableFilter(transformIncludeTable(schema.getIncludeTables(), origins),
                            transformExcludeTable(schema.getExcludeTables(), origins)),
                    transform(schema.getIncludeProcedures(), schema.getExcludeProcedures(), origins));
            origins.listedFilter(schema, schemaFilters[i]);
            i++;
        }

        return schemaFilters;
    }

    private static List<Pattern> transformExcludeTable(Collection<ExcludeTable> excludeTables, Origins origins) {
        List<Pattern> res =  new ArrayList<>();
        for (ExcludeTable exclude : excludeTables) {
            res.add(origins.compile(exclude));
        }
        return res;
    }

    private static List<IncludeTableFilter> transformIncludeTable(Collection<IncludeTable> includeTables,
                                                                  Origins origins) {
        List<IncludeTableFilter> includeTableFilters = new ArrayList<>();
        for (IncludeTable includeTable : includeTables) {
            IncludeTableFilter filter = new IncludeTableFilter(includeTable.getPattern()
                    , transform(includeTable.getIncludeColumns(), includeTable.getExcludeColumns(), origins)
                    , transform(Collections.emptyList(), includeTable.getExcludeRelationship(), origins)
            );
            origins.includeTablePattern(includeTable, filter.pattern);
            includeTableFilters.add(filter);
        }

        return includeTableFilters;
    }

    private static PatternFilter transform(Collection<? extends PatternParam> include,
                                           Collection<? extends PatternParam> exclude,
                                           Origins origins) {
        PatternFilter filter = new PatternFilter();

        for (PatternParam patternParam : include) {
            filter.include(origins.compile(patternParam));
        }

        for (PatternParam patternParam : exclude) {
            filter.exclude(origins.compile(patternParam));
        }

        return filter;
    }

    /**
     * Goal of this method transform DbImport config into more regular form
     * From
     * <pre>
     *      DbImport
     *          Catalog
     *              Schema
     *                  IncludeTable
     *                      IncludeColumn
     *                      ExcludeColumn
     *                  ExcludeTable
     *                  IncludeProcedures
     *                  ExcludeProcedures
     *                  IncludeColumn
     *                  ExcludeColumn
     *              IncludeTable
     *                  IncludeColumn
     *                  ExcludeColumn
     *              ExcludeTable
     *              IncludeProcedures
     *              ExcludeProcedures
     *              IncludeColumn
     *              ExcludeColumn
     *          Schema
     *              IncludeTable
     *                  IncludeColumn
     *                  ExcludeColumn
     *              ExcludeTable
     *              IncludeProcedures
     *              ExcludeProcedures
     *              IncludeColumn
     *              ExcludeColumn
     *          IncludeTable
     *              IncludeColumn
     *              ExcludeColumn
     *          ExcludeTable
     *          IncludeProcedures
     *          ExcludeProcedures
     *          IncludeColumn
     *          ExcludeColumn
     * </pre>
     * Into
     * <pre>
     *  DbImport
     *          Catalog
     *              Schema
     *                  IncludeTable
     *                      IncludeColumn
     *                      ExcludeColumn
     *                  ExcludeTable
     *                  IncludeProcedures
     *                  ExcludeProcedures
     * </pre>
     */
    static void flatten(DbImport engineering) {
        addEmptyElements(engineering);

        compactColumnFilters(engineering);
        compactRelationshipFilters(engineering);
        compactTableFilter(engineering);
        compactProcedureFilter(engineering);
        compactSchemas(engineering);

        clearGlobalFilters(engineering);
    }

    private static void compactSchemas(DbImport engineering) {
        for (Catalog catalog : engineering.getCatalogs()) {
            catalog.getSchemas().addAll(engineering.getSchemas());
        }
    }

    private static void compactProcedureFilter(DbImport engineering) {
        Collection<IncludeProcedure> engIncludeProcedures = engineering.getIncludeProcedures();
        Collection<ExcludeProcedure> engExcludeProcedures = engineering.getExcludeProcedures();

        for (Catalog catalog : engineering.getCatalogs()) {
            Collection<IncludeProcedure> catalogIncludeProcedures = catalog.getIncludeProcedures();
            Collection<ExcludeProcedure> catalogExcludeProcedures = catalog.getExcludeProcedures();

            for (Schema schema : catalog.getSchemas()) {
                schema.getIncludeProcedures().addAll(engIncludeProcedures);
                schema.getIncludeProcedures().addAll(catalogIncludeProcedures);

                schema.getExcludeProcedures().addAll(engExcludeProcedures);
                schema.getExcludeProcedures().addAll(catalogExcludeProcedures);
            }
        }

        for (Schema schema : engineering.getSchemas()) {
            schema.getIncludeProcedures().addAll(engIncludeProcedures);
            schema.getExcludeProcedures().addAll(engExcludeProcedures);
        }
    }

    private static void compactTableFilter(DbImport engineering) {
        Collection<IncludeTable> engIncludeTables = engineering.getIncludeTables();
        Collection<ExcludeTable> engExcludeTables = engineering.getExcludeTables();

        for (Catalog catalog : engineering.getCatalogs()) {
            Collection<IncludeTable> catalogIncludeTables = catalog.getIncludeTables();
            Collection<ExcludeTable> catalogExcludeTables = catalog.getExcludeTables();

            for (Schema schema : catalog.getSchemas()) {
                schema.getIncludeTables().addAll(engIncludeTables);
                schema.getIncludeTables().addAll(catalogIncludeTables);

                schema.getExcludeTables().addAll(engExcludeTables);
                schema.getExcludeTables().addAll(catalogExcludeTables);
            }
        }

        for (Schema schema : engineering.getSchemas()) {
            schema.getIncludeTables().addAll(engIncludeTables);
            schema.getExcludeTables().addAll(engExcludeTables);
        }
    }

    // TODO: CAY-2391 relationship excludes match generated relationship names. A limited, temporary feature,
    // only available in the Maven, Gradle and Ant configs, waiting for a better solution
    private static void compactRelationshipFilters(DbImport engineering) {
        Collection<ExcludeRelationship> engExcludeRelationship = engineering.getExcludeRelationship();

        for(Catalog catalog : engineering.getCatalogs()){
            Collection<ExcludeRelationship> catalogExcludeRelationship = catalog.getExcludeRelationship();

            for(Schema schema : catalog.getSchemas()){
                Collection<ExcludeRelationship> schemaExcludeRelationship = schema.getExcludeRelationship();

                for(IncludeTable includeTable : schema.getIncludeTables()) {
                    includeTable.getExcludeRelationship().addAll(engExcludeRelationship);
                    includeTable.getExcludeRelationship().addAll(catalogExcludeRelationship);
                    includeTable.getExcludeRelationship().addAll(schemaExcludeRelationship);
                }
            }

            for(IncludeTable includeTable : catalog.getIncludeTables()) {
                includeTable.getExcludeRelationship().addAll(engExcludeRelationship);
                includeTable.getExcludeRelationship().addAll(catalogExcludeRelationship);
            }
        }

        for (Schema schema : engineering.getSchemas()) {
            Collection<ExcludeRelationship> schemaExcludeRelationship = schema.getExcludeRelationship();

            for (IncludeTable includeTable : schema.getIncludeTables()) {
                includeTable.getExcludeRelationship().addAll(engExcludeRelationship);
                includeTable.getExcludeRelationship().addAll(schemaExcludeRelationship);
            }
        }

        for (IncludeTable includeTable : engineering.getIncludeTables()) {
            includeTable.getExcludeRelationship().addAll(engExcludeRelationship);
        }
    }

    private static void compactColumnFilters(DbImport engineering) {
        Collection<IncludeColumn> engIncludeColumns = engineering.getIncludeColumns();
        Collection<ExcludeColumn> engExcludeColumns = engineering.getExcludeColumns();

        for (Catalog catalog : engineering.getCatalogs()) {
            Collection<IncludeColumn> catalogIncludeColumns = catalog.getIncludeColumns();
            Collection<ExcludeColumn> catalogExcludeColumns = catalog.getExcludeColumns();

            for (Schema schema : catalog.getSchemas()) {
                Collection<IncludeColumn> schemaIncludeColumns = schema.getIncludeColumns();
                Collection<ExcludeColumn> schemaExcludeColumns = schema.getExcludeColumns();

                for (IncludeTable includeTable : schema.getIncludeTables()) {
                    includeTable.getIncludeColumns().addAll(engIncludeColumns);
                    includeTable.getIncludeColumns().addAll(catalogIncludeColumns);
                    includeTable.getIncludeColumns().addAll(schemaIncludeColumns);

                    includeTable.getExcludeColumns().addAll(engExcludeColumns);
                    includeTable.getExcludeColumns().addAll(catalogExcludeColumns);
                    includeTable.getExcludeColumns().addAll(schemaExcludeColumns);
                }
            }

            for (IncludeTable includeTable : catalog.getIncludeTables()) {
                includeTable.getIncludeColumns().addAll(engIncludeColumns);
                includeTable.getIncludeColumns().addAll(catalogIncludeColumns);

                includeTable.getExcludeColumns().addAll(engExcludeColumns);
                includeTable.getExcludeColumns().addAll(catalogExcludeColumns);
            }
        }

        for (Schema schema : engineering.getSchemas()) {
            Collection<IncludeColumn> schemaIncludeColumns = schema.getIncludeColumns();
            Collection<ExcludeColumn> schemaExcludeColumns = schema.getExcludeColumns();

            for (IncludeTable includeTable : schema.getIncludeTables()) {
                includeTable.getIncludeColumns().addAll(engIncludeColumns);
                includeTable.getIncludeColumns().addAll(schemaIncludeColumns);

                includeTable.getExcludeColumns().addAll(engExcludeColumns);
                includeTable.getExcludeColumns().addAll(schemaExcludeColumns);
            }
        }

        for (IncludeTable includeTable : engineering.getIncludeTables()) {
            includeTable.getIncludeColumns().addAll(engIncludeColumns);
            includeTable.getExcludeColumns().addAll(engExcludeColumns);
        }
    }

    private static void clearGlobalFilters(DbImport engineering) {
        for(Catalog catalog : engineering.getCatalogs()) {
            catalog.clearIncludeTables();
            catalog.clearExcludeTables();
            catalog.clearIncludeProcedures();
            catalog.clearExcludeProcedures();
            catalog.clearIncludeColumns();
            catalog.clearExcludeColumns();
            catalog.clearExcludeRelationships();

            for (Schema schema : catalog.getSchemas()) {
                schema.clearIncludeColumns();
                schema.clearExcludeColumns();
                schema.clearExcludeRelationships();
            }
        }

        engineering.clearIncludeTables();
        engineering.clearExcludeTables();
        engineering.clearIncludeProcedures();
        engineering.clearExcludeProcedures();
        engineering.clearIncludeColumns();
        engineering.clearExcludeColumns();
        engineering.clearExcludeRelationships();

        engineering.getSchemas().clear();
    }

    private static void addEmptyElements(DbImport engineering) {
        if (engineering.getCatalogs().isEmpty()) {
            engineering.addCatalog(new Catalog());
        }

        for (Catalog catalog : engineering.getCatalogs()) {
            if (catalog.getSchemas().isEmpty() && engineering.getSchemas().isEmpty()) {
                catalog.addSchema(new Schema());
            }

            for (Schema schema : catalog.getSchemas()) {
                if (hasCatalogEmptyInclude(engineering, catalog, schema)) {
                    schema.addIncludeTable(new IncludeTable());
                }
            }
        }

        for (Schema schema : engineering.getSchemas()) {
            if (hasSchemaEmptyInclude(engineering, schema)) {
                schema.addIncludeTable(new IncludeTable());
            }
        }
    }

    private static boolean hasCatalogEmptyInclude(DbImport engineering, Catalog catalog, Schema schema) {
        return catalog.getIncludeTables().isEmpty() &&
                catalog.getIncludeProcedures().isEmpty() &&
                hasSchemaEmptyInclude(engineering, schema);
    }

    private static boolean hasSchemaEmptyInclude(DbImport engineering, Schema schema) {
           return schema.getIncludeTables().isEmpty() && engineering.getIncludeTables().isEmpty() &&
                   schema.getIncludeProcedures().isEmpty() && engineering.getIncludeProcedures().isEmpty();
    }

    // Copies the config for flattening and keeps track of where the rules of the copy came from. Flattening changes
    // the containers and the include-table rules, so they are copied. It doesn't change the other rules, so the copy
    // shares them with the original.
    private static class Origins {

        private final DbImport original;

        // where each rule of the original config was written, and the include-table rule it is nested in
        private final Map<PatternParam, FilterContainer> containers = new IdentityHashMap<>();
        private final Map<PatternParam, IncludeTable> parents = new IdentityHashMap<>();

        // the include-table rules of the original by their copies
        private final Map<IncludeTable, IncludeTable> includeTables = new IdentityHashMap<>();

        // copies of the catalogs and schemas of the original
        private final Set<FilterContainer> copiedContainers = Collections.newSetFromMap(new IdentityHashMap<>());

        private final Map<PatternParam, FilterRule> filterRules = new IdentityHashMap<>();

        // the results, passed to FiltersConfig
        final Map<Pattern, FilterRule> rules = new IdentityHashMap<>();
        final Set<Object> listedFilters = Collections.newSetFromMap(new IdentityHashMap<>());

        Origins(DbImport original) {
            this.original = original;

            recordContainer(original);
            for (Catalog catalog : original.getCatalogs()) {
                recordContainer(catalog);
                for (Schema schema : catalog.getSchemas()) {
                    recordContainer(schema);
                }
            }
            for (Schema schema : original.getSchemas()) {
                recordContainer(schema);
            }
        }

        private void recordContainer(FilterContainer container) {
            for (IncludeTable includeTable : container.getIncludeTables()) {
                containers.put(includeTable, container);
                recordNested(includeTable, container, includeTable.getIncludeColumns());
                recordNested(includeTable, container, includeTable.getExcludeColumns());
                recordNested(includeTable, container, includeTable.getExcludeRelationship());
            }

            recordRules(container, container.getExcludeTables());
            recordRules(container, container.getIncludeColumns());
            recordRules(container, container.getExcludeColumns());
            recordRules(container, container.getIncludeProcedures());
            recordRules(container, container.getExcludeProcedures());
            recordRules(container, container.getExcludeRelationship());
        }

        private void recordRules(FilterContainer container, Collection<? extends PatternParam> rules) {
            for (PatternParam rule : rules) {
                containers.put(rule, container);
            }
        }

        private void recordNested(IncludeTable parent, FilterContainer container,
                                  Collection<? extends PatternParam> rules) {
            for (PatternParam rule : rules) {
                containers.put(rule, container);
                parents.put(rule, parent);
            }
        }

        DbImport copy() {
            DbImport copy = copyRules(original, new DbImport());

            for (Catalog catalog : original.getCatalogs()) {
                Catalog catalogCopy = copyRules(catalog, new Catalog());
                for (Schema schema : catalog.getSchemas()) {
                    catalogCopy.addSchema(copyRules(schema, new Schema()));
                }
                copy.addCatalog(catalogCopy);
            }

            for (Schema schema : original.getSchemas()) {
                copy.addSchema(copyRules(schema, new Schema()));
            }

            return copy;
        }

        private <T extends FilterContainer> T copyRules(FilterContainer from, T to) {
            to.setName(from.getName());

            for (IncludeTable includeTable : from.getIncludeTables()) {
                IncludeTable includeTableCopy = new IncludeTable(includeTable.getPattern());
                includeTableCopy.getIncludeColumns().addAll(includeTable.getIncludeColumns());
                includeTableCopy.getExcludeColumns().addAll(includeTable.getExcludeColumns());
                includeTableCopy.getExcludeRelationship().addAll(includeTable.getExcludeRelationship());
                includeTables.put(includeTableCopy, includeTable);
                to.addIncludeTable(includeTableCopy);
            }

            to.getExcludeTables().addAll(from.getExcludeTables());
            to.getIncludeColumns().addAll(from.getIncludeColumns());
            to.getExcludeColumns().addAll(from.getExcludeColumns());
            to.getIncludeProcedures().addAll(from.getIncludeProcedures());
            to.getExcludeProcedures().addAll(from.getExcludeProcedures());
            to.getExcludeRelationship().addAll(from.getExcludeRelationship());

            copiedContainers.add(to);
            return to;
        }

        // compiles the pattern of a rule of the flattened copy, recording the rule it came from
        Pattern compile(PatternParam rule) {
            Pattern pattern = PatternFilter.pattern(rule.getPattern());
            record(pattern, rule);
            return pattern;
        }

        // records the rule of an include-table pattern. The implicit "include all" rule, added by flattening, has no
        // rule in the original config
        void includeTablePattern(IncludeTable copy, Pattern pattern) {
            IncludeTable includeTable = includeTables.get(copy);
            if (includeTable != null) {
                record(pattern, includeTable);
            }
        }

        private void record(Pattern pattern, PatternParam rule) {
            FilterContainer container = containers.get(rule);
            if (pattern != null && container != null) {
                rules.put(pattern, filterRules.computeIfAbsent(rule,
                        r -> new FilterRule(r, container, parents.get(r))));
            }
        }

        // records the filter of a catalog or schema from the config, as opposed to one read from the DB, or the one
        // added by flattening
        void listedFilter(FilterContainer copy, Object filter) {
            if (copiedContainers.contains(copy)) {
                listedFilters.add(filter);
            }
        }
    }
}
