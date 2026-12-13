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

import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.DataChannel;
import org.apache.cayenne.ObjectContext;
import org.apache.cayenne.ObjectId;
import org.apache.cayenne.Persistent;
import org.apache.cayenne.access.types.ValueObjectTypes;
import org.apache.cayenne.cache.NestedQueryCache;
import org.apache.cayenne.cache.QueryCache;

import java.util.Map;
import java.util.function.Supplier;

/**
 * The default {@link ObjectContextFactory} producing {@link DataContext} instances. Created with all its settings
 * resolved upfront by {@link DataContextFactoryFactory}.
 *
 * @since 3.1
 */
public class DataContextFactory implements ObjectContextFactory {

    protected final DataRowStoreFactory dataRowStoreFactory;
    protected final QueryCache queryCache;
    protected final ValueObjectTypes valueObjectTypes;
    protected final Supplier<Map<ObjectId, Persistent>> objectMapFactory;
    protected final DataRowStore sharedSnapshotCache;
    protected final boolean validatingObjectsOnCommit;
    protected final boolean syncWithSnapshotCache;
    protected final int maxIdQualifierSize;

    /**
     * @param objectMapFactory          produces a map of registered objects for each new ObjectStore. The map
     *                                  determines how strongly the context retains objects, and must be thread-safe.
     * @param sharedSnapshotCache       the snapshot cache shared by the contexts, or null for each context to have its
     *                                  own cache
     * @param validatingObjectsOnCommit whether the contexts validate objects before commit
     * @param syncWithSnapshotCache     whether the contexts should listen to snapshot cache events
     * @param maxIdQualifierSize        the maximum number of IDs in a single query qualifier, or zero or less for no
     *                                  limit
     * @since 6.0
     */
    public DataContextFactory(
            DataRowStoreFactory dataRowStoreFactory,
            QueryCache queryCache,
            ValueObjectTypes valueObjectTypes,
            Supplier<Map<ObjectId, Persistent>> objectMapFactory,
            DataRowStore sharedSnapshotCache,
            boolean validatingObjectsOnCommit,
            boolean syncWithSnapshotCache,
            int maxIdQualifierSize) {

        this.dataRowStoreFactory = dataRowStoreFactory;
        this.queryCache = queryCache;
        this.valueObjectTypes = valueObjectTypes;
        this.objectMapFactory = objectMapFactory;
        this.sharedSnapshotCache = sharedSnapshotCache;
        this.validatingObjectsOnCommit = validatingObjectsOnCommit;
        this.syncWithSnapshotCache = syncWithSnapshotCache;
        this.maxIdQualifierSize = maxIdQualifierSize;
    }

    /**
     * Returns whether the contexts of this factory validate objects before commit.
     *
     * @since 6.0
     */
    public boolean isValidatingObjectsOnCommit() {
        return validatingObjectsOnCommit;
    }

    @Override
    public ObjectContext createContext(DataChannel parent) {

        CayenneRuntime runtime = parent.getRuntime();
        if (runtime == null) {
            throw new IllegalArgumentException("Parent DataChannel is not attached to a CayenneRuntime: " + parent);
        }

        DataRowStore snapshotCache = sharedSnapshotCache != null
                ? sharedSnapshotCache
                : dataRowStoreFactory.createDataRowStore();

        return newBuilder(parent)
                .snapshotCache(snapshotCache)
                .usingSharedSnapshotCache(sharedSnapshotCache != null)
                .validatingObjectsOnCommit(validatingObjectsOnCommit)
                .build();
    }

    @Override
    public ObjectContext createContext(ObjectContext parent) {
        if (!(parent instanceof DataContext dataContext)) {
            throw new IllegalArgumentException("Only a DataContext can be a parent of a nested context. "
                    + "Unsupported context type: " + parent);
        }

        // child ObjectStore should not have direct access to snapshot cache, so do not pass it to the builder
        return newBuilder(new DataContextChannel(dataContext))
                .usingSharedSnapshotCache(dataContext.isUsingSharedSnapshotCache())
                .validatingObjectsOnCommit(dataContext.isValidatingObjectsOnCommit())
                .build();
    }

    protected DataContext.Builder newBuilder(DataChannel parent) {
        return DataContext.builder(parent)
                .objectMap(objectMapFactory.get())
                .syncWithSnapshotCache(syncWithSnapshotCache)
                .maxIdQualifierSize(maxIdQualifierSize)
                .queryCache(new NestedQueryCache(queryCache))
                .valueObjectTypes(valueObjectTypes);
    }
}
