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

import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.project.Project;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ModelEventTest {

    @Test
    public void type() {
        ObjEntity entity = new ObjEntity("n");
        assertEquals(ModelEvent.Type.ADD, ObjEntityEvent.ofAdd(entity).type());
        assertEquals(ModelEvent.Type.CHANGE, ObjEntityEvent.ofChange(entity).type());
        assertEquals(ModelEvent.Type.REMOVE, ObjEntityEvent.ofRemove(entity).type());
    }

    @Test
    public void noNameChange() {
        ModelEvent event = ObjEntityEvent.ofChange(new ObjEntity("someName"));
        assertEquals("someName", event.newName());
        assertNull(event.oldName());
        assertFalse(event.isNameChange());
    }

    @Test
    public void sameName() {
        ModelEvent event = ObjEntityEvent.ofChange(new ObjEntity("someName"), "someName");
        assertFalse(event.isNameChange());
    }

    @Test
    public void nameChange() {
        ModelEvent event = ObjEntityEvent.ofChange(new ObjEntity("someName"), "someOldName");
        assertEquals("someName", event.newName());
        assertEquals("someOldName", event.oldName());
        assertTrue(event.isNameChange());
    }

    @Test
    public void projectHasNoName() {
        ModelEvent event = ProjectEvent.ofChange(new Project());
        assertNull(event.newName());
        assertNull(event.oldName());
        assertFalse(event.isNameChange());
    }
}
