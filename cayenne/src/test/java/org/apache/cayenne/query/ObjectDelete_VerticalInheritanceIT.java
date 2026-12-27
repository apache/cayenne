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
import org.apache.cayenne.testdo.inheritance_vertical.IvRoot;
import org.apache.cayenne.testdo.inheritance_vertical.IvSub1;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.Types;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ObjectDelete_VerticalInheritanceIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.INHERITANCE_VERTICAL_PROJECT);

    private TableHelper tRoot;
    private TableHelper tSub1;
    private TableHelper tSub1Sub1;
    private TableHelper tSub2;

    @BeforeEach
    public void setUp() throws Exception {
        tRoot = env.table("IV_ROOT", "ID", "NAME", "DISCRIMINATOR")
                .setColumnTypes(Types.INTEGER, Types.VARCHAR, Types.VARCHAR);
        tSub1 = env.table("IV_SUB1", "ID", "SUB1_NAME");
        tSub1Sub1 = env.table("IV_SUB1_SUB1", "ID", "SUB1_SUB1_NAME");
        tSub2 = env.table("IV_SUB2", "ID", "SUB2_NAME");

        tRoot.insert(1, "r1", null)
                .insert(2, "s2", "IvSub1")
                .insert(3, "s3", "IvSub1")
                .insert(4, "ss4", "IvSub1Sub1")
                .insert(5, "s5", "IvSub2");
        tSub1.insert(2, "a").insert(3, "b").insert(4, "a");
        tSub1Sub1.insert(4, "x");
        tSub2.insert(5, "y");
    }

    private static List<Integer> ids(TableHelper table) throws Exception {
        return table.selectAll().stream().map(r -> ((Number) r[0]).intValue()).sorted().toList();
    }

    @Test
    public void rootEntity() throws Exception {
        assertEquals(5, ObjectDelete.of(IvRoot.class).update(env.context()));
        assertEquals(List.of(), ids(tRoot));
        assertEquals(List.of(), ids(tSub1));
        assertEquals(List.of(), ids(tSub1Sub1));
        assertEquals(List.of(), ids(tSub2));
    }

    @Test
    public void subEntity() throws Exception {
        assertEquals(2, ObjectDelete.parse("delete from IvSub1 where sub1Name = 'a'").update(env.context()));
        assertEquals(List.of(1, 3, 5), ids(tRoot));
        assertEquals(List.of(3), ids(tSub1));
        assertEquals(List.of(), ids(tSub1Sub1));
        assertEquals(List.of(5), ids(tSub2));
    }

    @Test
    public void subEntity_NoQualifier() throws Exception {
        assertEquals(3, ObjectDelete.of(IvSub1.class).update(env.context()));
        assertEquals(List.of(1, 5), ids(tRoot));
    }

    @Test
    public void objectsInContext() {
        DataContext context = env.context();
        IvRoot s2 = ObjectSelect.of(IvRoot.class).byId(2).selectOne(context);
        IvRoot s3 = ObjectSelect.of(IvRoot.class).byId(3).selectOne(context);

        ObjectDelete.of(IvRoot.class).byId(2).refreshContext().update(context);
        assertEquals(PersistenceState.TRANSIENT, s2.getPersistenceState());
        assertEquals(PersistenceState.COMMITTED, s3.getPersistenceState());
    }
}
