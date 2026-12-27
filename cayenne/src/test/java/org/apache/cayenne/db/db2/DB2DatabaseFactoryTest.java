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
package org.apache.cayenne.db.db2;

import org.apache.cayenne.unit.jdbc.TestConnection;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DB2DatabaseFactoryTest {

    @Test
    public void isLinuxUnixWindows() throws SQLException {
        assertTrue(isLinuxUnixWindows("DB2/LINUXX8664"));
        assertTrue(isLinuxUnixWindows("DB2/NT64"));

        // IBM i
        assertFalse(isLinuxUnixWindows("DB2 UDB for AS/400"));
        // z/OS
        assertFalse(isLinuxUnixWindows("DB2"));
        assertFalse(isLinuxUnixWindows(null));
    }

    private static boolean isLinuxUnixWindows(String productName) throws SQLException {
        return DB2DatabaseFactory.isLinuxUnixWindows(new TestConnection().databaseProductName(productName).getMetaData());
    }
}
