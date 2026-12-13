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
 * Creates the ExtendedTypeMaps of the tests, with the String and byte[] types that the generic type factories
 * delegate to, followed by the types of the test, and with the generic type factories, as in
 * BaseDatabaseFactory.
 */
public class TestExtendedTypes {

    public static ExtendedTypes of(ExtendedType<?>... types) {
        return of(new DefaultValueObjectTypeRegistry(List.of()), types);
    }

    public static ExtendedTypes of(ValueObjectTypeRegistry valueObjectTypes, ExtendedType<?>... types) {
        return of(valueObjectTypes, List.of(), types);
    }

    public static ExtendedTypes of(
            ValueObjectTypeRegistry valueObjectTypes,
            List<ExtendedTypeFactory> userFactories,
            ExtendedType<?>... types) {

        CharType stringType = new CharType(false, true);
        ByteArrayType bytesType = new ByteArrayType(false, true);

        List<ExtendedType<?>> all = new ArrayList<>();
        all.add(stringType);
        all.add(bytesType);
        all.addAll(List.of(types));

        Map<String, ExtendedType<?>> byClassName = new HashMap<>();
        all.forEach(t -> byClassName.put(t.getClassName(), t));

        List<ExtendedTypeFactory> factories = new ArrayList<>(userFactories);
        factories.add(new InternalUnsupportedTypeFactory());
        factories.add(new ValueObjectTypeFactory(byClassName, valueObjectTypes));
        factories.add(new EnumTypeFactory());
        factories.add(new ByteOrCharArrayFactory(stringType, bytesType));
        factories.add(new SerializableTypeFactory(bytesType));

        return new ExtendedTypes(byClassName, factories);
    }
}
