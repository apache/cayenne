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
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.cache.MockQueryCache;
import org.apache.cayenne.cache.QueryCache;
import org.apache.cayenne.cache.QueryCacheEntryFactory;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.query.QueryCacheStrategy;
import org.apache.cayenne.testdo.testmap.Painting;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.apache.cayenne.tx.TransactionFactory;
import org.apache.cayenne.tx.TransactionManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

public class RuntimeQueryActionIT {

    static QueryCache testQQ = new MockQueryCache() {

        @Override
        public List<?> get(String cacheKey, String cacheGroup, QueryCacheEntryFactory factory) {
            factory.createObject();
            return null;
        }

        @SuppressWarnings("all")
        @Override
        public void put(String cacheKey, String cacheGroup, List results) {
            // no-op
        }
    };

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT)
            .withExtraModules(b -> b.bind(QueryCache.class).toInstance(testQQ));

    @Test
    public void cachedQuery() {

        CayenneRuntime domain = env.runtime();

        Painting p = env.context().newObject(Painting.class);
        p.setPaintingTitle("sample");

        ObjectSelect<Painting> query = ObjectSelect.of(Painting.class)
                .prefetch(Painting.GALLERY.disjoint())
                .prefetch(Painting.ARTIST.disjoint())
                .orderBy(Painting.PAINTING_TITLE.asc())
                .cacheStrategy(QueryCacheStrategy.SHARED_CACHE)
                .pageSize(5);


        QueryContext context = new QueryContext(env.context(), query, query.resolve(domain.getMapping()),
                false);
        new RuntimeQueryAction(
                domain,
                domain.getInjector().getInstance(TransactionManager.class),
                domain.getInjector().getInstance(TransactionFactory.class),
                domain.getInjector().getInstance(ValueObjectTypeRegistry.class),
                context).execute();
    }

}
