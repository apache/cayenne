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

package org.apache.cayenne.query;

import org.apache.cayenne.test.jdbc.TableHelper;
import org.apache.cayenne.testdo.inheritance_people.Employee;
import org.apache.cayenne.testdo.inheritance_people.Manager;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class ObjectDelete_SingleTableInheritanceIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.PEOPLE_PROJECT);

    private TableHelper tPerson;
    private TableHelper tNotes;

    @BeforeEach
    public void setUp() throws Exception {
        tPerson = env.table("PERSON", "PERSON_ID", "NAME", "PERSON_TYPE");
        tNotes = env.table("PERSON_NOTES", "ID", "PERSON_ID");
        tPerson.insert(1, "e1", "EE").insert(2, "m2", "EM").insert(3, "c3", "C");
        tNotes.insert(1, 1).insert(2, 2).insert(3, 3);
    }

    private List<Integer> people() throws Exception {
        return tPerson.selectAll().stream().map(r -> ((Number) r[0]).intValue()).sorted().toList();
    }

    @Test
    public void subclassesAreDeleted() throws Exception {
        assertEquals(2, ObjectDelete.of(Employee.class).update(env.context()));
        assertEquals(List.of(3), people());
    }

    @Test
    public void onlySubclassIsDeleted() throws Exception {
        assertEquals(1, ObjectDelete.of(Manager.class).update(env.context()));
        assertEquals(List.of(1, 3), people());

        // the "Nullify" rule is only applied to the related rows
        for (Object[] note : tNotes.selectAll()) {
            int id = ((Number) note[0]).intValue();
            if (id == 2) {
                assertNull(note[1]);
            } else {
                assertEquals(id, ((Number) note[1]).intValue());
            }
        }
    }
}
