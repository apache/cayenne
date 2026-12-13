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

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.access.jdbc.reader.DefaultRowReaderFactory;
import org.apache.cayenne.db.generic.GenericDatabaseFactory;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.Period;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The ExtendedTypes of the value objects, created by a database factory.
 */
public class ValueObjectExtendedTypesTest {

    @Test
    public void standardType() throws SQLException {
        ExtendedTypes types = extendedTypes(List.of(), List.of());

        ValueObjectExtendedType<?, ?> period = assertInstanceOf(
                ValueObjectExtendedType.class,
                types.getType(Period.class));
        assertInstanceOf(PeriodValueType.class, period.valueObjectType);
        assertSame(types.getType(String.class), period.extendedType);
    }

    @Test
    public void registeredTypeWins() throws SQLException {
        ExtendedType<?> periodType = new MockExtendedType(Period.class);
        ExtendedTypes types = extendedTypes(List.of(periodType), List.of());

        assertSame(periodType, types.getType(Period.class));

        // a database type wins too
        assertInstanceOf(BigDecimalType.class, types.getType(BigDecimal.class));
    }

    /**
     * CAY-2411
     */
    @Test
    public void valueClassExtendingTargetClass() throws SQLException {
        ValueObjectType<TestClass, BigDecimal> valueObjectType
                = new StubValueObjectType<>(TestClass.class, BigDecimal.class);
        ExtendedTypes types = extendedTypes(List.of(), List.of(valueObjectType));

        ValueObjectExtendedType<?, ?> type = assertInstanceOf(
                ValueObjectExtendedType.class,
                types.getType(TestClass.class));
        assertSame(valueObjectType, type.valueObjectType);
        assertSame(types.getType(BigDecimal.class), type.extendedType);
    }

    @Test
    public void laterValueObjectTypeWins() throws SQLException {
        ValueObjectType<TestClass, BigDecimal> type1 = new StubValueObjectType<>(TestClass.class, BigDecimal.class);
        ValueObjectType<TestClass, String> type2 = new StubValueObjectType<>(TestClass.class, String.class);

        ExtendedTypes types = extendedTypes(List.of(), List.of(type1, type2));

        ValueObjectExtendedType<?, ?> type = assertInstanceOf(
                ValueObjectExtendedType.class,
                types.getType(TestClass.class));
        assertSame(type2, type.valueObjectType);
        assertSame(types.getType(String.class), type.extendedType);
    }

    @Test
    public void targetTypeRequired() {
        ValueObjectType<TestClass, StringBuilder> valueObjectType
                = new StubValueObjectType<>(TestClass.class, StringBuilder.class);

        assertThrows(CayenneRuntimeException.class, () -> extendedTypes(List.of(), List.of(valueObjectType)));
    }

    @Test
    public void targetTypeOfUserType() throws SQLException {
        ExtendedType<?> builderType = new MockExtendedType(StringBuilder.class);
        ValueObjectType<TestClass, StringBuilder> valueObjectType
                = new StubValueObjectType<>(TestClass.class, StringBuilder.class);

        ExtendedTypes types = extendedTypes(List.of(builderType), List.of(valueObjectType));

        ValueObjectExtendedType<?, ?> type = assertInstanceOf(
                ValueObjectExtendedType.class,
                types.getType(TestClass.class));
        assertSame(builderType, type.extendedType);
    }

    private static ExtendedTypes extendedTypes(
            List<ExtendedType> userTypes,
            List<ValueObjectType<?, ?>> valueObjectTypes) throws SQLException {

        GenericDatabaseFactory factory = new GenericDatabaseFactory(
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                userTypes,
                List.of(),
                new ValueObjectTypes(valueObjectTypes),
                new DefaultRowReaderFactory());

        DatabaseMetaData md = (DatabaseMetaData) Proxy.newProxyInstance(
                ValueObjectExtendedTypesTest.class.getClassLoader(),
                new Class<?>[]{DatabaseMetaData.class},
                (proxy, method, args) -> " ");

        return factory.database("test", null, null, md).getExtendedTypes();
    }

    static class TestClass extends BigDecimal {

        public TestClass(long val) {
            super(val);
        }
    }
}
