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

import org.apache.cayenne.access.sqlbuilder.sqltree.LimitOffsetNode;
import org.apache.cayenne.access.sqlbuilder.sqltree.Node;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.TestMappings;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class LimitOffsetStageTest {

    private SelectTranslatorContext context;

    @BeforeEach
    public void prepareContext() {
        DbEntity entity = new DbEntity();
        entity.setName("mock");
        DataMap dataMap = new DataMap("mock");
        dataMap.addDbEntity(entity);
        CompiledMapping mapping = TestMappings.compile(dataMap);

        ResolvedSelect query = new MockResolvedSelectBuilder()
                .withDbEntity(mapping.schema().table("mock"))
                .withLimitOffset(123, 321)
                .build();
        context = new TestSelectTranslatorContext(query);
    }

    @Test
    public void perform() {
        LimitOffsetStage stage = new LimitOffsetStage();
        stage.perform(context);

        Node select = context.getSelectBuilder().build();
        Node child = select.getChild(0);
        assertInstanceOf(LimitOffsetNode.class, child);

        LimitOffsetNode limitOffsetNode = (LimitOffsetNode) child;
        assertEquals(123, limitOffsetNode.getLimit());
        assertEquals(321, limitOffsetNode.getOffset());
    }
}