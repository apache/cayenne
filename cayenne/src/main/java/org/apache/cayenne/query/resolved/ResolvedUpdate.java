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
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.query.Query;

import java.util.Map;

/**
 * A resolved update that sets the same column values in all the rows matching a qualifier.
 *
 * @param entity the entity the qualifier is rooted in, or null if it is rooted in the table
 * @param values the values to set by column, may contain nulls
 * @param where  a qualifier. The qualifiers of the entity and the table are not included, and are applied on
 *               translation. Null if there's none.
 * @since 6.0
 */
public record ResolvedUpdate(
        Query<?> source,
        CompiledEntity entity,
        CompiledTable table,
        CompiledDataMap dataMap,
        Map<CompiledColumn, Object> values,
        Expression where,
        int queryTimeout) implements ResolvedQuery {
}
