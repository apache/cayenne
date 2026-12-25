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

package org.apache.cayenne.query.resolved;

import org.apache.cayenne.exp.Expression;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.query.ObjectDelete;
import org.apache.cayenne.query.Query;

/**
 * A resolved delete of all the rows matching a qualifier, produced by an {@link ObjectDelete}. Run as a query, it applies
 * the delete rules, which takes more statements of the related tables. Run as a single statement, it deletes the rows of
 * its own table.
 *
 * @param entity       the root entity, or null for a delete rooted in a table
 * @param where        a qualifier, rooted in the entity, or in the table if there is no entity. The qualifiers of the
 *                     entity and the table are not included, and are applied on translation. Null if there's none.
 * @param databaseOnly whether to skip the processing of the objects in memory
 * @since 6.0
 */
public record ResolvedDelete(
        Query<?> source,
        CompiledEntity entity,
        CompiledTable table,
        CompiledDataMap dataMap,
        Expression where,
        boolean databaseOnly,
        int queryTimeout) implements ResolvedQuery {

    /**
     * Resolves the root of a delete against the mapping. Only one of the entity type, entity name and table name should
     * be set.
     */
    public static ResolvedDelete of(
            Query<?> source,
            CompiledMapping mapping,
            Class<?> entityType,
            String entityName,
            String dbEntityName,
            Expression where,
            boolean databaseOnly,
            int queryTimeout) {

        ResolvedRoot root = ResolvedRoot.of(mapping, entityType, entityName, dbEntityName);
        return new ResolvedDelete(source, root.entity(), root.table(), root.dataMap(), where, databaseOnly,
                queryTimeout);
    }
}
