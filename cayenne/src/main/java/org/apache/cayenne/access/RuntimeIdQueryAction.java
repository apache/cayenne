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
import org.apache.cayenne.DataRow;
import org.apache.cayenne.FaultFailureException;
import org.apache.cayenne.ObjectContext;
import org.apache.cayenne.ObjectId;
import org.apache.cayenne.Persistent;
import org.apache.cayenne.exp.ExpressionFactory;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.access.lifecycle.LifecycleEventManager;

import java.util.List;

/**
 * Resolves an object by id at the root of the DataChannel stack. Converts a cached snapshot to an object when the
 * snapshot cache has one, and fetches the object from the database otherwise.
 * <p>
 * An internal action of {@link CayenneRuntime}, not intended to be used by the applications directly.
 *
 * @since 5.0
 */
public class RuntimeIdQueryAction {

    private final CayenneRuntime runtime;
    private final DataContext context;
    private final ObjectId id;

    public RuntimeIdQueryAction(CayenneRuntime runtime, ObjectContext context, ObjectId id) {

        if (!(context instanceof DataContext dataContext)) {
            throw new IllegalArgumentException("CayenneRuntime can only work with DataContext. "
                    + "Unsupported context type: " + context);
        }

        this.runtime = runtime;
        this.context = dataContext;
        this.id = id;
    }

    public Persistent execute() {

        // a temporary id without a replacement can't match anything in the database. Return null instead of failing
        // on query translation, so that the caller can report a fault failure (CAY-1651)
        if (id.isTemporary() && !id.isReplacementIdAttached()) {
            return null;
        }

        DataRow row = context.getObjectStore().getCachedSnapshot(id);
        return row != null ? objectFromCachedRow(row) : resolveFromDB();
    }

    /**
     * Converts a cached snapshot to an object without refreshing the object if it is already registered in the
     * context, as the cache has no newer state than the object itself.
     */
    private Persistent objectFromCachedRow(DataRow row) {

        // the entity is the requested entity. The snapshot may belong to one of its subentities, and the
        // resolver picks the right one from the snapshot
        CompiledEntity entity = runtime.getMapping().entity(id.getEntityName());
        List<Persistent> objects = new ObjectResolver(context, entity, false)
                .objectsFromDataRows(List.of(row));

        LifecycleEventManager postLoad = runtime.getLifecycleEventsManager().postLoad();
        if (postLoad.hasListeners()) {
            postLoad.onEvent(objects);
        }

        return objects.getFirst();
    }

    private Persistent resolveFromDB() {

        ObjectSelect<Persistent> query = ObjectSelect
                .of(Persistent.class)
                .entityName(id.getEntityName())
                .where(ExpressionFactory.matchAllDbExp(id.getIdSnapshot()));

        QueryContext execContext = new QueryContext(context, query, query.resolve(runtime.getMapping()),
                false);
        List<?> objects = QueryResults.firstList(runtime.onQuery(execContext));
        return switch (objects.size()) {
            case 0 -> null;
            case 1 -> (Persistent) objects.getFirst();
            default -> throw new FaultFailureException(
                    "Error resolving fault, more than one row exists in the database for ObjectId: " + id);
        };
    }
}
