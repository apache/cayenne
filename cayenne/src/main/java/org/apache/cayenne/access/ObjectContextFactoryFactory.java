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

/**
 * Creates the {@link ObjectContextFactory} of a runtime. Called by {@link CayenneRuntimeBuilder}, so that the factory
 * is created with the builder settings of the contexts. Bind a custom implementation in DI to customize the contexts
 * of the runtime.
 *
 * @since 6.0
 */
public interface ObjectContextFactoryFactory {

    /**
     * @param snapshotCache             the snapshot cache shared by the contexts, or null if the shared cache is
     *                                  turned off via {@link CayenneRuntimeBuilder#disableSharedCache()}. The cache is
     *                                  owned by the runtime
     * @param validatingObjectsOnCommit whether the contexts validate objects before commit, false if turned off via
     *                                  {@link CayenneRuntimeBuilder#disableValidationOnCommit()}
     */
    ObjectContextFactory create(DataRowStore snapshotCache, boolean validatingObjectsOnCommit);
}
