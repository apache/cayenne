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
import org.apache.cayenne.RuntimeProperties;
import org.apache.cayenne.di.Injector;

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
    public DataDomain(Injector injector, boolean sharedCacheEnabled, boolean validatingObjectsOnCommit) {
        super(injector, sharedCacheEnabled, validatingObjectsOnCommit);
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
}
