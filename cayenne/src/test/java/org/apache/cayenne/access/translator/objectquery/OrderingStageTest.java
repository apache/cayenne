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

package org.apache.cayenne.access.translator.objectquery;

import java.util.Collections;
import java.util.List;

import org.apache.cayenne.access.sqlbuilder.sqltree.ColumnNode;
import org.apache.cayenne.access.sqlbuilder.sqltree.EmptyNode;
import org.apache.cayenne.access.sqlbuilder.sqltree.Node;
import org.apache.cayenne.access.sqlbuilder.sqltree.OrderByNode;
import org.apache.cayenne.access.sqlbuilder.sqltree.TextNode;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.TestMappings;
import org.apache.cayenne.query.Ordering;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class OrderingStageTest {

    private SelectTranslatorContext context;

    @BeforeEach
    public void prepareContext() {
        DbEntity dbEntity = new DbEntity();
        dbEntity.setName("mock");
        DbAttribute dbAttribute = new DbAttribute();
        dbAttribute.setName("path");
        dbEntity.addAttribute(dbAttribute);

        ObjEntity objEntity = new ObjEntity();
        objEntity.setName("mock");
        objEntity.setDbEntity(dbEntity);

        ObjAttribute objAttribute = new ObjAttribute();
        objAttribute.setName("path");
        objAttribute.setDbAttributePath("path");
        objEntity.addAttribute(objAttribute);

        DataMap dataMap = new DataMap("mock");
        dataMap.addObjEntity(objEntity);
        dataMap.addDbEntity(dbEntity);
        CompiledMapping mapping = TestMappings.compile(dataMap);

        Ordering ordering = new Ordering("path");
        ordering.setDescending();

        ResolvedSelect query = new MockResolvedSelectBuilder()
                .withOrderings(Collections.singleton(ordering))
                .withDbEntity(mapping.schema().table("mock"))
                .withObjEntity(mapping.entity("mock"))
                .withDistinct( true )
                .build();
        context = new TestSelectTranslatorContext(query);
    }

    @Test
    public void perform() {
        OrderingStage orderingStage = new OrderingStage();
        orderingStage.perform(context);

        Node select = context.getSelectBuilder().build();

        // Content of "select" node:
        //
        //     OrderBy
        //        |
        //      Empty
        //     /     \
        // Column    "DESC"

        Node child = select.getChild(0);
        assertEquals(1, select.getChildrenCount());
        assertInstanceOf(OrderByNode.class, child);
        assertEquals(1, child.getChildrenCount());
        assertInstanceOf(EmptyNode.class, child.getChild(0));
        assertEquals(2, child.getChild(0).getChildrenCount());
        assertInstanceOf(ColumnNode.class, child.getChild(0).getChild(0));
        assertInstanceOf(TextNode.class, child.getChild(0).getChild(1));

        ColumnNode columnNode = (ColumnNode)child.getChild(0).getChild(0);
        assertEquals("path", columnNode.getColumn());
        assertEquals("Node { DESC}", child.getChild(0).getChild(1).toString());
    }
    
    @Test
    public void noDuplicateColumnsWhenDistinct() {
        ColumnExtractorStage columnStage = new ColumnExtractorStage();
        columnStage.perform(context);

        OrderingDistinctStage orderingStage = new OrderingDistinctStage();
        orderingStage.perform(context);

        assertTrue(context.getSelect().distinct());
        assertEquals(1, context.getResultNodeList().size());
    }
}