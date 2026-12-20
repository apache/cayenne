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
import java.util.Objects;

import org.apache.cayenne.project.dbimport.Catalog;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.project.dbimport.FilterContainer;
import org.apache.cayenne.project.dbimport.IncludeTable;
import org.apache.cayenne.project.dbimport.PatternParam;
import org.apache.cayenne.project.dbimport.Schema;

/**
 * Edits the filter rules of a DbImport config. Rules are found by identity, as their equals() only compares the
 * pattern text.
 */
final class DbImportRules {

    /**
     * Where a rule is: the owner is the DbImport, a Catalog or a Schema, or the include-table rule the rule is nested
     * in.
     */
    record Location(Object owner, RuleKind kind, int index) {

        PatternParam rule() {
            return kind.rules(owner).get(index);
        }
    }

    private DbImportRules() {
    }

    static Location locate(DbImport dbImport, PatternParam rule) {
        Location location = locateIn(dbImport, rule);
        if (location != null) {
            return location;
        }

        for (Catalog catalog : dbImport.getCatalogs()) {
            location = locateIn(catalog, rule);
            if (location != null) {
                return location;
            }

            for (Schema schema : catalog.getSchemas()) {
                location = locateIn(schema, rule);
                if (location != null) {
                    return location;
                }
            }
        }

        for (Schema schema : dbImport.getSchemas()) {
            location = locateIn(schema, rule);
            if (location != null) {
                return location;
            }
        }

        return null;
    }

    private static Location locateIn(FilterContainer container, PatternParam rule) {
        Location location = locateInOwner(container, rule);
        if (location != null) {
            return location;
        }

        for (IncludeTable table : container.getIncludeTables()) {
            location = locateInOwner(table, rule);
            if (location != null) {
                return location;
            }
        }

        return null;
    }

    private static Location locateInOwner(Object owner, PatternParam rule) {
        RuleKind kind = RuleKind.of(rule);
        if (kind == null || (owner instanceof IncludeTable && !kind.isNestable())) {
            return null;
        }

        int index = indexOf(kind.rules(owner), rule);
        return index >= 0 ? new Location(owner, kind, index) : null;
    }

    private static int indexOf(List<PatternParam> rules, PatternParam rule) {
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i) == rule) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Adds a rule to a catalog, a schema or the DbImport, or nests it in an include-table rule.
     */
    static PatternParam add(Object owner, RuleKind kind, String pattern) {
        PatternParam rule = kind.create(pattern);
        kind.rules(owner).add(rule);
        return rule;
    }

    static void remove(DbImport dbImport, PatternParam rule) {
        Location location = locate(dbImport, rule);
        if (location != null) {
            location.kind().rules(location.owner()).remove(location.index());
        }
    }

    /**
     * Turns an include rule into an exclude rule, or back, keeping its pattern. The rule moves to the end of the list
     * of its new kind. An include-table rule with nested rules can't be turned into an exclude, so it is left as is.
     *
     * @return the new rule, or the same one, if it could not be turned
     */
    static PatternParam flip(DbImport dbImport, PatternParam rule) {
        Location location = locate(dbImport, rule);
        if (location == null || !canFlip(rule)) {
            return rule;
        }

        location.kind().rules(location.owner()).remove(location.index());
        return add(location.owner(), location.kind().opposite(), rule.getPattern());
    }

    static boolean canFlip(PatternParam rule) {
        return !(rule instanceof IncludeTable table)
                || (table.getIncludeColumns().isEmpty()
                && table.getExcludeColumns().isEmpty()
                && table.getExcludeRelationship().isEmpty());
    }

    /**
     * Returns the catalog of the given name, adding it if missing.
     */
    static Catalog catalog(DbImport dbImport, String name) {
        for (Catalog catalog : dbImport.getCatalogs()) {
            if (Objects.equals(catalog.getName(), name)) {
                return catalog;
            }
        }

        Catalog catalog = new Catalog(name);
        dbImport.addCatalog(catalog);
        return catalog;
    }

    /**
     * Returns the container of the rules of a schema, adding it (and its catalog) if missing. With a null catalog, the
     * schema is a top-level one. With a null schema, it is the catalog, or, with neither, the DbImport.
     */
    static FilterContainer container(DbImport dbImport, String catalogName, String schemaName) {
        if (schemaName == null) {
            return catalogName == null ? dbImport : catalog(dbImport, catalogName);
        }

        List<Schema> schemas = catalogName == null
                ? dbImport.getSchemas()
                : catalog(dbImport, catalogName).getSchemas();

        for (Schema schema : schemas) {
            if (Objects.equals(schema.getName(), schemaName)) {
                return schema;
            }
        }

        Schema schema = new Schema(schemaName);
        schemas.add(schema);
        return schema;
    }

    /**
     * Returns the narrowest existing section that applies to a schema of the DB: the schema's own, its catalog's or
     * the DbImport. Adding a rule there doesn't change which catalogs and schemas are in scope, as adding a section
     * would.
     */
    static FilterContainer narrowestContainer(DbImport dbImport, String catalogName, String schemaName) {
        Catalog catalog = null;
        for (Catalog c : dbImport.getCatalogs()) {
            if (Objects.equals(c.getName(), catalogName)) {
                catalog = c;
            }
        }

        if (catalog != null) {
            for (Schema schema : catalog.getSchemas()) {
                if (Objects.equals(schema.getName(), schemaName)) {
                    return schema;
                }
            }
        }

        for (Schema schema : dbImport.getSchemas()) {
            if (Objects.equals(schema.getName(), schemaName)) {
                return schema;
            }
        }

        return catalog != null ? catalog : dbImport;
    }

    /**
     * Whether the config has a section for the catalog or schema: an entry, even with no rules of its own.
     */
    static boolean isListed(DbImport dbImport, String catalogName, String schemaName) {
        if (catalogName != null) {
            Catalog catalog = dbImport.getCatalogs().stream()
                    .filter(c -> Objects.equals(c.getName(), catalogName))
                    .findFirst()
                    .orElse(null);
            return catalog != null && (schemaName == null
                    || catalog.getSchemas().stream().anyMatch(s -> Objects.equals(s.getName(), schemaName)));
        }

        return schemaName != null
                && dbImport.getSchemas().stream().anyMatch(s -> Objects.equals(s.getName(), schemaName));
    }

    /**
     * Removes a catalog or a schema from the config, with all its rules.
     */
    static void removeContainer(DbImport dbImport, FilterContainer container) {
        if (container instanceof Catalog) {
            dbImport.getCatalogs().removeIf(c -> c == container);
            return;
        }

        dbImport.getSchemas().removeIf(s -> s == container);
        for (Catalog catalog : dbImport.getCatalogs()) {
            catalog.getSchemas().removeIf(s -> s == container);
        }
    }
}
