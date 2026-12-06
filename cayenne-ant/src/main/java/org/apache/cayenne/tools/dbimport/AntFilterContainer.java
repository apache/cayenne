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

import org.apache.cayenne.project.dbimport.ExcludeColumn;
import org.apache.cayenne.project.dbimport.ExcludeProcedure;
import org.apache.cayenne.project.dbimport.ExcludeRelationship;
import org.apache.cayenne.project.dbimport.ExcludeTable;
import org.apache.cayenne.project.dbimport.FilterContainer;
import org.apache.cayenne.project.dbimport.IncludeColumn;
import org.apache.cayenne.project.dbimport.IncludeProcedure;

/**
 * Ant configuration of a set of reverse engineering filters, optionally named (as a catalog or a schema). The name
 * can be given as the "name" attribute, as the element text, or as a nested {@code <name>} element.
 *
 * @since 6.0
 */
public class AntFilterContainer {

    private String name;
    private final List<AntIncludeTable> includeTables = new ArrayList<>();
    private final List<AntPatternParam> excludeTables = new ArrayList<>();
    private final List<AntPatternParam> includeColumns = new ArrayList<>();
    private final List<AntPatternParam> excludeColumns = new ArrayList<>();
    private final List<AntPatternParam> includeProcedures = new ArrayList<>();
    private final List<AntPatternParam> excludeProcedures = new ArrayList<>();
    private final List<AntPatternParam> excludeRelationships = new ArrayList<>();

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void addText(String text) {
        if (!text.isBlank()) {
            setName(text);
        }
    }

    public void addConfiguredName(AntTextElement name) {
        setName(name.getName());
    }

    public void addConfiguredIncludeTable(AntIncludeTable includeTable) {
        includeTables.add(includeTable);
    }

    public void addConfiguredExcludeTable(AntPatternParam excludeTable) {
        excludeTables.add(excludeTable);
    }

    public void addConfiguredIncludeColumn(AntPatternParam includeColumn) {
        includeColumns.add(includeColumn);
    }

    public void addConfiguredExcludeColumn(AntPatternParam excludeColumn) {
        excludeColumns.add(excludeColumn);
    }

    public void addConfiguredIncludeProcedure(AntPatternParam includeProcedure) {
        includeProcedures.add(includeProcedure);
    }

    public void addConfiguredExcludeProcedure(AntPatternParam excludeProcedure) {
        excludeProcedures.add(excludeProcedure);
    }

    public void addConfiguredExcludeRelationship(AntPatternParam excludeRelationship) {
        excludeRelationships.add(excludeRelationship);
    }

    public <C extends FilterContainer> C fill(C container) {
        container.setName(name);
        includeTables.forEach(t -> container.addIncludeTable(t.toIncludeTable()));
        excludeTables.forEach(t -> container.addExcludeTable(t.toPatternParam(ExcludeTable::new)));
        includeColumns.forEach(c -> container.addIncludeColumn(c.toPatternParam(IncludeColumn::new)));
        excludeColumns.forEach(c -> container.addExcludeColumn(c.toPatternParam(ExcludeColumn::new)));
        includeProcedures.forEach(p -> container.addIncludeProcedure(p.toPatternParam(IncludeProcedure::new)));
        excludeProcedures.forEach(p -> container.addExcludeProcedure(p.toPatternParam(ExcludeProcedure::new)));
        excludeRelationships.forEach(
                r -> container.addExcludeRelationship(r.toPatternParam(ExcludeRelationship::new)));
        return container;
    }
}
