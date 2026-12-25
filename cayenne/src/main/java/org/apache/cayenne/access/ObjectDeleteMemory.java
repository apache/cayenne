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

package org.apache.cayenne.access;

import org.apache.cayenne.ObjectId;
import org.apache.cayenne.map.compiled.CompiledEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Applies the results of an {@link org.apache.cayenne.query.ObjectDelete} to the objects in memory: those of the
 * context that runs the query, its parent contexts, and the shared cache. Only keeps the ids of the affected objects
 * that are present there.
 */
class ObjectDeleteMemory {

    // from the context running the query to the top parent
    private final List<DataContextObjectStore> stores;

    // the snapshot cache used by the top parent, may be null
    private final DataRowStore cache;

    private final Set<ObjectId> deletedIds;
    private final Set<ObjectId> invalidatedIds;

    ObjectDeleteMemory(DataContext context) {
        this.deletedIds = new HashSet<>();
        this.invalidatedIds = new HashSet<>();
        this.stores = new ArrayList<>();

        DataContext current = context;
        stores.add(current.getObjectStore());
        while (current.getChannel() instanceof DataContextChannel(DataContext parent)) {
            current = parent;
            stores.add(current.getObjectStore());
        }
        this.cache = current.getObjectStore().getDataRowCache();
    }

    /**
     * Remembers the object of a changed row if it is in memory.
     *
     * @param idRow a row of an id query: a single PK value or a map of values
     */
    void rowFound(CompiledEntity entity, Object idRow, boolean deleted) {
        for (ObjectId id : entity.polymorphicIds(id(entity, idRow))) {
            if (isInMemory(id)) {
                (deleted ? deletedIds : invalidatedIds).add(id);
            }
        }
    }

    private static ObjectId id(CompiledEntity entity, Object idRow) {
        List<String> keys = entity.table().primaryKeyNames();
        if (!(idRow instanceof Map<?, ?> row)) {
            return ObjectId.of(entity.name(), keys.getFirst(), idRow);
        }

        Map<String, Object> values = new LinkedHashMap<>();
        for (String key : keys) {
            values.put(key, row.get(key));
        }
        return ObjectId.of(entity.name(), values);
    }

    private boolean isInMemory(ObjectId id) {
        for (DataContextObjectStore store : stores) {
            if (store.getObject(id) != null) {
                return true;
            }
        }
        return cache != null && cache.getCachedSnapshot(id) != null;
    }

    void update() {
        invalidatedIds.removeAll(deletedIds);
        if (deletedIds.isEmpty() && invalidatedIds.isEmpty()) {
            return;
        }

        for (DataContextObjectStore store : stores) {
            store.objectsDeletedInDatabase(deletedIds);
            store.objectsInvalidated(invalidatedIds);
        }

        if (cache != null) {
            // the top context is already updated, so it is the one to ignore the event
            cache.processSnapshotChanges(stores.getLast(), Map.of(), deletedIds, invalidatedIds, List.of());
        }
    }
}
