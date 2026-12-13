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

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ValueObjectTypesTest {

    ValueObjectTypes valueObjectTypes;
    ValueObjectType valueObjectType1, valueObjectType2;

    @BeforeEach
    public void setUp() {
        valueObjectType1 = new StubValueObjectType<>(Integer.class, Integer.class);
        valueObjectType2 = new StubValueObjectType<>(Number.class, Integer.class);

        List<ValueObjectType<?, ?>> list = new ArrayList<>();
        list.add(valueObjectType1);
        list.add(valueObjectType2);

        valueObjectTypes = new ValueObjectTypes(list);
    }

    @Test
    public void getType() {
        assertSame(valueObjectType1, valueObjectTypes.getType(Integer.class));
        assertSame(valueObjectType2, valueObjectTypes.getType(Number.class));
        assertNull(valueObjectTypes.getType(Float.class));
        assertNull(valueObjectTypes.getType(String.class));
    }

    @Test
    public void standardTypes() {
        assertInstanceOf(BigIntegerValueType.class, valueObjectTypes.getType(BigInteger.class));
        assertInstanceOf(BigDecimalValueType.class, valueObjectTypes.getType(BigDecimal.class));
        assertInstanceOf(PeriodValueType.class, valueObjectTypes.getType(Period.class));
        assertInstanceOf(CharacterValueType.class, valueObjectTypes.getType(Character.class));
    }

    @Test
    public void standardTypes_Replaced() {
        ValueObjectType<Period, String> periodType = new StubValueObjectType<>(Period.class, String.class);
        ValueObjectTypes valueObjectTypes = new ValueObjectTypes(List.of(periodType));
        assertSame(periodType, valueObjectTypes.getType(Period.class));
    }

}