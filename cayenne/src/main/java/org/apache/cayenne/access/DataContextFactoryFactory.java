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

import org.apache.cayenne.ConfigurationException;
import org.apache.cayenne.ObjectId;
import org.apache.cayenne.Persistent;
import org.apache.cayenne.RuntimeProperties;
import org.apache.cayenne.cache.QueryCache;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.project.Project;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Creates a {@link DataContextFactory}, resolving its settings from the project and {@link RuntimeProperties}.
 * Subclass it and override
 * {@link #createFactory(DataRowStoreFactory, QueryCache, Supplier, DataRowStore, boolean, boolean, int)} to install a
 * custom factory.
 *
 * @since 6.0
 */
public class DataContextFactoryFactory implements ObjectContextFactoryFactory {

    protected final RuntimeProperties properties;
    protected final DataRowStoreFactory dataRowStoreFactory;
    protected final QueryCache queryCache;

    public DataContextFactoryFactory(
            @Inject RuntimeProperties properties,
            @Inject DataRowStoreFactory dataRowStoreFactory,
            @Inject QueryCache queryCache) {
        this.properties = properties;
        this.dataRowStoreFactory = dataRowStoreFactory;
        this.queryCache = queryCache;
    }

    @Override
    public ObjectContextFactory create(Project project, DataRowStore snapshotCache) {
        return createFactory(
                dataRowStoreFactory,
                queryCache,
                objectMapFactory(),
                snapshotCache,
                project.isValidatingObjectsOnCommit(),
                properties.getBoolean(RuntimeProperties.CONTEXTS_SYNC_PROPERTY, false),
                properties.getInt(RuntimeProperties.MAX_ID_QUALIFIER_SIZE_PROPERTY, -1));
    }

    protected DataContextFactory createFactory(
            DataRowStoreFactory dataRowStoreFactory,
            QueryCache queryCache,
            Supplier<Map<ObjectId, Persistent>> objectMapFactory,
            DataRowStore snapshotCache,
            boolean validatingObjectsOnCommit,
            boolean syncWithSnapshotCache,
            int maxIdQualifierSize) {
        return new DataContextFactory(
                dataRowStoreFactory,
                queryCache,
                objectMapFactory,
                snapshotCache,
                validatingObjectsOnCommit,
                syncWithSnapshotCache,
                maxIdQualifierSize);
    }

    /**
     * Returns a producer of the maps of registered objects for new ObjectStores, holding the objects with the kind of
     * references selected by {@link RuntimeProperties#OBJECT_RETAIN_STRATEGY_PROPERTY}: weak (the default), soft or
     * hard. The store is accessed concurrently, so the map must be thread-safe, with an atomic
     * {@link Map#computeIfAbsent(Object, java.util.function.Function)} that lets the store register an object under
     * an id exactly once.
     */
    protected Supplier<Map<ObjectId, Persistent>> objectMapFactory() {
        String strategy = properties.get(RuntimeProperties.OBJECT_RETAIN_STRATEGY_PROPERTY);

        return switch (strategy == null ? "weak" : strategy) {
            case "weak" -> ReferenceMap::weakValues;
            case "soft" -> ReferenceMap::softValues;
            case "hard" -> ConcurrentHashMap::new;
            default -> throw new ConfigurationException("Unsupported retain strategy %s", strategy);
        };
    }
}
