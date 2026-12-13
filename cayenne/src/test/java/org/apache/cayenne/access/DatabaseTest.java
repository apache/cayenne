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

import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.Dialects;
import org.apache.cayenne.db.JdbcPkGenerator;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.unit.db.TestDatabase;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

public class DatabaseTest {

    @Test
    public void name() {
        assertNull(TestDatabase.genericDatabase().getName());
        assertEquals("tst_name", TestDatabase.genericDatabase("tst_name").getName());
    }

    @Test
    public void dialect() {
        assertEquals(Dialects.GENERIC, TestDatabase.genericDatabase().getDialect());
    }

    @Test
    public void noDataSource() {
        assertNull(TestDatabase.genericDatabase().getDataSource());
    }

    @Test
    public void pkGenerator_Default() {
        assertInstanceOf(JdbcPkGenerator.class, TestDatabase.genericDatabase().getPkGenerator());
    }

    @Test
    public void pkGenerator_Custom() {
        PkGenerator custom = new JdbcPkGenerator();
        Database database = TestDatabase.genericDatabase(custom);
        assertSame(custom, database.getPkGenerator());
    }
}
