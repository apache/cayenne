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

import org.apache.cayenne.exp.path.CayennePath;
import org.junit.jupiter.api.Test;

import java.sql.Types;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

public class ObjAttributeTest {

    @Test
    public void dbAttribute() {
        ObjAttribute attribute = new ObjAttribute("a1");

        DbAttribute dbAttr = new DbAttribute("tst_name", Types.INTEGER, null);
        attribute.setDbAttributePath(dbAttr.getName());
        assertEquals(dbAttr.getName(), attribute.getDbAttributeName());
    }

    @Test
    public void dbAttributePath() {
        ObjAttribute attribute = new ObjAttribute("a1");
        attribute.setDbAttributePath("a");
        assertEquals("a", attribute.getDbAttributePath().value());
        assertEquals("a", attribute.getDbAttributeName());
        
        attribute.setDbAttributePath("a.b");
        assertEquals("a.b", attribute.getDbAttributePath().value());
        assertEquals("b", attribute.getDbAttributeName());
    }

    @Test
    public void unmappedPathIsNull() {
        ObjAttribute attribute = new ObjAttribute("a1");
        assertNull(attribute.getDbAttributePath());

        attribute.setDbAttributePath("a");
        attribute.setDbAttributePath((String) null);
        assertNull(attribute.getDbAttributePath());

        attribute.setDbAttributePath("a");
        attribute.setDbAttributePath("");
        assertNull(attribute.getDbAttributePath());

        attribute.setDbAttributePath("a");
        attribute.setDbAttributePath(CayennePath.EMPTY_PATH);
        assertNull(attribute.getDbAttributePath());
        assertNull(attribute.getDbAttributeName());
    }

    @Test
    public void unmappingInheritedRemovesOverride() {
        DataMap map = new DataMap("m");
        ObjEntity superEntity = new ObjEntity("Super");
        map.addObjEntity(superEntity);
        superEntity.addAttribute(new ObjAttribute("a1", "int", superEntity));
        superEntity.getAttribute("a1").setDbAttributePath("A1");

        ObjEntity subEntity = new ObjEntity("Sub");
        subEntity.setSuperEntityName("Super");
        map.addObjEntity(subEntity);

        subEntity.getAttribute("a1").setDbAttributePath("A1_SUB");
        assertEquals("A1_SUB", subEntity.getDeclaredAttributeOverrides().get("a1").value());

        subEntity.getAttribute("a1").setDbAttributePath((String) null);
        assertFalse(subEntity.getDeclaredAttributeOverrides().containsKey("a1"));
        assertEquals("A1", subEntity.getAttribute("a1").getDbAttributePath().value());
    }

    @Test
    public void type() {
        ObjAttribute attribute = new ObjAttribute("a1");

        String type = "org.aa.zz";
        attribute.setType(type);
        assertEquals(type, attribute.getType());
    }

    @Test
    public void copyComment() {
        ObjAttribute attribute = new ObjAttribute("a1", "int", null);
        attribute.setComment("a1 comment");
        assertEquals("a1 comment", new ObjAttribute(attribute).getComment());

        EmbeddedAttribute embedded = new EmbeddedAttribute("e1", "org.example.E", null);
        embedded.setComment("e1 comment");
        assertEquals("e1 comment", new EmbeddedAttribute(embedded).getComment());
    }

    @Test
    public void getJavaClass() throws Exception {

        ObjAttribute a1 = new ObjAttribute("test");
        a1.setType("byte");
        assertEquals(byte.class.getName(), a1.getJavaClass().getName());

        a1.setType("byte[]");
        assertEquals(byte[].class.getName(), a1.getJavaClass().getName());

        a1.setType("java.lang.Byte");
        assertEquals(Byte.class.getName(), a1.getJavaClass().getName());

        a1.setType("java.lang.Byte[]");
        assertEquals(Byte[].class.getName(), a1.getJavaClass().getName());
    }

}
