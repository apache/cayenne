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
import org.apache.cayenne.map.DeleteRule;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.test.jdbc.TableHelper;
import org.apache.cayenne.testdo.reflexive.Reflexive;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.Types;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ObjectDelete_CascadeCycleIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.REFLEXIVE_PROJECT);

    private TableHelper tReflexive;
    private DeleteRule childrenRule;

    @BeforeEach
    public void setUp() throws Exception {
        childrenRule = children().getDeleteRule();
        children().setDeleteRule(DeleteRule.CASCADE);
        env.recompile();

        tReflexive = env.table("REFLEXIVE", "ID", "NAME", "PARENT_ID")
                .setColumnTypes(Types.INTEGER, Types.VARCHAR, Types.INTEGER);

        // 1 -> 2 -> 3 -> 4, 1 -> 5, 6 -> 7
        tReflexive.insert(1, "n1", null)
                .insert(2, "n2", 1)
                .insert(3, "n3", 2)
                .insert(4, "n4", 3)
                .insert(5, "n5", 1)
                .insert(6, "n6", null)
                .insert(7, "n7", 6);
    }

    @AfterEach
    public void tearDown() throws Exception {
        // MySQL can't delete all the rows of a self-referencing table at once
        tReflexive.update().set("PARENT_ID", null, Types.INTEGER).execute();

        children().setDeleteRule(childrenRule);
        env.recompile();
    }

    private static ObjRelationship children() {
        return env.project().objEntity(env.mapping().entity(Reflexive.class)).getRelationship("children");
    }

    private List<Integer> ids() throws Exception {
        return tReflexive.selectAll().stream().map(r -> ((Number) r[0]).intValue()).sorted().toList();
    }

    @Test
    public void deepTree() throws Exception {
        assertEquals(1, ObjectDelete.of(Reflexive.class).where(Reflexive.NAME.eq("n1")).update(env.context()));
        assertEquals(List.of(6, 7), ids());
    }

    @Test
    public void middleOfTree() throws Exception {
        assertEquals(1, ObjectDelete.of(Reflexive.class).where(Reflexive.NAME.eq("n3")).update(env.context()));
        assertEquals(List.of(1, 2, 5, 6, 7), ids());
    }

    // some of the roots are also related to other roots
    @Test
    public void overlappingRoots() throws Exception {
        assertEquals(3, ObjectDelete.of(Reflexive.class)
                .where(Reflexive.NAME.in("n1", "n2", "n7"))
                .update(env.context()));
        assertEquals(List.of(6), ids());
    }

    @Test
    public void closedCycle() throws Exception {
        tReflexive.update().set("PARENT_ID", 4).where("ID", 1).execute();
        assertEquals(1, ObjectDelete.of(Reflexive.class).where(Reflexive.NAME.eq("n2")).update(env.context()));
        assertEquals(List.of(6, 7), ids());
    }

    @Test
    public void objectsInContext() {
        DataContext context = env.context();
        List<Reflexive> objects = ObjectSelect.of(Reflexive.class).orderBy(Reflexive.NAME.asc()).select(context);

        ObjectDelete.of(Reflexive.class).where(Reflexive.NAME.eq("n2")).refreshContext().update(context);
        assertEquals(PersistenceState.COMMITTED, objects.get(0).getPersistenceState());
        assertEquals(PersistenceState.TRANSIENT, objects.get(1).getPersistenceState());
        assertEquals(PersistenceState.TRANSIENT, objects.get(3).getPersistenceState());
        assertEquals(PersistenceState.COMMITTED, objects.get(4).getPersistenceState());
    }
}
