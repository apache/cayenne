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

import org.apache.cayenne.CayenneRuntimeBuilder;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.junit.jupiter.api.Assertions.*;

public class DataContextFactory_DedicatedCacheIT {

    // the shared snapshot cache is turned off, so each DataContext gets a cache of its own
    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.MULTI_TIER_PROJECT)
            .withBuilder(CayenneRuntimeBuilder::disableSharedCache);

    @Test
    public void createDataContextWithDedicatedCache() {

        DataContext c3 = (DataContext) env.runtime().newContext();

        assertNotNull(c3.getObjectStore().getDataRowCache());
        assertFalse(c3.isUsingSharedSnapshotCache());
        assertNotSame(
                c3.getObjectStore().getDataRowCache(),
                env.context().getObjectStore().getDataRowCache());
    }
}
