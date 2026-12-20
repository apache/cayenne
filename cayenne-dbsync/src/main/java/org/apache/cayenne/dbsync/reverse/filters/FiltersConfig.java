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

package org.apache.cayenne.dbsync.reverse.filters;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.apache.cayenne.dbsync.reverse.filters.FilterDecision.Outcome;
import org.apache.cayenne.dbsync.reverse.filters.FilterDecision.Reason;

/**
 * @since 4.0.
 */
public class FiltersConfig {

    private final CatalogFilter[] catalogs;

    // the config rules the compiled patterns came from, keyed by pattern identity
    private final Map<Pattern, FilterRule> rules;

    // the catalog and schema filters of the catalogs and schemas listed in the config
    private final Set<Object> listed;

    public FiltersConfig(CatalogFilter ... catalogs) {
        this(catalogs, new IdentityHashMap<>(), Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    FiltersConfig(CatalogFilter[] catalogs, Map<Pattern, FilterRule> rules, Set<Object> listed) {
        if (catalogs == null || catalogs.length == 0) {
            throw new IllegalArgumentException("catalogs(" + Arrays.toString(catalogs) + ") can't be null or empty");
        }

        this.catalogs = catalogs;
        this.rules = rules;
        this.listed = listed;
    }

    public CatalogFilter[] getCatalogs() {
        return catalogs;
    }

    public PatternFilter proceduresFilter(String catalog, String schema) {
        SchemaFilter schemaFilter = getSchemaFilter(catalog, schema);
        return schemaFilter == null ? null : schemaFilter.procedures;
    }

    public TableFilter tableFilter(String catalog, String schema) {
        SchemaFilter schemaFilter = getSchemaFilter(catalog, schema);
        return schemaFilter == null ? null : schemaFilter.tables;
    }

    protected SchemaFilter getSchemaFilter(String catalog, String schema) {
        CatalogFilter catalogFilter = getCatalog(catalog);
        if (catalogFilter == null) {
            return null;
        }

        return catalogFilter.getSchema(schema);
    }

    protected CatalogFilter getCatalog(String catalog) {
        for (CatalogFilter catalogFilter : catalogs) {
            if (catalogFilter.name == null || catalogFilter.name.equals(catalog)) {
                return catalogFilter;
            }
        }

        return null;
    }

    /**
     * Decides whether a catalog is in scope of the import.
     *
     * @since 6.0
     */
    public FilterDecision decideCatalog(String catalog) {
        CatalogFilter catalogFilter = getCatalog(catalog);
        if (catalogFilter == null) {
            return new FilterDecision(Outcome.IGNORED, Reason.CATALOG_NOT_LISTED, null, List.of());
        }

        return new FilterDecision(Outcome.INCLUDED, listed.contains(catalogFilter) ? Reason.LISTED : Reason.DEFAULT,
                null, List.of());
    }

    /**
     * Decides whether a schema is in scope of the import.
     *
     * @since 6.0
     */
    public FilterDecision decideSchema(String catalog, String schema) {
        CatalogFilter catalogFilter = getCatalog(catalog);
        if (catalogFilter == null) {
            return new FilterDecision(Outcome.IGNORED, Reason.CATALOG_NOT_LISTED, null, List.of());
        }

        SchemaFilter schemaFilter = catalogFilter.getSchema(schema);
        if (schemaFilter == null) {
            return new FilterDecision(Outcome.IGNORED, Reason.SCHEMA_NOT_LISTED, null, List.of());
        }

        return new FilterDecision(Outcome.INCLUDED, listed.contains(schemaFilter) ? Reason.LISTED : Reason.DEFAULT,
                null, List.of());
    }

    /**
     * Decides whether a table is included. Follows the same logic as {@link TableFilter#isIncludeTable(String)}: the
     * first matching include rule takes the table, unless any exclude rule matches it.
     *
     * @since 6.0
     */
    public FilterDecision decideTable(String catalog, String schema, String table) {
        SchemaFilter schemaFilter = getSchemaFilter(catalog, schema);
        if (schemaFilter == null) {
            return decideSchema(catalog, schema);
        }

        TableFilter tableFilter = schemaFilter.tables;
        List<FilterRule> matches = new ArrayList<>();

        IncludeTableFilter include = null;
        for (IncludeTableFilter i : tableFilter.getIncludes()) {
            if (i.pattern == null) {
                if (include == null) {
                    include = i;
                }
            } else if (i.pattern.matcher(table).matches()) {
                addMatch(matches, i.pattern);
                if (include == null) {
                    include = i;
                }
            }
        }

        Pattern exclude = null;
        for (Pattern p : tableFilter.getExcludes()) {
            if (p != null && p.matcher(table).matches()) {
                addMatch(matches, p);
                if (exclude == null) {
                    exclude = p;
                }
            }
        }

        if (include == null) {
            Reason reason = tableFilter.getIncludes().isEmpty() ? Reason.PROCEDURES_ONLY : Reason.NO_INCLUDE_MATCHED;
            return new FilterDecision(Outcome.IGNORED, reason, null, matches);
        }

        if (exclude != null) {
            return new FilterDecision(Outcome.EXCLUDED, Reason.RULE, rules.get(exclude), matches);
        }

        return include.pattern == null
                ? new FilterDecision(Outcome.INCLUDED, Reason.DEFAULT, null, matches)
                : new FilterDecision(Outcome.INCLUDED, Reason.RULE, rules.get(include.pattern), matches);
    }

    /**
     * Decides whether a column is included. A column of a table that is not included gets the table's outcome, with
     * the {@link Reason#TABLE_NOT_INCLUDED} reason. Otherwise, it is decided by the column rules of the include rule
     * that took the table.
     *
     * @since 6.0
     */
    public FilterDecision decideColumn(String catalog, String schema, String table, String column) {
        FilterDecision tableDecision = decideTable(catalog, schema, table);
        if (tableDecision.outcome() != Outcome.INCLUDED) {
            return new FilterDecision(tableDecision.outcome(), Reason.TABLE_NOT_INCLUDED, null, List.of());
        }

        PatternFilter columnFilter = tableFilter(catalog, schema).getIncludeTableColumnFilter(table);
        return decide(columnFilter, column);
    }

    /**
     * The column rules that decide the columns of a table: the column rules of the include rule that took the table,
     * and those of the enclosing containers. Empty if the table is not included.
     *
     * @since 6.0
     */
    public List<FilterRule> columnRules(String catalog, String schema, String table) {
        if (decideTable(catalog, schema, table).outcome() != Outcome.INCLUDED) {
            return List.of();
        }

        PatternFilter columnFilter = tableFilter(catalog, schema).getIncludeTableColumnFilter(table);
        List<FilterRule> columnRules = new ArrayList<>();
        for (Pattern p : columnFilter.getIncludes()) {
            addMatch(columnRules, p);
        }
        for (Pattern p : columnFilter.getExcludes()) {
            addMatch(columnRules, p);
        }
        return columnRules;
    }

    /**
     * Decides whether a stored procedure is included.
     *
     * @since 6.0
     */
    public FilterDecision decideProcedure(String catalog, String schema, String procedure) {
        SchemaFilter schemaFilter = getSchemaFilter(catalog, schema);
        if (schemaFilter == null) {
            return decideSchema(catalog, schema);
        }

        return decide(schemaFilter.procedures, procedure);
    }

    // the outcome comes from PatternFilter.isIncluded(..), so that it is the same as the import's, and the rest of the
    // decision from the filter's patterns
    private FilterDecision decide(PatternFilter filter, String name) {
        List<FilterRule> matches = new ArrayList<>();

        Pattern include = null;
        for (Pattern p : filter.getIncludes()) {
            if (p != null && p.matcher(name).matches()) {
                addMatch(matches, p);
                if (include == null) {
                    include = p;
                }
            }
        }

        Pattern exclude = null;
        for (Pattern p : filter.getExcludes()) {
            if (p.matcher(name).matches()) {
                addMatch(matches, p);
                if (exclude == null) {
                    exclude = p;
                }
            }
        }

        if (!filter.isIncluded(name)) {
            boolean includedBeforeExcludes = include != null || filter.getIncludes().isEmpty();
            return exclude != null && includedBeforeExcludes
                    ? new FilterDecision(Outcome.EXCLUDED, Reason.RULE, rules.get(exclude), matches)
                    : new FilterDecision(Outcome.IGNORED, Reason.NO_INCLUDE_MATCHED, null, matches);
        }

        return include != null
                ? new FilterDecision(Outcome.INCLUDED, Reason.RULE, rules.get(include), matches)
                : new FilterDecision(Outcome.INCLUDED, Reason.DEFAULT, null, matches);
    }

    private void addMatch(List<FilterRule> matches, Pattern pattern) {
        FilterRule rule = rules.get(pattern);
        if (rule != null) {
            matches.add(rule);
        }
    }

    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();
        for (CatalogFilter catalog : catalogs) {
            catalog.toString(builder, "");
        }

        return builder.toString();
    }

    public static FiltersConfig create(String catalog, String schema, TableFilter tableFilter, PatternFilter procedures) {
        return new FiltersConfig(
                    new CatalogFilter(catalog,
                        new SchemaFilter(schema, tableFilter, procedures)));
    }
}
