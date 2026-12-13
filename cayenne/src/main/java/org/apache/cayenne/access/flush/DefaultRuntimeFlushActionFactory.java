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

package org.apache.cayenne.access.flush;

import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.access.flush.operation.DbRowOpPlannerFactory;
import org.apache.cayenne.access.flush.operation.DeleteDbRowOpFactory;
import org.apache.cayenne.di.Inject;

/**
 * Factory that produces {@link DefaultRuntimeFlushAction}.
 *
 * @since 4.2
 */
public class DefaultRuntimeFlushActionFactory implements RuntimeFlushActionFactory {

    @Inject
    private DbRowOpPlannerFactory plannerFactory;

    @Inject
    private DeleteDbRowOpFactory deleteDbRowOpFactory;

    @Inject
    private ValueObjectTypeRegistry valueObjectTypeRegistry;

    @Override
    public RuntimeFlushAction createFlushAction(CayenneRuntime runtime) {
        return new DefaultRuntimeFlushAction(
                runtime,
                plannerFactory.createPlanner(runtime.getMapping()),
                deleteDbRowOpFactory,
                valueObjectTypeRegistry);
    }
}
