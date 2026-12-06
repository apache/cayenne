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
import org.apache.cayenne.project.dbimport.ExcludeRelationship;
import org.apache.cayenne.project.dbimport.IncludeColumn;
import org.apache.cayenne.project.dbimport.IncludeTable;

/**
 * Ant configuration of an included table pattern, with optional nested column and relationship filters.
 *
 * @since 6.0
 */
public class AntIncludeTable extends AntPatternParam {

    private final List<AntPatternParam> includeColumns = new ArrayList<>();
    private final List<AntPatternParam> excludeColumns = new ArrayList<>();
    private final List<AntPatternParam> excludeRelationships = new ArrayList<>();

    public void addConfiguredIncludeColumn(AntPatternParam includeColumn) {
        includeColumns.add(includeColumn);
    }

    public void addConfiguredExcludeColumn(AntPatternParam excludeColumn) {
        excludeColumns.add(excludeColumn);
    }

    public void addConfiguredExcludeRelationship(AntPatternParam excludeRelationship) {
        excludeRelationships.add(excludeRelationship);
    }

    IncludeTable toIncludeTable() {
        IncludeTable table = toPatternParam(IncludeTable::new);
        includeColumns.forEach(c -> table.addIncludeColumn(c.toPatternParam(IncludeColumn::new)));
        excludeColumns.forEach(c -> table.addExcludeColumn(c.toPatternParam(ExcludeColumn::new)));
        excludeRelationships.forEach(r -> table.addExcludeRelationship(r.toPatternParam(ExcludeRelationship::new)));
        return table;
    }
}
