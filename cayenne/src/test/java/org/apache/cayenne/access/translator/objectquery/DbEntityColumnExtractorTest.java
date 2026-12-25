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
import org.apache.cayenne.exp.path.CayennePath;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbJoin;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.JoinType;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.junit.jupiter.api.Test;

import java.sql.Types;

import static org.junit.jupiter.api.Assertions.*;

public class DbEntityColumnExtractorTest extends BaseColumnExtractorTest {

    @Test
    public void extractNoPrefix() {
        ResolvedSelect query = new MockResolvedSelectBuilder()
                
                        .withDbEntity(compileMockDbEntity("mock"))
                        
                .build();
        SelectTranslatorContext context = new TestSelectTranslatorContext(query);

        DbEntityColumnExtractor extractor = new DbEntityColumnExtractor(context);
        extractor.extract(CayennePath.EMPTY_PATH);

        assertEquals(2, context.getResultNodeList().size());

        ResultNodeDescriptor descriptor0 = context.getResultNodeList().get(0);
        ResultNodeDescriptor descriptor1 = context.getResultNodeList().get(1);

        assertNull(descriptor0.getProperty());
        assertNotNull(descriptor0.getNode());
        assertInstanceOf(ColumnNode.class, descriptor0.getNode());
        assertFalse(descriptor0.isAggregate());
        assertTrue(descriptor0.isInDataRow());
        assertEquals("id", descriptor0.getDataRowKey());
        assertNotNull(descriptor0.getDbAttribute());
        assertEquals(Types.BIGINT, descriptor0.getJdbcType());

        assertNull(descriptor1.getProperty());
        assertNotNull(descriptor1.getNode());
        assertInstanceOf(ColumnNode.class, descriptor1.getNode());
        assertFalse(descriptor1.isAggregate());
        assertTrue(descriptor1.isInDataRow());
        assertNotNull(descriptor1.getDbAttribute());
        assertEquals("name", descriptor1.getDataRowKey());
        assertEquals(Types.VARBINARY, descriptor1.getJdbcType());
        assertEquals("byte[]", descriptor1.getJavaType());
    }

    @Test
    public void extractWithPrefix() {
        DbEntity mockDbEntity = createMockDbEntity("mock1");
        DbEntity mock2DbEntity = createMockDbEntity("mock2");
        DataMap dataMap = new DataMap("mock");
        dataMap.addDbEntity(mockDbEntity);
        dataMap.addDbEntity(mock2DbEntity);

        DbRelationship relationship = new DbRelationship("prefix");
        relationship.setSourceEntity(mockDbEntity);
        relationship.setTargetEntityName("mock2");
        relationship.addJoin(new DbJoin(relationship, "id", "id"));
        mockDbEntity.addRelationship(relationship);

        CompiledTable table = compile(dataMap).schema().table("mock1");
        ResolvedSelect query = new MockResolvedSelectBuilder()
                .withDbEntity(table)
                .build();
        SelectTranslatorContext context = new TestSelectTranslatorContext(query);

        CayennePath prefix = CayennePath.of("prefix");
        context.getTableTree().addJoinTable(prefix, table.join("prefix"), JoinType.INNER);

        DbEntityColumnExtractor extractor = new DbEntityColumnExtractor(context);
        extractor.extract(prefix);

        assertEquals(2, context.getResultNodeList().size());

        ResultNodeDescriptor descriptor0 = context.getResultNodeList().get(0);
        ResultNodeDescriptor descriptor1 = context.getResultNodeList().get(1);

        assertNull(descriptor0.getProperty());
        assertNotNull(descriptor0.getNode());
        assertInstanceOf(ColumnNode.class, descriptor0.getNode());
        assertFalse(descriptor0.isAggregate());
        assertTrue(descriptor0.isInDataRow());
        assertEquals("prefix.id", descriptor0.getDataRowKey());
        assertNotNull(descriptor0.getDbAttribute());
        assertEquals(Types.BIGINT, descriptor0.getJdbcType());

        assertNull(descriptor1.getProperty());
        assertNotNull(descriptor1.getNode());
        assertInstanceOf(ColumnNode.class, descriptor1.getNode());
        assertFalse(descriptor1.isAggregate());
        assertTrue(descriptor1.isInDataRow());
        assertNotNull(descriptor1.getDbAttribute());
        assertEquals("prefix.name", descriptor1.getDataRowKey());
        assertEquals(Types.VARBINARY, descriptor1.getJdbcType());
    }

}