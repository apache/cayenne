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

package org.apache.cayenne.db.postgres;

import org.apache.cayenne.db.JdbcColumnType;
import org.junit.jupiter.api.Test;

import java.sql.Types;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class PostgresIntrospectionHintsTest {

    private static final PostgresIntrospectionHints HINTS = new PostgresIntrospectionHints();

    @Test
    public void bytea() {
        assertEquals(new JdbcColumnType("bytea", Types.LONGVARBINARY, Integer.MAX_VALUE, -1),
                HINTS.translateColumnType(new JdbcColumnType("bytea", Types.BINARY, Integer.MAX_VALUE, -1)));
    }

    @Test
    public void oid() {
        assertEquals(new JdbcColumnType("oid", Types.BLOB, 10, -1),
                HINTS.translateColumnType(new JdbcColumnType("oid", Types.BIGINT, 10, -1)));
    }

    @Test
    public void text() {
        // the driver reports a bogus huge length for "text"; it must become an unconstrained VARCHAR
        assertEquals(new JdbcColumnType("text", Types.VARCHAR, -1, -1),
                HINTS.translateColumnType(new JdbcColumnType("text", Types.VARCHAR, Integer.MAX_VALUE, -1)));
    }

    @Test
    public void other() {
        JdbcColumnType reported = new JdbcColumnType("varchar", Types.VARCHAR, 10, -1);
        assertEquals(reported, HINTS.translateColumnType(reported));
    }
}
