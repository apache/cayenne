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
package org.apache.cayenne.modeler.log;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ModelerLoggerTest {

    private List<String> lines;

    @BeforeEach
    public void captureLog() {
        lines = new ArrayList<>();
        ModelerLogFactory.setAppender((level, message) -> lines.add(message));
    }

    @AfterEach
    public void resetLog() {
        ModelerLogFactory.setAppender(null);
    }

    @Test
    public void sqlExceptionOnOneLine() {
        SQLException e = new SQLException("Communications link failure\n\nThe last packet was 0 ms ago.",
                new RuntimeException("middle", new ConnectException("Connection refused")));

        new ModelerLogger("test").warn("Connection failed.", e);

        assertEquals(1, lines.size());
        String line = lines.get(0);
        assertEquals(1, line.strip().lines().count());
        String expected = " Connection failed. Communications link failure The last packet was 0 ms ago.";
        assertTrue(line.strip().endsWith(expected), line);
    }

    @Test
    public void otherExceptionWithStack() {
        new ModelerLogger("test").info("failed", new IllegalStateException("boom"));

        assertTrue(lines.get(0).contains("at org.apache.cayenne.modeler.log.ModelerLoggerTest"), lines.get(0));
    }
}
