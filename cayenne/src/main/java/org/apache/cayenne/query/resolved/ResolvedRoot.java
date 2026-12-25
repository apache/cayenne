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

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledTable;

/**
 * The root of a query resolved against the mapping.
 *
 * @param entity the root entity, or null for a query rooted in a table
 */
record ResolvedRoot(CompiledEntity entity, CompiledTable table, CompiledDataMap dataMap) {

    /**
     * Resolves the root defined by an entity type, an entity name or a table name. Only one of those should be set.
     */
    static ResolvedRoot of(CompiledMapping mapping, Class<?> entityType, String entityName, String dbEntityName) {
        if (entityType != null) {
            CompiledEntity entity = mapping.entity(entityType);
            if (entity == null) {
                throw new CayenneRuntimeException("Unrecognized entity type: %s", entityType.getName());
            }
            return new ResolvedRoot(entity, entity.table(), entity.map());
        }

        if (entityName != null) {
            CompiledEntity entity = mapping.entity(entityName);
            if (entity == null) {
                throw new CayenneRuntimeException("Unrecognized ObjEntity name: %s", entityName);
            }
            return new ResolvedRoot(entity, entity.table(), entity.map());
        }

        if (dbEntityName != null) {
            CompiledTable table = mapping.schema().table(dbEntityName);
            if (table == null) {
                throw new CayenneRuntimeException("Unrecognized DbEntity name: %s", dbEntityName);
            }
            return new ResolvedRoot(null, table, table.map());
        }

        throw new CayenneRuntimeException("Undefined root entity of the query");
    }
}
