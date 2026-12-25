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
package org.apache.cayenne.ql;

import org.apache.cayenne.exp.ExpressionException;
import org.apache.cayenne.exp.ExpressionFactory;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class ParsedObjectDeleteTest {

    @Test
    public void entityRoot() {
        ParsedObjectDelete delete = ParsedObjectDelete.parseUnbound("delete from Artist where artistName = $name");

        assertEquals("Artist", delete.getEntityName());
        assertNull(delete.getDbEntityName());
        assertFalse(delete.isDbQuery());
        assertEquals(ExpressionFactory.exp("artistName = $name"), delete.getWhere());
    }

    @Test
    public void entityRoot_NoWhere() {
        assertNull(ParsedObjectDelete.parseUnbound("delete from Artist").getWhere());
    }

    @Test
    public void dbRoot() {
        ParsedObjectDelete delete = ParsedObjectDelete.parseUnbound("delete from db:ARTIST where NAME = 'a'");

        assertNull(delete.getEntityName());
        assertEquals("ARTIST", delete.getDbEntityName());
        assertTrue(delete.isDbQuery());
        assertEquals(ExpressionFactory.exp("db:NAME = 'a'"), delete.getWhere());
    }

    @Test
    public void parse_PrunesMissingParameters() {
        ParsedObjectDelete delete = ParsedObjectDelete.parse(
                "delete from Artist where artistName = $name and dateOfBirth = $date",
                Map.of("name", "a"));
        assertEquals(ExpressionFactory.exp("artistName = 'a'"), delete.getWhere());
    }

    @Test
    public void parse_NullParameters() {
        NullPointerException e = assertThrows(
                NullPointerException.class,
                () -> ParsedObjectDelete.parse("delete from Artist", (Map<String, ?>) null));
        assertTrue(e.getMessage().contains("parseUnbound"), e.getMessage());
    }

    @Test
    public void parseUnbound_Invalid() {
        assertThrows(ExpressionException.class, () -> ParsedObjectDelete.parseUnbound("from Artist"));
        assertThrows(ExpressionException.class, () -> ParsedObjectDelete.parseUnbound("delete from Artist where"));
    }
}
