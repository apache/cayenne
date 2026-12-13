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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Creates the ExtendedTypes of the tests, with the types that the generic type factories and the standard value object
 * types delegate to (of String, byte[], Long and BigDecimal), replaced by the types of the test, and with the generic
 * type factories, as in BaseDatabaseFactory.
 */
public class TestExtendedTypes {

    public static ExtendedTypes of(ExtendedType<?>... types) {
        return of(new ValueObjectTypes(List.of()), types);
    }

    public static ExtendedTypes of(ValueObjectTypes valueObjectTypes, ExtendedType<?>... types) {
        return of(valueObjectTypes, List.of(), types);
    }

    @SuppressWarnings("unchecked")
    public static ExtendedTypes of(
            ValueObjectTypes valueObjectTypes,
            List<ExtendedTypeFactory> userFactories,
            ExtendedType<?>... types) {

        Map<String, ExtendedType<?>> byClassName = new HashMap<>();
        add(byClassName, new CharType(false, true));
        add(byClassName, new ByteArrayType(false, true));
        add(byClassName, new LongType());
        add(byClassName, new BigDecimalType());
        for (ExtendedType<?> type : types) {
            add(byClassName, type);
        }

        // as in BaseDatabaseFactory, the derived types are added after all the other types are known
        ExtendedType<String> finalStringType = (ExtendedType<String>) byClassName.get(String.class.getName());
        ExtendedType<byte[]> finalBytesType = (ExtendedType<byte[]>) byClassName.get("byte[]");

        Map<String, ExtendedType<?>> derivedTypes = new HashMap<>();
        for (ValueObjectType valueObjectType : valueObjectTypes.getTypes()) {
            ExtendedType<?> targetType = byClassName.get(valueObjectType.getTargetType().getCanonicalName());
            derivedTypes.put(
                    valueObjectType.getValueType().getCanonicalName(),
                    new ValueObjectExtendedType(targetType, valueObjectType));
        }
        derivedTypes.putIfAbsent("char[]", new CharArrayType(finalStringType));
        derivedTypes.putIfAbsent("java.lang.Character[]", new CharacterArrayType(finalStringType));
        derivedTypes.putIfAbsent("java.lang.Byte[]", new ByteWrapperArrayType(finalBytesType));
        derivedTypes.forEach(byClassName::putIfAbsent);

        List<ExtendedTypeFactory> factories = new ArrayList<>(userFactories);
        factories.add(new InternalUnsupportedTypeFactory());
        factories.add(new EnumTypeFactory());
        factories.add(new SerializableTypeFactory(finalBytesType));

        return new ExtendedTypes(byClassName, factories);
    }

    private static void add(Map<String, ExtendedType<?>> byClassName, ExtendedType<?> type) {
        byClassName.put(type.getClassName(), type);
    }
}
