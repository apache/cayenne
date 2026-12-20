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
import java.util.function.Function;

import org.apache.cayenne.project.dbimport.ExcludeColumn;
import org.apache.cayenne.project.dbimport.ExcludeProcedure;
import org.apache.cayenne.project.dbimport.ExcludeTable;
import org.apache.cayenne.project.dbimport.FilterContainer;
import org.apache.cayenne.project.dbimport.IncludeColumn;
import org.apache.cayenne.project.dbimport.IncludeProcedure;
import org.apache.cayenne.project.dbimport.IncludeTable;
import org.apache.cayenne.project.dbimport.PatternParam;

/**
 * The kinds of DB import filter rules the DB Import tab edits. Relationship excludes are not among them, as the
 * project XML doesn't store them.
 */
enum RuleKind {

    INCLUDE_TABLE(true, "tables", FilterContainer::getIncludeTables, null, IncludeTable::new),
    EXCLUDE_TABLE(false, "tables", FilterContainer::getExcludeTables, null, ExcludeTable::new),
    INCLUDE_COLUMN(true, "columns", FilterContainer::getIncludeColumns, IncludeTable::getIncludeColumns,
            IncludeColumn::new),
    EXCLUDE_COLUMN(false, "columns", FilterContainer::getExcludeColumns, IncludeTable::getExcludeColumns,
            ExcludeColumn::new),
    INCLUDE_PROCEDURE(true, "procedures", FilterContainer::getIncludeProcedures, null, IncludeProcedure::new),
    EXCLUDE_PROCEDURE(false, "procedures", FilterContainer::getExcludeProcedures, null, ExcludeProcedure::new);

    private final boolean include;
    private final String noun;
    private final Function<FilterContainer, List<? extends PatternParam>> containerRules;
    private final Function<IncludeTable, List<? extends PatternParam>> nestedRules;
    private final Function<String, PatternParam> factory;

    RuleKind(boolean include,
             String noun,
             Function<FilterContainer, List<? extends PatternParam>> containerRules,
             Function<IncludeTable, List<? extends PatternParam>> nestedRules,
             Function<String, PatternParam> factory) {
        this.include = include;
        this.noun = noun;
        this.containerRules = containerRules;
        this.nestedRules = nestedRules;
        this.factory = factory;
    }

    static RuleKind of(PatternParam rule) {
        return switch (rule) {
            case IncludeTable r -> INCLUDE_TABLE;
            case ExcludeTable r -> EXCLUDE_TABLE;
            case IncludeColumn r -> INCLUDE_COLUMN;
            case ExcludeColumn r -> EXCLUDE_COLUMN;
            case IncludeProcedure r -> INCLUDE_PROCEDURE;
            case ExcludeProcedure r -> EXCLUDE_PROCEDURE;
            default -> null;
        };
    }

    boolean isInclude() {
        return include;
    }

    /**
     * The objects the rule matches, in plural: "tables", "columns" or "procedures".
     */
    String noun() {
        return noun;
    }

    /**
     * Whether rules of this kind can be nested in an include-table rule.
     */
    boolean isNestable() {
        return nestedRules != null;
    }

    RuleKind opposite() {
        return switch (this) {
            case INCLUDE_TABLE -> EXCLUDE_TABLE;
            case EXCLUDE_TABLE -> INCLUDE_TABLE;
            case INCLUDE_COLUMN -> EXCLUDE_COLUMN;
            case EXCLUDE_COLUMN -> INCLUDE_COLUMN;
            case INCLUDE_PROCEDURE -> EXCLUDE_PROCEDURE;
            case EXCLUDE_PROCEDURE -> INCLUDE_PROCEDURE;
        };
    }

    PatternParam create(String pattern) {
        return factory.apply(pattern);
    }

    /**
     * The rules of this kind in a catalog, a schema or the DbImport, or nested in an include-table rule.
     */
    @SuppressWarnings("unchecked")
    List<PatternParam> rules(Object owner) {
        return (List<PatternParam>) (owner instanceof IncludeTable table
                ? nestedRules.apply(table)
                : containerRules.apply((FilterContainer) owner));
    }
}
