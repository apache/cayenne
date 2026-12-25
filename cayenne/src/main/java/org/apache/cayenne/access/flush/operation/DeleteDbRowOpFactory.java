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

package org.apache.cayenne.access.flush.operation;

import org.apache.cayenne.ObjectId;
import org.apache.cayenne.Persistent;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.query.ObjectDelete;

/**
 * A factory of delete row ops used by the commit pipeline.
 *
 * @since 5.0
 */
public interface DeleteDbRowOpFactory {

    /**
     * Creates a delete op for a given object and target table.
     *
     * @param object the object being deleted
     * @param table the target CompiledTable (may be the root table or an additional / flattened table)
     * @param id     the id of the row being deleted
     * @return a delete op
     */
    DeleteDbRowOp createOp(Persistent object, CompiledTable table, ObjectId id);

    /**
     * Returns a column that marks the rows of the table as deleted, or null if the rows should be deleted for real. Used
     * by {@link ObjectDelete}, that has no individual objects to create the ops for. The column is set to true.
     *
     * @since 6.0
     */
    default CompiledColumn softDeleteColumn(CompiledTable table) {
        return null;
    }
}
