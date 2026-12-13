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

package org.apache.cayenne.dbsync;

import org.apache.cayenne.db.Dialects;
import org.apache.cayenne.dbsync.merge.factory.DefaultMergerTokenFactory;
import org.apache.cayenne.dbsync.merge.factory.MergerTokenFactory;
import org.apache.cayenne.dbsync.merge.factory.MergerTokenFactoryProvider;
import org.apache.cayenne.dbsync.merge.factory.MySQLMergerTokenFactory;
import org.apache.cayenne.di.Binder;
import org.apache.cayenne.di.MapBuilder;
import org.apache.cayenne.di.Module;

/**
 * @since 4.0
 */
public class DbSyncModule implements Module {

    /**
     * A DI container key for the Map&lt;String, MergerTokenFactory&gt; of the merger token factories by the SQL dialect
     * name (see {@link Dialects}).
     */
    public static final String MERGER_FACTORIES_MAP = "cayenne.dbsync.mergerfactories";

    public static MapBuilder<MergerTokenFactory> contributeMergerTokenFactories(Binder binder) {
        return binder.bindMap(MergerTokenFactory.class, MERGER_FACTORIES_MAP);
    }

    @Override
    public void configure(Binder binder) {

        // default and per dialect merger factories...
        binder.bind(MergerTokenFactory.class).to(DefaultMergerTokenFactory.class);
        contributeMergerTokenFactories(binder).put(Dialects.MYSQL, MySQLMergerTokenFactory.class);

        binder.bind(MergerTokenFactoryProvider.class).to(MergerTokenFactoryProvider.class);

    }
}
