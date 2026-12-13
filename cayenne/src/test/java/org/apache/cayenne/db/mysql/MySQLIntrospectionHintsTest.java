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

package org.apache.cayenne.db.mysql;

import org.apache.cayenne.db.JdbcColumnType;
import org.junit.jupiter.api.Test;

import java.sql.Types;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class MySQLIntrospectionHintsTest {

    private static final MySQLIntrospectionHints HINTS = new MySQLIntrospectionHints();

    @Test
    public void json() {
        // reported as CHAR by the 5.x drivers, as LONGVARCHAR by the current ones
        assertEquals(new JdbcColumnType("JSON", Types.LONGVARCHAR, 0, -1),
                HINTS.translateColumnType(new JdbcColumnType("JSON", Types.CHAR, 0, -1)));
    }

    @Test
    public void fractionalSeconds() {
        // the metadata the MySQL driver reports for TIME, TIME(3), TIMESTAMP, TIMESTAMP(6)
        assertEquals(new JdbcColumnType("TIME", Types.TIME, -1, 0),
                HINTS.translateColumnType(new JdbcColumnType("TIME", Types.TIME, 8, -1)));
        assertEquals(new JdbcColumnType("TIME", Types.TIME, -1, 3),
                HINTS.translateColumnType(new JdbcColumnType("TIME", Types.TIME, 12, -1)));
        assertEquals(new JdbcColumnType("TIMESTAMP", Types.TIMESTAMP, -1, 0),
                HINTS.translateColumnType(new JdbcColumnType("TIMESTAMP", Types.TIMESTAMP, 19, -1)));
        assertEquals(new JdbcColumnType("TIMESTAMP", Types.TIMESTAMP, -1, 6),
                HINTS.translateColumnType(new JdbcColumnType("TIMESTAMP", Types.TIMESTAMP, 26, -1)));
    }

    @Test
    public void unsignedInt() {
        assertEquals(new JdbcColumnType("INT UNSIGNED", Types.BIGINT, 10, -1),
                HINTS.translateColumnType(new JdbcColumnType("INT UNSIGNED", Types.INTEGER, 10, -1)));

        JdbcColumnType bigint = new JdbcColumnType("BIGINT UNSIGNED", Types.BIGINT, 20, -1);
        assertEquals(bigint, HINTS.translateColumnType(bigint));
    }
}
