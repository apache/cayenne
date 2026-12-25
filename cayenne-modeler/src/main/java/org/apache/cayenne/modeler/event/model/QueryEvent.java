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

package org.apache.cayenne.modeler.event.model;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.NamedQuery;

/**
 * @param dataMap DataMap that contains the query. May be null.
 */
public record QueryEvent(
        Type type,
        NamedQuery query,
        DataMap dataMap,
        String oldName) implements ModelEvent {

    public static QueryEvent ofAdd(NamedQuery query) {
        return new QueryEvent(Type.ADD, query, null, null);
    }

    public static QueryEvent ofAdd(NamedQuery query, DataMap dataMap) {
        return new QueryEvent(Type.ADD, query, dataMap, null);
    }

    public static QueryEvent ofChange(NamedQuery query) {
        return new QueryEvent(Type.CHANGE, query, null, null);
    }

    public static QueryEvent ofChange(NamedQuery query, String oldName) {
        return new QueryEvent(Type.CHANGE, query, null, oldName);
    }

    public static QueryEvent ofChange(NamedQuery query, String oldName, DataMap dataMap) {
        return new QueryEvent(Type.CHANGE, query, dataMap, oldName);
    }

    public static QueryEvent ofRemove(NamedQuery query) {
        return new QueryEvent(Type.REMOVE, query, null, null);
    }

    public static QueryEvent ofRemove(NamedQuery query, DataMap dataMap) {
        return new QueryEvent(Type.REMOVE, query, dataMap, null);
    }

    @Override
    public String newName() {
        return query.getName();
    }
}
