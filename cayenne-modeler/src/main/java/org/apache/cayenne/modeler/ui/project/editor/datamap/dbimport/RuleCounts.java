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

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import org.apache.cayenne.dbsync.reverse.filters.FilterDecision;
import org.apache.cayenne.dbsync.reverse.filters.FilterDecision.Outcome;
import org.apache.cayenne.dbsync.reverse.filters.FilterRule;
import org.apache.cayenne.dbsync.reverse.filters.FiltersConfig;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbMetadata.MetaCatalog;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbMetadata.MetaSchema;
import org.apache.cayenne.project.dbimport.PatternParam;

/**
 * How many DB objects each filter rule matches, and how many tables the filters include, exclude and ignore.
 *
 * @param incomplete the column rules whose counts are not complete, as they apply to included tables with the
 *                   columns not loaded yet
 */
record RuleCounts(
        Map<PatternParam, Integer> matches,
        Set<PatternParam> incomplete,
        int included,
        int excluded,
        int ignored) {

    static RuleCounts count(DbMetadata metadata, FiltersConfig config) {
        Map<PatternParam, Integer> matches = new IdentityHashMap<>();
        Set<PatternParam> incomplete = Collections.newSetFromMap(new IdentityHashMap<>());
        int included = 0;
        int excluded = 0;
        int ignored = 0;

        for (MetaCatalog catalog : metadata.catalogs()) {
            for (MetaSchema schema : catalog.schemas()) {

                for (String table : schema.tables()) {
                    FilterDecision decision = config.decideTable(schema.catalog(), schema.name(), table);
                    addMatches(matches, decision);

                    switch (decision.outcome()) {
                        case INCLUDED -> included++;
                        case EXCLUDED -> excluded++;
                        case IGNORED -> ignored++;
                    }

                    if (decision.outcome() == Outcome.INCLUDED) {
                        if (schema.columnsLoaded()) {
                            for (String column : schema.columns(table)) {
                                addMatches(matches,
                                        config.decideColumn(schema.catalog(), schema.name(), table, column));
                            }
                        } else {
                            for (FilterRule rule : config.columnRules(schema.catalog(), schema.name(), table)) {
                                incomplete.add(rule.rule());
                            }
                        }
                    }
                }

                for (String procedure : schema.procedures()) {
                    addMatches(matches, config.decideProcedure(schema.catalog(), schema.name(), procedure));
                }
            }
        }

        return new RuleCounts(matches, incomplete, included, excluded, ignored);
    }

    private static void addMatches(Map<PatternParam, Integer> matches, FilterDecision decision) {
        for (FilterRule rule : decision.matches()) {
            matches.merge(rule.rule(), 1, Integer::sum);
        }
    }

    /**
     * The number of DB objects the rule matches.
     */
    int matches(PatternParam rule) {
        return matches.getOrDefault(rule, 0);
    }

    /**
     * Whether the count of the rule is complete, i.e. all the DB objects it may match are loaded.
     */
    boolean isComplete(PatternParam rule) {
        return !incomplete.contains(rule);
    }
}
