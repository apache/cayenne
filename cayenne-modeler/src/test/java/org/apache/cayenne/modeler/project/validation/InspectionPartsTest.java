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

package org.apache.cayenne.modeler.project.validation;

import org.apache.cayenne.modeler.event.display.EditorPart;
import org.apache.cayenne.projecttools.validation.Inspection;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class InspectionPartsTest {

    @Test
    public void partOf() {
        assertEquals(EditorPart.NAME, InspectionParts.partOf(Inspection.OBJ_ENTITY_NO_NAME));
        assertEquals(EditorPart.DB_MAPPING, InspectionParts.partOf(Inspection.OBJ_ATTRIBUTE_INVALID_MAPPING));
        assertNull(InspectionParts.partOf(Inspection.DB_RELATIONSHIP_NO_JOINS));
        assertNull(InspectionParts.partOf(null));
    }
}
