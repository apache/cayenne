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
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.DataChannelQueryFilter;
import org.apache.cayenne.DataChannelSyncFilter;
import org.apache.cayenne.RuntimeProperties;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.compiled.CompiledMapping;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * A former root of the DataChannel stack, now merged into {@link CayenneRuntime}. Each runtime created by
 * {@link org.apache.cayenne.CayenneRuntimeBuilder} is still a DataDomain, so that the code referencing DataDomain
 * keeps working until it is switched to CayenneRuntime.
 *
 * @deprecated merged into {@link CayenneRuntime}, use it instead
 */
@Deprecated(since = "6.0", forRemoval = true)
public class DataDomain extends CayenneRuntime {

    /**
     * @since 6.0
     */
    public DataDomain(
            Injector injector,
            CompiledMapping mapping,
            List<DatabaseHolder> databases,
            Map<String, String> databaseNamesByDataMapName,
            String defaultDatabaseName,
            DataRowStore snapshotCache,
            ObjectContextFactory contextFactory) {
        super(injector,
                mapping,
                databases,
                databaseNamesByDataMapName,
                defaultDatabaseName,
                snapshotCache,
                contextFactory);
    }

    /**
     * Returns <code>true</code> if the contexts produced by this runtime are using a shared DataRowStore. Returns
     * <code>false</code> if each DataContext would work with its own DataRowStore.
     *
     * @deprecated a setting of the contexts, see {@link DataContext#isUsingSharedSnapshotCache()}
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public boolean isSharedCacheEnabled() {
        return snapshotCache != null;
    }

    /**
     * Returns whether the contexts of this runtime validate objects before commit by default.
     *
     * @since 1.1
     * @deprecated a setting of the contexts, see {@link DataContext#isValidatingObjectsOnCommit()}
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public boolean isValidatingObjectsOnCommit() {
        return contextFactory instanceof DataContextFactory factory && factory.isValidatingObjectsOnCommit();
    }

    /**
     * Returns the snapshots cache shared by the DataContexts of this runtime, or null if the runtime runs with
     * per-DataContext caches.
     *
     * @deprecated the contexts that share the cache return it from their ObjectStore
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public DataRowStore getSharedSnapshotCache() {
        return snapshotCache;
    }

    /**
     * Returns the Database that handles the queries of a DataMap.
     *
     * @since 1.1
     * @deprecated use {@link CayenneRuntime#getDatabaseForDataMap(String)}
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public Database lookupDataNode(DataMap map) {
        Database database = getDatabaseForDataMap(map.getName());
        if (database == null) {
            throw new CayenneRuntimeException("No Database configured for DataMap '%s'"
                    + " and no default Database set", map.getName());
        }
        return database;
    }

    /**
     * @since 3.1
     * @deprecated the value is a setting of each DataContext, configured via the
     * {@link RuntimeProperties#MAX_ID_QUALIFIER_SIZE_PROPERTY} property
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public int getMaxIdQualifierSize() {
        return getInjector().getInstance(RuntimeProperties.class)
                .getInt(RuntimeProperties.MAX_ID_QUALIFIER_SIZE_PROPERTY, -1);
    }

    /**
     * Returns an unmodifiable list of query filters registered with this DataDomain. Filters are applied in reverse
     * order of their occurrence in the list, i.e. the last filter in the list is called first in the chain.
     *
     * @since 4.1
     * @deprecated the filter chain is internal to the runtime. Configure it via DI or
     * {@link #addQueryFilter(DataChannelQueryFilter)}
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public List<DataChannelQueryFilter> getQueryFilters() {
        return Collections.unmodifiableList(queryFilters);
    }

    /**
     * Returns an unmodifiable list of sync filters registered with this DataDomain. Filters are applied in reverse
     * order of their occurrence in the list, i.e. the last filter in the list is called first in the chain.
     *
     * @since 4.1
     * @deprecated the filter chain is internal to the runtime. Configure it via DI or
     * {@link #addSyncFilter(DataChannelSyncFilter)}
     */
    @Deprecated(since = "6.0", forRemoval = true)
    public List<DataChannelSyncFilter> getSyncFilters() {
        return Collections.unmodifiableList(syncFilters);
    }
}
