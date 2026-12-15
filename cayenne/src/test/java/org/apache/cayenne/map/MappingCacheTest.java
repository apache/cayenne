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
package org.apache.cayenne.map;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class MappingCacheTest {

    @Test
    public void collectionsNoMaps() {
        MappingCache cache = new MappingCache(List.of());

        assertTrue(cache.getDbEntities().isEmpty());
        assertTrue(cache.getObjEntities().isEmpty());
        assertTrue(cache.getProcedures().isEmpty());
        assertTrue(cache.getNamedQueries().isEmpty());
        assertTrue(cache.getEmbeddables().isEmpty());
    }

    @Test
    public void collectionsMultipleMaps() {
        DataMap m1 = new DataMap("m1");
        DataMap m2 = new DataMap("m2");

        DbEntity db1 = new DbEntity("db1");
        DbEntity db2 = new DbEntity("db2");
        m1.addDbEntity(db1);
        m2.addDbEntity(db2);

        ObjEntity o1 = new ObjEntity("o1");
        ObjEntity o2 = new ObjEntity("o2");
        m1.addObjEntity(o1);
        m2.addObjEntity(o2);

        Procedure p1 = new Procedure("p1");
        Procedure p2 = new Procedure("p2");
        m1.addProcedure(p1);
        m2.addProcedure(p2);

        Embeddable e1 = new Embeddable("e1");
        Embeddable e2 = new Embeddable("e2");
        m1.addEmbeddable(e1);
        m2.addEmbeddable(e2);

        MappingCache cache = new MappingCache(List.of(m1, m2));

        assertEquals(List.of(db1, db2), cache.getDbEntities());
        assertEquals(List.of(o1, o2), cache.getObjEntities());
        assertEquals(List.of(p1, p2), cache.getProcedures());
        assertEquals(List.of(e1, e2), cache.getEmbeddables());
    }

    @Test
    public void collectionsContains() {
        DataMap m1 = new DataMap("m1");
        DataMap m2 = new DataMap("m2");

        DbEntity db1 = new DbEntity("db1");
        DbEntity db2 = new DbEntity("db2");
        m1.addDbEntity(db1);
        m2.addDbEntity(db2);

        MappingCache cache = new MappingCache(List.of(m1, m2));

        assertTrue(cache.getDbEntities().contains(db1));
        assertTrue(cache.getDbEntities().contains(db2));
        assertFalse(cache.getDbEntities().contains(new DbEntity("db3")));
    }

    @Test
    public void collectionsReflectDataMapChanges() {
        DataMap m1 = new DataMap("m1");
        DataMap m2 = new DataMap("m2");
        MappingCache cache = new MappingCache(List.of(m1, m2));
        assertTrue(cache.getDbEntities().isEmpty());

        DbEntity db1 = new DbEntity("db1");
        m2.addDbEntity(db1);
        assertEquals(List.of(db1), cache.getDbEntities());

        m2.removeDbEntity("db1");
        assertTrue(cache.getDbEntities().isEmpty());
    }
}
