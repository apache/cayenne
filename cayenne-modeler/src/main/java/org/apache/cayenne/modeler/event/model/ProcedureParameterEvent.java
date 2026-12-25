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

import org.apache.cayenne.map.ProcedureParameter;

public record ProcedureParameterEvent(Type type, ProcedureParameter parameter, String oldName) implements ModelEvent {

    public static ProcedureParameterEvent ofAdd(ProcedureParameter parameter) {
        return new ProcedureParameterEvent(Type.ADD, parameter, null);
    }

    public static ProcedureParameterEvent ofChange(ProcedureParameter parameter) {
        return new ProcedureParameterEvent(Type.CHANGE, parameter, null);
    }

    public static ProcedureParameterEvent ofChange(ProcedureParameter parameter, String oldName) {
        return new ProcedureParameterEvent(Type.CHANGE, parameter, oldName);
    }

    public static ProcedureParameterEvent ofRemove(ProcedureParameter parameter) {
        return new ProcedureParameterEvent(Type.REMOVE, parameter, null);
    }

    @Override
    public String newName() {
        return parameter.getName();
    }
}
