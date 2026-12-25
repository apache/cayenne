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

import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;

public record ObjAttributeEvent(
        Type type,
        ObjAttribute attribute,
        ObjEntity entity,
        String oldName) implements ModelEvent {

    public static ObjAttributeEvent ofAdd(ObjAttribute attribute, ObjEntity entity) {
        return new ObjAttributeEvent(Type.ADD, attribute, entity, null);
    }

    public static ObjAttributeEvent ofChange(ObjAttribute attribute, ObjEntity entity) {
        return new ObjAttributeEvent(Type.CHANGE, attribute, entity, null);
    }

    public static ObjAttributeEvent ofChange(ObjAttribute attribute, ObjEntity entity, String oldName) {
        return new ObjAttributeEvent(Type.CHANGE, attribute, entity, oldName);
    }

    public static ObjAttributeEvent ofRemove(ObjAttribute attribute, ObjEntity entity) {
        return new ObjAttributeEvent(Type.REMOVE, attribute, entity, null);
    }

    @Override
    public String newName() {
        return attribute.getName();
    }
}
