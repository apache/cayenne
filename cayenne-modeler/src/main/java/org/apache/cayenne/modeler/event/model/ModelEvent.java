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

import java.util.Objects;

/**
 * A change of a project object.
 */
public sealed interface ModelEvent permits
        DataMapEvent,
        DbAttributeEvent,
        DbEntityEvent,
        DbRelationshipEvent,
        EmbeddableAttributeEvent,
        EmbeddableEvent,
        ObjAttributeEvent,
        ObjEntityEvent,
        ObjRelationshipEvent,
        ProcedureEvent,
        ProcedureParameterEvent,
        ProjectEvent,
        QueryEvent {

    enum Type {
        CHANGE, ADD, REMOVE
    }

    Type type();

    /**
     * Returns the previous name of the object if the event records a rename, or null otherwise.
     */
    String oldName();

    /**
     * Returns the current name of the object, or null if it has no name.
     */
    String newName();

    default boolean isNameChange() {
        return oldName() != null && !Objects.equals(oldName(), newName());
    }
}
