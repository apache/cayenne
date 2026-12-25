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

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.ObjectId;
import org.apache.cayenne.access.sqlbuilder.SQLGenerationVisitor;
import org.apache.cayenne.access.sqlbuilder.DefaultSQLAppendable;
import org.apache.cayenne.access.sqlbuilder.sqltree.*;
import org.apache.cayenne.exp.Expression;
import org.apache.cayenne.exp.ExpressionFactory;
import org.apache.cayenne.exp.AsteriskExp;
import org.apache.cayenne.exp.ScalarExp;
import org.apache.cayenne.exp.property.BaseProperty;
import org.apache.cayenne.map.*;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.map.compiled.TestMappings;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class QualifierTranslatorTest {

    private CompiledMapping mapping;
    private QualifierTranslator translator;

    @BeforeEach
    public void prepareTranslator() {
        translator = translator(false);
    }

    private QualifierTranslator translator(boolean compoundPk) {
        DbEntity dbEntity = new DbEntity();
        dbEntity.setName("mock");

        DbAttribute dbAttributeA = new DbAttribute();
        dbAttributeA.setName("a");
        dbAttributeA.setPrimaryKey(compoundPk);
        dbEntity.addAttribute(dbAttributeA);

        DbAttribute dbAttributeB = new DbAttribute();
        dbAttributeB.setName("b");
        dbAttributeB.setPrimaryKey(true);
        dbEntity.addAttribute(dbAttributeB);

        ObjEntity entity = new ObjEntity();
        entity.setName("mock");
        ObjAttribute attribute = new ObjAttribute();
        attribute.setName("a");
        attribute.setDbAttributePath("a");
        entity.addAttribute(attribute);

        ObjAttribute attribute2 = new ObjAttribute();
        attribute2.setName("b");
        attribute2.setDbAttributePath("b");
        entity.addAttribute(attribute2);

        entity.setDbEntity(dbEntity);

        DataMap dataMap = new DataMap("mock");
        dataMap.addDbEntity(dbEntity);
        dataMap.addObjEntity(entity);

        mapping = TestMappings.compile(dataMap);

        ResolvedSelect query = new MockResolvedSelectBuilder()
                .withDbEntity(mapping.schema().table("mock"))
                .withObjEntity(mapping.entity("mock"))
                .build();
        SelectTranslatorContext context = new TestSelectTranslatorContext(query, mapping);
        return new QualifierTranslator(context);
    }

    @Test
    public void translateNull() {
        assertNull(translator.translate((Expression)null));
        assertNull(translator.translate((BaseProperty<?>)null));
    }

    @Test
    public void translateIn() {
        {
            Node in = translate("db:a in (1,2)");
            assertInstanceOf(InNode.class, in);
            assertEquals(2, in.getChildrenCount());
            assertFalse(((InNode) in).isNot());
            assertInstanceOf(ColumnNode.class, in.getChild(0));
            assertInstanceOf(ValueNode.class, in.getChild(1));
            assertEquals("a", ((ColumnNode) in.getChild(0)).getColumn());
            assertArrayEquals(new Object[]{1, 2}, (Object[]) ((ValueNode) in.getChild(1)).getValue());
        }

        {
            Node in = translator.translate(ExpressionFactory.inExp("a", Arrays.asList(1, 2, 3)));
            assertInstanceOf(InNode.class, in);
            assertEquals(2, in.getChildrenCount());
            assertFalse(((InNode) in).isNot());
            assertInstanceOf(ColumnNode.class, in.getChild(0));
            assertInstanceOf(ValueNode.class, in.getChild(1));
            assertEquals("a", ((ColumnNode) in.getChild(0)).getColumn());
            assertArrayEquals(new Object[]{1, 2, 3}, (Object[]) ((ValueNode) in.getChild(1)).getValue());
        }

        {
            Node notIn = translate("db:a not in (1,2)");
            assertInstanceOf(InNode.class, notIn);
            assertEquals(2, notIn.getChildrenCount());
            assertTrue(((InNode) notIn).isNot());
            assertInstanceOf(ColumnNode.class, notIn.getChild(0));
            assertInstanceOf(ValueNode.class, notIn.getChild(1));
            assertEquals("a", ((ColumnNode) notIn.getChild(0)).getColumn());
            assertArrayEquals(new Object[]{1, 2}, (Object[]) ((ValueNode) notIn.getChild(1)).getValue());
        }

    }

    @Test
    public void translateBetween() {
        {
            Node between = translate("db:a between 1 and 5");
            assertInstanceOf(BetweenNode.class, between);
            assertEquals(3, between.getChildrenCount());
            assertFalse(((BetweenNode) between).isNot());
            assertInstanceOf(ColumnNode.class, between.getChild(0));
            assertInstanceOf(ValueNode.class, between.getChild(1));
            assertInstanceOf(ValueNode.class, between.getChild(2));
        }

        {
            Node notBetween = translate("db:b not between 2 and 6");
            assertInstanceOf(BetweenNode.class, notBetween);
            assertEquals(3, notBetween.getChildrenCount());
            assertTrue(((BetweenNode) notBetween).isNot());
            assertInstanceOf(ColumnNode.class, notBetween.getChild(0));
            assertInstanceOf(ValueNode.class, notBetween.getChild(1));
            assertInstanceOf(ValueNode.class, notBetween.getChild(2));
        }
    }

    @Test
    public void translateNegate_NullScalar() {
        Node node = translate("-(null)");
        assertInstanceOf(ValueNode.class, node);
        assertNull(((ValueNode) node).getValue());

        SQLGenerationVisitor visitor = new SQLGenerationVisitor(new DefaultSQLAppendable(null), null);
        node.visit(visitor);
        assertEquals(" NULL", visitor.getSQLString());
    }

    @Test
    public void translateNegate_NumberScalar() {
        Node node = translate("-1");
        assertInstanceOf(NegateNode.class, node);

        SQLGenerationVisitor visitor = new SQLGenerationVisitor(new DefaultSQLAppendable(null), null);
        node.visit(visitor);
        assertEquals(" -1", visitor.getSQLString());
    }

    @Test
    public void translateNegate_NullParam() {
        Expression exp = ExpressionFactory.exp("-$v").params(Collections.singletonMap("v", null));
        Node node = translator.translate(exp);
        assertInstanceOf(ValueNode.class, node);
        assertNull(((ValueNode) node).getValue());

        SQLGenerationVisitor visitor = new SQLGenerationVisitor(new DefaultSQLAppendable(null), null);
        node.visit(visitor);
        assertEquals(" NULL", visitor.getSQLString());
    }

    @Test
    public void translateNot() {
        Node not = translate("not (a = 1)");
        assertInstanceOf(NotNode.class, not);
        assertEquals(1, not.getChildrenCount());
        assertInstanceOf(EqualNode.class, not.getChild(0));
    }

    @Test
    public void translateNotConst() {
        {
            Node not = translate("not true");
            assertInstanceOf(TextNode.class, not);
            assertEquals(" 1=0", ((TextNode) not).getText());
        }

        {
            Node not = translate("not false");
            assertInstanceOf(TextNode.class, not);
            assertEquals(" 1=1", ((TextNode) not).getText());
        }
    }

    @Test
    public void translateBitwiseNot() {
        Node not = translate("~123");
        assertInstanceOf(BitwiseNotNode.class, not);
        assertEquals(1, not.getChildrenCount());
        assertInstanceOf(ValueNode.class, not.getChild(0));
        assertEquals(123, ((ValueNode)not.getChild(0)).getValue());
    }

    @Test
    public void translateEqual() {
        {
            Node eq = translate("db:a = 123");
            assertInstanceOf(EqualNode.class, eq);
            assertEquals(2, eq.getChildrenCount());
            assertInstanceOf(ColumnNode.class, eq.getChild(0));
            assertInstanceOf(ValueNode.class, eq.getChild(1));
            assertEquals("a", ((ColumnNode) eq.getChild(0)).getColumn());
            assertEquals(123, ((ValueNode) eq.getChild(1)).getValue());
        }

        {
            Node neq = translate("db:b != 321");
            assertInstanceOf(NotEqualNode.class, neq);
            assertEquals(2, neq.getChildrenCount());
            assertInstanceOf(ColumnNode.class, neq.getChild(0));
            assertInstanceOf(ValueNode.class, neq.getChild(1));
            assertEquals("b", ((ColumnNode) neq.getChild(0)).getColumn());
            assertEquals(321, ((ValueNode) neq.getChild(1)).getValue());
        }
    }

    @Test
    public void translateLike() {
        {
            // no support for escape char in exp parser
            Node like = translator.translate(ExpressionFactory.likeExp("a", "abc", '~'));
            assertInstanceOf(LikeNode.class, like);
            assertEquals('~', ((LikeNode) like).getEscape());
            assertFalse(((LikeNode) like).isIgnoreCase());
            assertFalse(((LikeNode) like).isNot());
            assertEquals(2, like.getChildrenCount());
            assertInstanceOf(ColumnNode.class, like.getChild(0));
            assertInstanceOf(ValueNode.class, like.getChild(1));
            assertEquals("a", ((ColumnNode) like.getChild(0)).getColumn());
            assertEquals("abc", ((ValueNode) like.getChild(1)).getValue());
        }

        {
            Node notLike = translate("db:a not like 'abc'");
            assertInstanceOf(LikeNode.class, notLike);
            assertEquals(0, ((LikeNode) notLike).getEscape());
            assertFalse(((LikeNode) notLike).isIgnoreCase());
            assertTrue(((LikeNode) notLike).isNot());
            assertEquals(2, notLike.getChildrenCount());
            assertInstanceOf(ColumnNode.class, notLike.getChild(0));
            assertInstanceOf(ValueNode.class, notLike.getChild(1));
            assertEquals("a", ((ColumnNode) notLike.getChild(0)).getColumn());
            assertEquals("abc", ((ValueNode) notLike.getChild(1)).getValue());
        }

        {
            Node likeIgnoreCase = translate("db:a likeIgnoreCase 'abc'");
            assertInstanceOf(LikeNode.class, likeIgnoreCase);
            assertEquals(0, ((LikeNode) likeIgnoreCase).getEscape());
            assertTrue(((LikeNode) likeIgnoreCase).isIgnoreCase());
            assertFalse(((LikeNode) likeIgnoreCase).isNot());
            assertEquals(2, likeIgnoreCase.getChildrenCount());
            assertInstanceOf(ColumnNode.class, likeIgnoreCase.getChild(0));
            assertInstanceOf(ValueNode.class, likeIgnoreCase.getChild(1));
            assertEquals("a", ((ColumnNode) likeIgnoreCase.getChild(0)).getColumn());
            assertEquals("abc", ((ValueNode) likeIgnoreCase.getChild(1)).getValue());
        }

        {
            Node notLikeIgnoreCase = translate("db:a not likeIgnoreCase 'abc'");
            assertInstanceOf(LikeNode.class, notLikeIgnoreCase);
            assertEquals(0, ((LikeNode) notLikeIgnoreCase).getEscape());
            assertTrue(((LikeNode) notLikeIgnoreCase).isIgnoreCase());
            assertTrue(((LikeNode) notLikeIgnoreCase).isNot());
            assertEquals(2, notLikeIgnoreCase.getChildrenCount());
            assertInstanceOf(ColumnNode.class, notLikeIgnoreCase.getChild(0));
            assertInstanceOf(ValueNode.class, notLikeIgnoreCase.getChild(1));
            assertEquals("a", ((ColumnNode) notLikeIgnoreCase.getChild(0)).getColumn());
            assertEquals("abc", ((ValueNode) notLikeIgnoreCase.getChild(1)).getValue());
        }
    }

    @Test
    public void translateFunctionCall() {
        {
            Node function = translate("trim(a)");
            assertInstanceOf(FunctionNode.class, function);
            assertEquals("TRIM", ((FunctionNode) function).getFunctionName());
            assertNull(((FunctionNode) function).getAlias());
            assertEquals(1, function.getChildrenCount());
            assertInstanceOf(ColumnNode.class, function.getChild(0));
            assertEquals("a", ((ColumnNode) function.getChild(0)).getColumn());
        }

        {
            Node function = translate("year(a)");
            assertInstanceOf(FunctionNode.class, function);
            assertEquals("YEAR", ((FunctionNode) function).getFunctionName());
            assertNull(((FunctionNode) function).getAlias());
            assertEquals(1, function.getChildrenCount());
            assertInstanceOf(ColumnNode.class, function.getChild(0));
            assertEquals("a", ((ColumnNode) function.getChild(0)).getColumn());
        }
    }

    @Test
    public void translateMathExp() {
        {
            Node op = translate("1 + 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals("+", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

        {
            Node op = translate("1 - 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals("-", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

        {
            Node op = translate("1 / 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals("/", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

        {
            Node op = translate("1 * 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals("*", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

        {
            Node op = translate("-2");
            assertInstanceOf(NegateNode.class, op);
            assertEquals(1, op.getChildrenCount());
        }

        {
            Node op = translate("1 & 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals("&", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

        {
            Node op = translate("1 | 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals("|", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

        {
            Node op = translate("1 ^ 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals("^", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

        {
            Node op = translate("1 << 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals("<<", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

        {
            Node op = translate("1 >> 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals(">>", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

    }

    @Test
    public void translateComparison() {
        {
            Node op = translate("a < 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals("<", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

        {
            Node op = translate("a > 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals(">", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

        {
            Node op = translate("a <= 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals("<=", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }

        {
            Node op = translate("a >= 2");
            assertInstanceOf(OpExpressionNode.class, op);
            assertEquals(">=", ((OpExpressionNode)op).getOp());
            assertEquals(2, op.getChildrenCount());
        }
    }

    @Test
    public void translateConst() {
        {
            Node op = translate("true");
            assertInstanceOf(TextNode.class, op);
            assertEquals(" 1=1", ((TextNode)op).getText());
            assertEquals(0, op.getChildrenCount());
        }

        {
            Node op = translate("false");
            assertInstanceOf(TextNode.class, op);
            assertEquals(" 1=0", ((TextNode)op).getText());
            assertEquals(0, op.getChildrenCount());
        }

        {
            Node op = translator.translate(new AsteriskExp());
            assertInstanceOf(TextNode.class, op);
            assertEquals(" *", ((TextNode)op).getText());
            assertEquals(0, op.getChildrenCount());
        }
    }

    @Test
    public void translateExists() {
        Node exists = translator.translate(ExpressionFactory.exists(ObjectSelect.of().entityName("db:mock")));
        assertInstanceOf(FunctionNode.class, exists);
        assertEquals("EXISTS", ((FunctionNode) exists).getFunctionName());
        assertEquals(1, exists.getChildrenCount());
        assertInstanceOf(SelectNode.class, exists.getChild(0));
    }

    @Test
    public void translateFullObject() {
        Node fullObj = translator.translate(ExpressionFactory.fullObjectExp());
        assertInstanceOf(ColumnNode.class, fullObj);
        ColumnNode columnNode = (ColumnNode)fullObj;
        assertEquals("b", columnNode.getColumn());
    }

    @Test
    public void translateFullObjectInHasPkAttribute() {
        Node in = translator.translate(ExpressionFactory.inExp(ExpressionFactory.fullObjectExp(), 1, 2));
        assertInstanceOf(InNode.class, in);
        ValueNode value = assertInstanceOf(ValueNode.class, in.getChild(1));
        assertSame(mapping.schema().table("mock").column("b"), value.getAttribute());
    }

    @Test
    public void translateFullObjectCompoundMatchHasAttributes() {
        QualifierTranslator translator = translator(true);
        Node match = translator.translate(ExpressionFactory.matchExp(ExpressionFactory.fullObjectExp(),
                ObjectId.of("mock", Map.of("a", 1, "b", 2))));

        CompiledTable table = mapping.schema().table("mock");
        Map<CompiledColumn, Object> values = new HashMap<>();
        collectValues(match, values);
        assertEquals(Map.of(table.column("a"), 1, table.column("b"), 2), values);
    }

    private static void collectValues(Node node, Map<CompiledColumn, Object> values) {
        if (node instanceof ValueNode value) {
            values.put(value.getAttribute(), value.getValue());
        }
        for (int i = 0; i < node.getChildrenCount(); i++) {
            collectValues(node.getChild(i), values);
        }
    }

    @Test
    public void translateEnclosingObject() {
        // can't translate enclosing exp not in nested query
        assertThrows(CayenneRuntimeException.class, () ->
            translator.translate(ExpressionFactory.enclosingObjectExp(ExpressionFactory.dbPathExp("a"))));
    }

    @Test
    public void translateAnd() {
        Node and = translate("a < 2 and b = 7");
        assertNotNull(and);
        assertInstanceOf(OpExpressionNode.class, and);
        assertEquals("AND", ((OpExpressionNode)and).getOp());
        assertEquals(2, and.getChildrenCount());
        assertInstanceOf(OpExpressionNode.class, and.getChild(0));
        assertEquals("<", ((OpExpressionNode)and.getChild(0)).getOp());
        assertInstanceOf(EqualNode.class, and.getChild(1));
    }

    @Test
    public void translateAndFoldsTrue() {
        // "true" operands are dropped, and a single remaining operand replaces the AND altogether
        Node node = translate("a < 2 and true and true");
        assertInstanceOf(OpExpressionNode.class, node);
        assertEquals("<", ((OpExpressionNode) node).getOp());
        assertEquals(2, node.getChildrenCount());
        assertInstanceOf(ColumnNode.class, node.getChild(0));
    }

    @Test
    public void translateAndFoldsTrueKeepingOthers() {
        Node and = translate("a < 2 and true and b = 7");
        assertInstanceOf(OpExpressionNode.class, and);
        assertEquals("AND", ((OpExpressionNode) and).getOp());
        assertEquals(2, and.getChildrenCount());

        SQLGenerationVisitor visitor = new SQLGenerationVisitor(new DefaultSQLAppendable(null), null);
        and.visit(visitor);
        assertEquals(" m.a < 2 AND m.b = 7", visitor.getSQLString());
    }

    @Test
    public void translateAndFoldsFalse() {
        Node node = translate("a < 2 and false and b = 7");
        assertInstanceOf(TextNode.class, node);
        assertEquals(" 1=0", ((TextNode) node).getText());
    }

    @Test
    public void translateAndFoldsAllTrue() {
        Node node = translate("true and true");
        assertInstanceOf(TextNode.class, node);
        assertEquals(" 1=1", ((TextNode) node).getText());
    }

    @Test
    public void translateOrFoldsFalse() {
        Node or = translate("a < 2 or false or b = 7");
        assertInstanceOf(OpExpressionNode.class, or);
        assertEquals("OR", ((OpExpressionNode) or).getOp());
        assertEquals(2, or.getChildrenCount());

        SQLGenerationVisitor visitor = new SQLGenerationVisitor(new DefaultSQLAppendable(null), null);
        or.visit(visitor);
        assertEquals(" m.a < 2 OR m.b = 7", visitor.getSQLString());
    }

    @Test
    public void translateOrFoldsTrue() {
        Node node = translate("a < 2 or true");
        assertInstanceOf(TextNode.class, node);
        assertEquals(" 1=1", ((TextNode) node).getText());
    }

    @Test
    public void translateFoldsNested() {
        {
            // the way chained "andExp(nin(emptyList))" calls nest: (((x AND true) AND true) AND y)
            Node and = translate("((a < 2 and true) and true) and b = 7");
            assertInstanceOf(OpExpressionNode.class, and);
            assertEquals("AND", ((OpExpressionNode) and).getOp());

            SQLGenerationVisitor visitor = new SQLGenerationVisitor(new DefaultSQLAppendable(null), null);
            and.visit(visitor);
            assertEquals(" m.a < 2 AND m.b = 7", visitor.getSQLString());
        }

        {
            Node node = translate("(a < 2 and true) or false");
            assertInstanceOf(OpExpressionNode.class, node);
            assertEquals("<", ((OpExpressionNode) node).getOp());
        }

        {
            Node node = translate("not (a < 2 and false)");
            assertInstanceOf(TextNode.class, node);
            assertEquals(" 1=1", ((TextNode) node).getText());
        }
    }

    @Test
    public void translatePredicate() {
        assertNull(translator.translatePredicate(null));

        // an always-true predicate is dropped rather than rendered as "1=1"
        assertNull(translator.translatePredicate(ExpressionFactory.exp("true")));
        assertNull(translator.translatePredicate(ExpressionFactory.exp("a < 2 or true")));
        assertNull(translator.translatePredicate(ExpressionFactory.notInExp("a", Collections.emptyList())));

        // an always-false predicate must stay, as it changes the result
        Node alwaysFalse = translator.translatePredicate(ExpressionFactory.exp("false"));
        assertInstanceOf(TextNode.class, alwaysFalse);
        assertEquals(" 1=0", ((TextNode) alwaysFalse).getText());

        Node node = translator.translatePredicate(ExpressionFactory.exp("a < 2 and true"));
        assertInstanceOf(OpExpressionNode.class, node);
        assertEquals("<", ((OpExpressionNode) node).getOp());
    }

    @Test
    public void translateComplexAnd() {
        Node and = translate("a < 2 and b in (5,6) and b = 7");
        assertNotNull(and);

        assertInstanceOf(OpExpressionNode.class, and);
        assertEquals("AND", ((OpExpressionNode)and).getOp());
        assertEquals(3, and.getChildrenCount());

        SQLGenerationVisitor visitor = new SQLGenerationVisitor(new DefaultSQLAppendable(null), null);
        and.visit(visitor);
        assertEquals(" m.a < 2 AND m.b IN (5, 6) AND m.b = 7", visitor.getSQLString());
    }

    @Test
    public void translateOr() {
        Node or = translate("a < 2 or b = 7");
        assertNotNull(or);
        assertInstanceOf(OpExpressionNode.class, or);
        assertEquals("OR", ((OpExpressionNode)or).getOp());
        assertEquals(2, or.getChildrenCount());
        assertInstanceOf(OpExpressionNode.class, or.getChild(0));
        assertInstanceOf(EqualNode.class, or.getChild(1));
    }

    @Test
    public void translateNullComparison() {
        Node or = translate("a > null");
        assertNotNull(or);
        assertInstanceOf(OpExpressionNode.class, or);
        assertEquals(">", ((OpExpressionNode)or).getOp());
        assertEquals(2, or.getChildrenCount());
        assertInstanceOf(ColumnNode.class, or.getChild(0));
        assertInstanceOf(ValueNode.class, or.getChild(1));
    }

    @Test
    public void translateComplexExp() {
        Node result = translate("(a >= 1 + 2 / 3 << 4) and (db:b != true)");

        {
            assertNotNull(result);
            assertInstanceOf(OpExpressionNode.class, result);
            assertEquals("AND", ((OpExpressionNode) result).getOp());
            assertEquals(2, result.getChildrenCount());
            assertInstanceOf(OpExpressionNode.class, result.getChild(0));
            assertInstanceOf(NotEqualNode.class, result.getChild(1));
        }

        {
            OpExpressionNode left = (OpExpressionNode) result.getChild(0);
            assertEquals(">=", left.getOp());
            assertEquals(2, left.getChildrenCount());
            assertInstanceOf(ColumnNode.class, left.getChild(0));
            assertEquals("a", ((ColumnNode)left.getChild(0)).getColumn());
            assertInstanceOf(OpExpressionNode.class, left.getChild(1));
            {
                OpExpressionNode shift = (OpExpressionNode)left.getChild(1);
                assertEquals("<<", shift.getOp());
                assertInstanceOf(OpExpressionNode.class, shift.getChild(0));
                {
                    OpExpressionNode plus = (OpExpressionNode)shift.getChild(0);
                    assertEquals("+", plus.getOp());
                    assertEquals(2, plus.getChildrenCount());
                    assertInstanceOf(ValueNode.class, plus.getChild(0));
                    assertEquals(1, ((ValueNode)plus.getChild(0)).getValue());
                    assertInstanceOf(OpExpressionNode.class, plus.getChild(1));
                    {
                        OpExpressionNode div = (OpExpressionNode)plus.getChild(1);
                        assertEquals("/", div.getOp());
                        assertEquals(2, div.getChildrenCount());
                        assertInstanceOf(ValueNode.class, div.getChild(0));
                        assertEquals(2, ((ValueNode)div.getChild(0)).getValue());
                        assertInstanceOf(ValueNode.class, div.getChild(0));
                        assertEquals(3, ((ValueNode)div.getChild(1)).getValue());
                    }
                }
                assertInstanceOf(ValueNode.class, shift.getChild(1));
                assertEquals(4, ((ValueNode)shift.getChild(1)).getValue());
            }
        }

        {
            NotEqualNode right = (NotEqualNode) result.getChild(1);
            assertEquals(2, right.getChildrenCount());
            assertInstanceOf(ColumnNode.class, right.getChild(0));
            assertEquals("b", ((ColumnNode)right.getChild(0)).getColumn());
            assertInstanceOf(ValueNode.class, right.getChild(1));
            assertEquals(Boolean.TRUE, ((ValueNode)right.getChild(1)).getValue());
        }
    }

    @Test
    public void translateStringScalar() {
        Expression scalarValue = ExpressionFactory.wrapScalarValue("abc");
        Node translate = translator.translate(scalarValue);
        SQLGenerationVisitor visitor = new SQLGenerationVisitor(new DefaultSQLAppendable(null), null);
        translate.visit(visitor);
        assertInstanceOf(ScalarExp.class, scalarValue);
        assertEquals(" 'abc'",visitor.getSQLString());
    }

    @Test
    public void translateNumberScalar() {
        Expression scalarValue = ExpressionFactory.wrapScalarValue(123);
        Node translate = translator.translate(scalarValue);
        SQLGenerationVisitor visitor = new SQLGenerationVisitor(new DefaultSQLAppendable(null), null);
        translate.visit(visitor);
        assertInstanceOf(ScalarExp.class, scalarValue);
        assertEquals(" 123",visitor.getSQLString());
    }

    @Test
    public void needBindingValueNode() {
        Expression scalarValue = ExpressionFactory.wrapScalarValue(123);
        Node translatedNode = translator.translate(scalarValue);
        assertInstanceOf(ValueNode.class, translatedNode);
        assertFalse(((ValueNode)translatedNode).isNeedBinding());
    }

    @Test
    public void translateArrayScalar() {
        Expression value = ExpressionFactory.wrapScalarValue( new int[]{ 1,2,3,4,5,6,7,8,9,10 } );
        CayenneRuntimeException exception = assertThrows(
                CayenneRuntimeException.class,
                () -> translator.translate(value)
        );
        assertTrue(exception.getMessage().contains(QualifierTranslator.ERR_MSG_ARRAYS_NOT_SUPPORTED));
    }

    @Test
    public void translateCollectionScalar() {
        Expression value = ExpressionFactory.wrapScalarValue(List.of(1,2,3));
        CayenneRuntimeException exception = assertThrows(CayenneRuntimeException.class,
                () -> translator.translate(value)
        );
        assertTrue(exception.getMessage().contains(QualifierTranslator.ERR_MSG_ARRAYS_NOT_SUPPORTED));
    }

    private Node translate(String s) {
        return translator.translate(ExpressionFactory.exp(s));
    }

}
