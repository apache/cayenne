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

package org.apache.cayenne;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

public class ObjectIdTest {

    @Test
    public void constructor() {
        ObjectId temp1 = ObjectId.of("e");
        assertEquals("e", temp1.getEntityName());
        assertTrue(temp1.isTemporary());
        assertNotNull(temp1.getKey());

        byte[] key = new byte[] { 1, 2, 3 };
        ObjectId temp2 = ObjectId.of("e1", key);
        assertEquals("e1", temp2.getEntityName());
        assertTrue(temp2.isTemporary());
        assertSame(key, temp2.getKey());
    }

    @Test
    public void tmpUnique() {
        int count = 800_000;
        Set<ObjectId> ids = IntStream.range(0, count)
                .parallel()
                .mapToObj(i -> ObjectId.of("e"))
                .collect(Collectors.toSet());
        assertEquals(count, ids.size());
    }

    @Test
    public void tmpCopyForAnotherEntity() {
        ObjectId id = ObjectId.of("e");
        ObjectId copy = ObjectId.of("e1", id);

        assertTrue(copy.isTemporary());
        assertEquals("e1", copy.getEntityName());
        assertNotEquals(id, copy);

        ObjectId copyBack = ObjectId.of("e", copy);
        assertEquals(id, copyBack);
        assertEquals(id.hashCode(), copyBack.hashCode());
    }

    @Test
    public void tmpKeyRoundTrip() {
        ObjectId id = ObjectId.of("e");
        assertEquals(8, id.getKey().length);

        ObjectId fromKey = ObjectId.of("e", id.getKey());
        assertEquals(id, fromKey);
        assertEquals(id.hashCode(), fromKey.hashCode());
    }

    @Test
    public void tmpUserKey() {
        ObjectId id1 = ObjectId.of("e", new byte[] {1, 2, 3});
        ObjectId id2 = ObjectId.of("e", new byte[] {1, 2, 3});

        assertEquals(id1, id2);
        assertEquals(id1.hashCode(), id2.hashCode());
        assertNotEquals(id1, ObjectId.of("e", new byte[] {1, 2, 4}));
        assertEquals(ObjectId.of("e1", id1), ObjectId.of("e1", id2));
    }

    @Test
    public void tmpToString() {
        assertNotEquals(ObjectId.of("e").toString(), ObjectId.of("e").toString());
        assertEquals("<ObjectId:e,TEMP:010203>", ObjectId.of("e", new byte[] {1, 2, 3}).toString());

        byte[] key8 = {0, 0, 0, 0, 0, 0, 0, (byte) 0xAB};
        assertEquals("<ObjectId:e,TEMP:00000000000000AB>", ObjectId.of("e", key8).toString());
    }

    @Test
    public void equalsTmoKey() {
        ObjectId oid1 = ObjectId.of("TE");
        assertEquals(oid1, oid1);
        assertEquals(oid1.hashCode(), oid1.hashCode());
    }

    @Test
    public void equalsSingleValueKeyStr() {
        ObjectId oid1 = ObjectId.of("T", "a", "b");
        ObjectId oid2 = ObjectId.of("T", "a", "b");
        assertEquals(oid1, oid2);
        assertEquals(oid1.hashCode(), oid2.hashCode());
    }

    @Test
    public void notEqualsSingleValueKeyStr() {
        ObjectId oid1 = ObjectId.of("T", "a", "a");
        ObjectId oid2 = ObjectId.of("T", "a", "b");
        assertNotEquals(oid1, oid2);
        assertNotEquals(oid1.hashCode(), oid2.hashCode());
    }

    @Test
    public void equalsSingleValueKeyNumeric() {
        ObjectId oid1 = ObjectId.of("T", "a", 42);
        ObjectId oid2 = ObjectId.of("T", "a", BigDecimal.valueOf(42));
        assertEquals(oid1, oid2);
        assertEquals(oid1.hashCode(), oid2.hashCode());
    }

    @Test
    public void notEqualsSingleValueKeyNumeric() {
        ObjectId oid1 = ObjectId.of("T", "a", 41);
        ObjectId oid2 = ObjectId.of("T", "a", BigDecimal.valueOf(42));
        assertNotEquals(oid1, oid2);
        assertNotEquals(oid1.hashCode(), oid2.hashCode());
    }

    @Test
    public void equalsCompoundKeyNoValues() {
        Map<String, Object> hm = new HashMap<>();
        ObjectId oid1 = ObjectId.of("T", hm);
        ObjectId oid2 = ObjectId.of("T", hm);
        assertEquals(oid1, oid2);
        assertEquals(oid1.hashCode(), oid2.hashCode());
    }

    @Test
    public void equalsSingleKeyFromMap() {
        String pknm = "xyzabc";

        Map<String, Object> hm1 = new HashMap<>();
        hm1.put(pknm, "123");

        Map<String, Object> hm2 = new HashMap<>();
        hm2.put(pknm, "123");

        ObjectId oid1 = ObjectId.of("T", hm1);
        ObjectId oid2 = ObjectId.of("T", hm2);
        assertEquals(oid1, oid2);
        assertEquals(oid1.hashCode(), oid2.hashCode());
    }

    /**
     * This is a test case reproducing conditions for the bug "8458963".
     */
    @Test
    public void notEqualsCompoundKey() {

        Map<String, Object> hm1 = new HashMap<>();
        hm1.put("key1", 1);
        hm1.put("key2", 11);

        Map<String, Object> hm2 = new HashMap<>();
        hm2.put("key1", 11);
        hm2.put("key2", 1);

        ObjectId ref = ObjectId.of("T", hm1);
        ObjectId oid = ObjectId.of("T", hm2);
        assertNotEquals(ref, oid);
    }

    /**
     * Multiple key objectId
     */
    @Test
    public void equalsCompoundKey1() {

        Map<String, Object> hm1 = new HashMap<>();
        hm1.put("key1", 1);
        hm1.put("key2", 2);

        Map<String, Object> hm2 = new HashMap<>();
        hm2.put("key1", 1);
        hm2.put("key2", 2);

        ObjectId ref = ObjectId.of("T", hm1);
        ObjectId oid = ObjectId.of("T", hm2);
        assertEquals(ref, oid);
        assertEquals(ref.hashCode(), oid.hashCode());
    }

    /**
     * Checks that hashCode works even if keys are inserted in the map in a
     * different order...
     */
    @Test
    public void equalsCompoundKey2() {

        // create maps with guaranteed iteration order
        Map<String, Object> hm1 = new LinkedHashMap<>();
        hm1.put("KEY1", 1);
        hm1.put("KEY2", 2);

        Map<String, Object> hm2 = new LinkedHashMap<>();
        // put same keys but in different order
        hm2.put("KEY2", 2);
        hm2.put("KEY1", 1);

        ObjectId ref = ObjectId.of("T", hm1);
        ObjectId oid = ObjectId.of("T", hm2);
        assertEquals(ref, oid);
        assertEquals(ref.hashCode(), oid.hashCode());
    }

    /**
     * Test different numeric types.
     */
    @Test
    public void equalsCompoundKey3() {

        // create maps with guaranteed iteration order
        Map<String, Object> hm1 = new LinkedHashMap<>();
        hm1.put("KEY1", 1);
        hm1.put("KEY2", 2);

        Map<String, Object> hm2 = new LinkedHashMap<>();
        // put same keys but in different order
        hm2.put("KEY2", new BigDecimal(2.00));
        hm2.put("KEY1", 1L);

        ObjectId ref = ObjectId.of("T", hm1);
        ObjectId oid = ObjectId.of("T", hm2);
        assertEquals(ref, oid);
        assertEquals(ref.hashCode(), oid.hashCode());
    }

    @Test
    public void equalsBinaryKey() {

        Map<String, Object> hm1 = new HashMap<>();
        hm1.put("key1", new byte[] { 3, 4, 10, -1 });

        Map<String, Object> hm2 = new HashMap<>();
        hm2.put("key1", new byte[] { 3, 4, 10, -1 });

        ObjectId ref = ObjectId.of("T", hm1);
        ObjectId oid = ObjectId.of("T", hm2);
        assertEquals(ref.hashCode(), oid.hashCode());
        assertEquals(ref, oid);
    }

    @Test
    public void equalsNull() {
        ObjectId o = ObjectId.of("T", "ARTIST_ID", 42);
        assertNotNull(o);
    }

    @Test
    public void idAsMapKey() {
        Map<ObjectId, Object> map = new HashMap<>();
        Object o1 = new Object();

        String pknm = "xyzabc";

        Map<String, Object> hm1 = new HashMap<>();
        hm1.put(pknm, "123");

        Map<String, Object> hm2 = new HashMap<>();
        hm2.put(pknm, "123");

        ObjectId oid1 = ObjectId.of("T", hm1);
        ObjectId oid2 = ObjectId.of("T", hm2);

        map.put(oid1, o1);
        assertSame(o1, map.get(oid2));
    }

    @Test
    public void notEqualTmpKey() {

        ObjectId oid1 = ObjectId.of("T1");
        ObjectId oid2 = ObjectId.of("T2");
        assertNotEquals(oid1, oid2);
    }

    @Test
    public void notEqualSingleValueKey() {

        Map<String, Object> hm1 = new HashMap<>();
        hm1.put("pk1", "123");

        Map<String, Object> hm2 = new HashMap<>();
        hm2.put("pk1", "124");

        ObjectId oid1 = ObjectId.of("T", hm1);
        ObjectId oid2 = ObjectId.of("T", hm2);
        assertNotEquals(oid1, oid2);
    }

    /**
     * Test different numeric types.
     */
    @Test
    public void equals8() {

        // create maps with guaranteed iteration order

        Map<String, Object> hm1 = new LinkedHashMap<>();
        hm1.put("KEY1", 1);
        hm1.put("KEY2", 2);

        Map<String, Object> hm2 = new LinkedHashMap<>();
        // put same keys but in different order
        hm2.put("KEY2", new BigDecimal(2.00));
        hm2.put("KEY1", 1L);

        ObjectId ref = ObjectId.of("T", hm1);
        ObjectId oid = ObjectId.of("T", hm2);
        assertEquals(ref, oid);
        assertEquals(ref.hashCode(), oid.hashCode());
    }

    @Test
    public void toStringMethod() {
        Map<String, Object> m1 = new HashMap<>();
        m1.put("a", "1");
        m1.put("b", "2");
        ObjectId i1 = ObjectId.of("e1", m1);

        Map<String, Object> m2 = new HashMap<>();
        m2.put("b", "2");
        m2.put("a", "1");

        ObjectId i2 = ObjectId.of("e1", m2);

        assertEquals(i1, i2);
        assertEquals(i1.toString(), i2.toString());
    }

    @Test
    public void toStringBinaryKey() {
        ObjectId i1 = ObjectId.of("E", "ID", new byte[]{1, 2, 10, -1});
        ObjectId i2 = ObjectId.of("E", "ID", new byte[]{1, 2, 10, -1});

        assertEquals("<ObjectId:E, ID=01020AFF>", i1.toString());
        assertEquals(i1, i2);
        assertEquals(i1.toString(), i2.toString());
    }

    @Test
    public void toStringCompoundBinaryKey() {
        Map<String, Object> m1 = new HashMap<>();
        m1.put("a", new byte[]{1, 2, 10, -1});
        m1.put("b", 5);
        ObjectId i1 = ObjectId.of("E", m1);

        Map<String, Object> m2 = new HashMap<>();
        m2.put("b", 5);
        m2.put("a", new byte[]{1, 2, 10, -1});
        ObjectId i2 = ObjectId.of("E", m2);

        assertEquals("<ObjectId:E, a=01020AFF, b=5>", i1.toString());
        assertEquals(i1, i2);
        assertEquals(i1.toString(), i2.toString());
    }

    @Test
    public void toStringLongBinaryKeyNotTruncated() {
        byte[] k1 = new byte[40];
        byte[] k2 = new byte[40];
        k2[39] = 1;

        ObjectId i1 = ObjectId.of("E", "ID", k1);
        ObjectId i2 = ObjectId.of("E", "ID", k2);

        assertNotEquals(i1, i2);
        assertNotEquals(i1.toString(), i2.toString());
    }
}
