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

package org.apache.cayenne.db.oracle;

import org.apache.cayenne.db.JdbcColumnType;
import org.junit.jupiter.api.Test;

import java.sql.Types;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class OracleIntrospectionHintsTest {

    private static final OracleIntrospectionHints HINTS = new OracleIntrospectionHints();

    @Test
    public void integerNumber() {
        // the metadata the Oracle driver reports for NUMBER(9), NUMBER(10), NUMBER(18)
        assertEquals(type(Types.INTEGER, -1, -1), HINTS.translateColumnType(type(Types.NUMERIC, 9, 0)));
        assertEquals(type(Types.BIGINT, -1, -1), HINTS.translateColumnType(type(Types.NUMERIC, 10, 0)));
        assertEquals(type(Types.BIGINT, -1, -1), HINTS.translateColumnType(type(Types.NUMERIC, 18, 0)));
    }

    @Test
    public void nonIntegerNumber() {
        // NUMBER(19) may overflow a long, NUMBER(5, 2) and NUMBER(9, -2) are not ints, NUMBER holds decimals
        for (JdbcColumnType reported : new JdbcColumnType[]{
                type(Types.NUMERIC, 19, 0),
                type(Types.NUMERIC, 5, 2),
                type(Types.NUMERIC, 9, -2),
                type(Types.NUMERIC, 0, -127)}) {
            assertEquals(reported, HINTS.translateColumnType(reported));
        }
    }

    private static JdbcColumnType type(int dataType, int columnSize, int decimalDigits) {
        return new JdbcColumnType("NUMBER", dataType, columnSize, decimalDigits);
    }
}
