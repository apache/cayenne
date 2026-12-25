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
package org.apache.cayenne.dba.mysql;

import org.junit.jupiter.api.Test;

import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class MySQLSnifferTest {

    @Test
    public void streamingFetchSize() throws SQLException {
        assertEquals(Integer.MIN_VALUE, streamingFetchSize("MySQL Connector/J"));
        assertEquals(Integer.MIN_VALUE, streamingFetchSize(null));

        // the MariaDB driver doesn't accept a negative value
        assertEquals(100, streamingFetchSize("MariaDB Connector/J"));
    }

    private static int streamingFetchSize(String driverName) throws SQLException {
        DatabaseMetaData md = mock(DatabaseMetaData.class);
        when(md.getDriverName()).thenReturn(driverName);
        return MySQLSniffer.streamingFetchSize(md);
    }
}
