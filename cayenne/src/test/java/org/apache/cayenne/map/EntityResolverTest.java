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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

public class EntityResolverTest {

    @Test
    public void lookup_ObjectsAddedToDataMap() {
        DataMap map = new DataMap("m");
        EntityResolver resolver = new EntityResolver(List.of(map));
        assertNull(resolver.getDbEntity("ARTIST"));

        DbEntity dbEntity = new DbEntity("ARTIST");
        ObjEntity objEntity = new ObjEntity("Artist");
        Procedure procedure = new Procedure("proc");
        Embeddable embeddable = new Embeddable("test.Address");
        NamedQuery query = new NamedSQLQuery();
        query.setName("q");

        map.addDbEntity(dbEntity);
        assertSame(dbEntity, resolver.getDbEntity("ARTIST"));

        map.addObjEntity(objEntity);
        assertSame(objEntity, resolver.getObjEntity("Artist"));
        assertNotNull(resolver.getInheritanceTree("Artist"));

        map.addProcedure(procedure);
        assertSame(procedure, resolver.getProcedure("proc"));

        map.addEmbeddable(embeddable);
        assertSame(embeddable, resolver.getEmbeddable("test.Address"));

        map.addNamedQuery(query);
        assertSame(query, resolver.getNamedQuery("q"));
    }

    @Test
    public void lookup_NoSuchObject_KeepsCache() {
        int[] refreshes = new int[1];
        EntityResolver resolver = new EntityResolver(List.of(new DataMap("m"))) {
            @Override
            public void refreshMappingCache() {
                refreshes[0]++;
                super.refreshMappingCache();
            }
        };
        refreshes[0] = 0;

        assertNull(resolver.getDbEntity("X"));
        assertNull(resolver.getObjEntity("X"));
        assertNull(resolver.getObjEntity((String) null));
        assertNull(resolver.getInheritanceTree("X"));
        assertNull(resolver.getProcedure("X"));
        assertNull(resolver.getEmbeddable("X"));
        assertNull(resolver.getNamedQuery("X"));
        assertEquals(0, refreshes[0]);
    }
}
