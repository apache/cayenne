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

import org.apache.cayenne.PersistenceState;
import org.apache.cayenne.access.DataContext;
import org.apache.cayenne.test.jdbc.TableHelper;
import org.apache.cayenne.testdo.compound.CompoundPkTestEntity;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ObjectDelete_CompoundPkIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.COMPOUND_PROJECT);

    @Test
    public void byId() throws Exception {
        TableHelper table = env.table("COMPOUND_PK_TEST", "KEY1", "KEY2", "NAME");
        table.insert("a", "1", "n1").insert("a", "2", "n2").insert("b", "1", "n3");

        DataContext context = env.context();
        Map<String, String> id = Map.of("KEY1", "a", "KEY2", "2");
        CompoundPkTestEntity deleted = ObjectSelect.of(CompoundPkTestEntity.class).byId(id).selectOne(context);
        CompoundPkTestEntity other = ObjectSelect.of(CompoundPkTestEntity.class)
                .where(CompoundPkTestEntity.NAME.eq("n1"))
                .selectOne(context);

        assertEquals(1, ObjectDelete.of(CompoundPkTestEntity.class).byId(id).refreshContext().update(context));
        assertEquals(2, table.getRowCount());
        assertEquals(PersistenceState.TRANSIENT, deleted.getPersistenceState());
        assertEquals(PersistenceState.COMMITTED, other.getPersistenceState());
    }
}
