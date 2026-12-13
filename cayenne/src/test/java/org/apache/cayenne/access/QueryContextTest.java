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


package org.apache.cayenne.access;

import org.apache.cayenne.DataRow;
import org.apache.cayenne.MockDataChannel;
import org.apache.cayenne.ObjectContext;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.map.compiled.TestMappings;
import org.apache.cayenne.query.SQLQuery;
import org.apache.cayenne.query.resolved.ResolvedQuery;
import org.apache.cayenne.query.resolved.ResolvedSQL;
import org.apache.cayenne.unit.db.TestDatabase;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class QueryContextTest {

    private static QueryContext newContext(boolean iteratedResult) {
        return new QueryContext(null, null, ResolvedSQL.raw("SELECT 1"), iteratedResult);
    }

    private static StatementContext newStatementContext(String sql) {
        return new StatementContext(ResolvedSQL.raw(sql), TestMappings.empty());
    }

    @Test
    public void queryAndResolvedQuery() {
        SQLQuery<DataRow> query = SQLQuery.of("SELECT 1");
        ResolvedQuery resolved = query.resolve(TestMappings.empty());
        ObjectContext objectContext = DataContext.builder(new MockDataChannel()).build();

        QueryContext context = new QueryContext(objectContext, query, resolved, true);

        assertSame(objectContext, context.getContext());
        assertSame(query, context.getQuery());
        assertSame(resolved, context.getResolvedQuery());
        assertTrue(context.isIteratedResult());
        assertFalse(context.isExclusiveConnection());
        assertTrue(context.getStatementContexts().isEmpty());
    }

    @Test
    public void addStatementContext() {
        Database database = TestDatabase.genericDatabase("n1");
        QueryContext context = newContext(false);
        StatementContext statementContext = newStatementContext("SELECT 1");

        context.addStatementContext(database, statementContext);

        assertFalse(statementContext.isIteratedResult());
        assertFalse(statementContext.isExclusiveConnection());
        assertEquals(Map.of(database, List.of(statementContext)), context.getStatementContexts());
    }

    @Test
    public void addedStatementsGetOperationFlags() {
        Database database = TestDatabase.genericDatabase("n1");
        QueryContext context = newContext(true);

        StatementContext before = newStatementContext("1");
        context.addStatementContext(database, before);
        assertTrue(before.isIteratedResult());
        assertFalse(before.isExclusiveConnection());

        // the flag reaches both the statements added before and after it is set
        context.setExclusiveConnection(true);
        StatementContext after = newStatementContext("2");
        context.addStatementContext(database, after);
        assertTrue(before.isExclusiveConnection());
        assertTrue(after.isExclusiveConnection());
        assertTrue(after.isIteratedResult());
    }

    @Test
    public void statementsGroupedByNodeInOrder() {
        Database n1 = TestDatabase.genericDatabase("n1");
        Database n2 = TestDatabase.genericDatabase("n2");
        QueryContext context = newContext(false);

        StatementContext s1 = newStatementContext("1");
        StatementContext s2 = newStatementContext("2");
        StatementContext s3 = newStatementContext("3");
        context.addStatementContext(n2, s1);
        context.addStatementContext(n1, s2);
        context.addStatementContext(n2, s3);

        Map<Database, List<StatementContext>> byDatabase = context.getStatementContexts();
        assertEquals(List.of(n2, n1), List.copyOf(byDatabase.keySet()));
        assertEquals(List.of(s1, s3), byDatabase.get(n2));
        assertEquals(List.of(s2), byDatabase.get(n1));
    }

    @Test
    public void clearStatementContexts() {
        QueryContext context = newContext(false);
        context.addStatementContext(TestDatabase.genericDatabase("n1"), newStatementContext("1"));

        context.clearStatementContexts();

        assertTrue(context.getStatementContexts().isEmpty());
    }
}
