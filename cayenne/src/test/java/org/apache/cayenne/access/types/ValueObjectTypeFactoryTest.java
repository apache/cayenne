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
package org.apache.cayenne.access.types;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class ValueObjectTypeFactoryTest {

    ExtendedType tstType1, tstType2, tstType3, tstType4, tstType5;

    ValueObjectTypeFactory factory;

    @BeforeEach
    public void setUpRegistry(){
        List<ValueObjectType<?, ?>> list = new ArrayList<>();
        list.add(new StubValueObjectType<>(UUID.class, byte[].class));
        list.add(new StubValueObjectType<>(String.class, String.class));
        list.add(new StubValueObjectType<>(int.class, int.class));
        list.add(new StubValueObjectType<>(String[].class, String[].class));
        list.add(new StubValueObjectType<>(TestClass.class, BigDecimal.class));

        DefaultValueObjectTypeRegistry registry = new DefaultValueObjectTypeRegistry(list);

        tstType1 = new MockExtendedType("byte[]");
        tstType2 = new MockExtendedType(String.class);
        tstType3 = new MockExtendedType(int.class);
        tstType4 = new MockExtendedType(String[].class.getCanonicalName());
        tstType5 = new MockExtendedType(BigDecimal.class);

        factory = new ValueObjectTypeFactory(byClassName(tstType1, tstType2, tstType3, tstType4, tstType5), registry);
    }


    @Test
    public void uUIDtoByteArray(){
        ValueObjectTypeFactory.ExtendedTypeConverter converter1 = (ValueObjectTypeFactory.ExtendedTypeConverter) factory.getType(UUID.class);
        assertNotNull(converter1);
        assertSame(tstType1, converter1.extendedType);
    }

    @Test
    public void string(){
        ValueObjectTypeFactory.ExtendedTypeConverter converter2 = (ValueObjectTypeFactory.ExtendedTypeConverter) factory.getType(String.class);
        assertNotNull(converter2);
        assertSame(tstType2, converter2.extendedType);
    }

    @Test
    public void intType(){
        ValueObjectTypeFactory.ExtendedTypeConverter converter3 = (ValueObjectTypeFactory.ExtendedTypeConverter) factory.getType(int.class);
        assertNotNull(converter3);
        assertSame(tstType3, converter3.extendedType);
    }

    @Test
    public void stringArray(){
        ValueObjectTypeFactory.ExtendedTypeConverter converter4 = (ValueObjectTypeFactory.ExtendedTypeConverter) factory.getType(String[].class);
        assertNotNull(converter4);
        assertSame(tstType4, converter4.extendedType);
    }

    @Test
    public void inheritantType() {
        ValueObjectTypeFactory.ExtendedTypeConverter converter5 = (ValueObjectTypeFactory.ExtendedTypeConverter) factory.getType(TestClass.class);
        assertNotNull(converter5);
        assertSame(tstType5, converter5.extendedType);
    }

    /**
     * Test case for CAY-2411
     */
    @Test
    public void inheritantValueTypeOverExtendedType() {
        // setup
        BigDecimalType bigDecimalType = new BigDecimalType();
        ValueObjectType valueObjectType = new StubValueObjectType<>(TestClass.class, BigDecimal.class);
        ExtendedTypes types = TestExtendedTypes.of(
                new DefaultValueObjectTypeRegistry(List.of(valueObjectType)),
                bigDecimalType);

        // test
        ExtendedType type1 = types.getType(BigDecimal.class);
        assertSame(bigDecimalType, type1);

        ExtendedType type2 = types.getType(TestClass.class);
        assertInstanceOf(ValueObjectTypeFactory.ExtendedTypeConverter.class, type2);
        assertSame(valueObjectType, ((ValueObjectTypeFactory.ExtendedTypeConverter)type2).valueObjectType);
    }

    static Map<String, ExtendedType<?>> byClassName(ExtendedType... types) {
        Map<String, ExtendedType<?>> map = new HashMap<>();
        for (ExtendedType type : types) {
            map.put(type.getClassName(), type);
        }
        return map;
    }

    private class TestClass extends BigDecimal {

        public TestClass(long val) {
            super(val);
        }
    }
}
