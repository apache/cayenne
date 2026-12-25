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

import org.apache.cayenne.access.sqlbuilder.sqltree.ColumnNode;
import org.apache.cayenne.access.sqlbuilder.sqltree.HavingNode;
import org.apache.cayenne.access.sqlbuilder.sqltree.Node;
import org.apache.cayenne.access.sqlbuilder.sqltree.OpExpressionNode;
import org.apache.cayenne.access.sqlbuilder.sqltree.ValueNode;
import org.apache.cayenne.exp.Expression;
import org.apache.cayenne.exp.ExpressionFactory;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.TestMappings;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class HavingTranslationStageTest {

    private SelectTranslatorContext context;

    @BeforeEach
    public void prepareContext() {
        context = contextWithHaving(ExpressionFactory.greaterOrEqualDbExp("path", 10));
    }

    private static SelectTranslatorContext contextWithHaving(Expression having) {
        DbEntity dbEntity = new DbEntity();
        dbEntity.setName("mock");
        DbAttribute dbAttribute = new DbAttribute();
        dbAttribute.setName("path");
        dbEntity.addAttribute(dbAttribute);
        DataMap dataMap = new DataMap("mock");
        dataMap.addDbEntity(dbEntity);
        CompiledMapping mapping = TestMappings.compile(dataMap);

        ResolvedSelect query = new MockResolvedSelectBuilder()
                .withHaving(having)
                .withDbEntity(mapping.schema().table("mock"))
                .build();
        return new TestSelectTranslatorContext(query);
    }

    @Test
    public void performAlwaysTrue() {
        context = contextWithHaving(ExpressionFactory.expTrue());
        new HavingTranslationStage().perform(context);

        Node select = context.getSelectBuilder().build();
        assertEquals(0, select.getChildrenCount());
    }

    @Test
    public void performFoldsTrue() {
        context = contextWithHaving(ExpressionFactory.greaterOrEqualDbExp("path", 10)
                .andExp(ExpressionFactory.expTrue()));
        new HavingTranslationStage().perform(context);

        Node select = context.getSelectBuilder().build();
        assertEquals(1, select.getChildrenCount());
        assertInstanceOf(HavingNode.class, select.getChild(0));
        Node op = select.getChild(0).getChild(0);
        assertInstanceOf(OpExpressionNode.class, op);
        assertEquals(">=", ((OpExpressionNode)op).getOp());
    }

    @Test
    public void perform() {
        HavingTranslationStage stage = new HavingTranslationStage();
        stage.perform(context);

        Node select = context.getSelectBuilder().build();

        // Content of "select" node:
        //
        //      Having
        //        |
        //   OpExpression
        //    /        \
        // Column     Value

        assertEquals(1, select.getChildrenCount());
        assertInstanceOf(HavingNode.class, select.getChild(0));
        Node op = select.getChild(0).getChild(0);
        assertInstanceOf(OpExpressionNode.class, op);
        assertEquals(">=", ((OpExpressionNode)op).getOp());
        assertEquals(2, op.getChildrenCount());
        assertInstanceOf(ColumnNode.class, op.getChild(0));
        assertInstanceOf(ValueNode.class, op.getChild(1));

        ColumnNode columnNode = (ColumnNode)op.getChild(0);
        ValueNode valueNode = (ValueNode)op.getChild(1);
        assertEquals("path", columnNode.getColumn());
        assertEquals(10, valueNode.getValue());
    }
}