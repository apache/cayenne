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

import org.apache.cayenne.ObjectId;
import org.apache.cayenne.exp.ExpressionException;
import org.apache.cayenne.testdo.testmap.Artist;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class ObjectDelete_ParseTest {

    @Test
    public void noWhere() {
        assertEquals("delete from Artist", ObjectDelete.parse("delete from Artist").toQL());
    }

    @Test
    public void where() {
        assertEquals("delete from Artist where artistName like \"A%\"",
                ObjectDelete.parse("delete from Artist where artistName like $name", "A%").toQL());
    }

    @Test
    public void dbRoot() {
        assertEquals("delete from db:ARTIST where db:ARTIST_NAME = \"A\"",
                ObjectDelete.parse("delete from db:ARTIST where ARTIST_NAME = 'A'").toQL());
    }

    @Test
    public void toQLRoundTrip() {
        String ql = "delete from Artist where (artistName like \"A%\") and (dateOfBirth != null)";
        assertEquals(ql, ObjectDelete.parse(ql).toQL());
    }

    @Test
    public void namedParams() {
        String ql = "delete from Artist where artistName = $a and dateOfBirth = $b";
        assertEquals("delete from Artist where artistName = \"x\"", ObjectDelete.parse(ql, Map.of("a", "x")).toQL());
        assertEquals("delete from Artist", ObjectDelete.parse(ql, Map.of()).toQL());

        Map<String, Object> nullParam = new HashMap<>();
        nullParam.put("b", null);
        assertEquals("delete from Artist where dateOfBirth = null", ObjectDelete.parse(ql, nullParam).toQL());
    }

    @Test
    public void positionalParams() {
        String ql = "delete from Artist where artistName = $a and dateOfBirth = $b";
        assertThrows(ExpressionException.class, () -> ObjectDelete.parse(ql, "x"));
        assertThrows(ExpressionException.class, () -> ObjectDelete.parse(ql, "x", "y", "z"));
        assertEquals("delete from Artist where (artistName = $a) and (dateOfBirth = $b)",
                ObjectDelete.parse(ql).toQL());
    }

    @Test
    public void unsupportedClauses() {
        for (String ql : List.of(
                "from Artist",
                "select self from Artist",
                "delete Artist",
                "delete artistName from Artist",
                "delete from Artist having count(*) > 1",
                "delete from Artist order by artistName",
                "delete from Artist limit 5",
                "delete from Artist offset 5",
                "delete from Artist prefetch paintings")) {
            assertThrows(ExpressionException.class, () -> ObjectDelete.parse(ql), ql);
        }
    }

    @Test
    public void selectRejectsDelete() {
        assertThrows(ExpressionException.class, () -> ObjectSelect.parse("delete from Artist"));
    }

    @Test
    public void deleteIsContextualKeyword() {
        assertEquals("delete from delete where delete = 1",
                ObjectDelete.parse("delete from delete where delete = 1").toQL());
        assertEquals("from Artist where delete = 1", ObjectSelect.parse("from Artist where delete = 1").toQL());
    }

    @Test
    public void qualifierMethods() {
        assertEquals("delete from Artist where ((artistName = \"a\") and (artistName = \"b\")) or (artistName = \"c\")",
                ObjectDelete.of(Artist.class)
                        .where("artistName = $n", "a")
                        .and(Artist.ARTIST_NAME.eq("b"))
                        .or(Artist.ARTIST_NAME.eq("c"))
                        .toQL());

        assertEquals(ObjectSelect.of(Artist.class).byId(1).toQL(), selectQL(ObjectDelete.of(Artist.class).byId(1)));
        assertEquals(ObjectSelect.of(Artist.class).byIds(1, 2).toQL(),
                selectQL(ObjectDelete.of(Artist.class).byIds(1, 2)));
        assertEquals(ObjectSelect.of(Artist.class).byIds(List.of()).toQL(),
                selectQL(ObjectDelete.of(Artist.class).byIds(List.of())));

        ObjectId id = ObjectId.of("Artist", "ARTIST_ID", 5);
        assertEquals(ObjectSelect.of(Artist.class).byId(id).toQL(), selectQL(ObjectDelete.of(Artist.class).byId(id)));
    }

    private static String selectQL(ObjectDelete delete) {
        return delete.toQL().substring("delete ".length());
    }
}
