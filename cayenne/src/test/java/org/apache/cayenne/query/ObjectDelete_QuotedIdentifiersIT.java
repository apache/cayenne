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

import org.apache.cayenne.testdo.quotemap.QuoteAdress;
import org.apache.cayenne.testdo.quotemap.Quote_Person;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.apache.cayenne.access.DataContext;
import org.apache.cayenne.map.DeleteRule;
import org.apache.cayenne.map.ObjRelationship;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ObjectDelete_QuotedIdentifiersIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.QUOTED_IDENTIFIERS_PROJECT);

    @BeforeEach
    public void setUp() {
        DataContext context = env.context();
        for (String city : new String[]{"c1", "c2"}) {
            QuoteAdress address = context.newObject(QuoteAdress.class);
            address.setCity(city);

            Quote_Person person = context.newObject(Quote_Person.class);
            person.setName("p-" + city);
            person.setAddress_Rel(address);
        }
        context.commitChanges();
    }

    @Test
    public void relatedQualifier() {
        assertEquals(1, ObjectDelete.parse("delete from Quote_Person where address_Rel.city = 'c1'")
                .update(env.context()));
        assertEquals("p-c2", ObjectSelect.of(Quote_Person.class).selectOne(env.context()).getName());
    }

    // the qualifier uses the table changed by the rule, so this needs a temporary table
    @Test
    public void cascadeRule_TemporaryTables() {
        ObjRelationship person = person();
        DeleteRule rule = person.getDeleteRule();
        person.setDeleteRule(DeleteRule.CASCADE);
        env.recompile();
        try {
            assertEquals(1, ObjectDelete.parse("delete from QuoteAdress where person_Rel.name = 'p-c1'")
                    .update(env.context()));
            assertEquals("p-c2", ObjectSelect.of(Quote_Person.class).selectOne(env.context()).getName());
            assertEquals("c2", ObjectSelect.of(QuoteAdress.class).selectOne(env.context()).getCity());
        } finally {
            person.setDeleteRule(rule);
            env.recompile();
        }
    }

    private static ObjRelationship person() {
        return env.project().objEntity(env.mapping().entity(QuoteAdress.class)).getRelationship("person_Rel");
    }
}
