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

import org.junit.jupiter.api.Test;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class ExtendedTypesTest {

    @Test
    public void registeredType() {
        ExtendedType tstType = new MockExtendedType();

        ExtendedTypes types = TestExtendedTypes.of(tstType);
        assertSame(tstType, types.getType(tstType.getClassName()));

        ExtendedTypes noType = TestExtendedTypes.of();
        assertSame(noType.getTypeForValue(null), noType.getType(tstType.getClassName()));
    }

    @Test
    public void registeredType_Subclasses() {
        ExtendedType tstType1 = new MockExtendedType(List.class);
        ExtendedType tstType2 = new MockExtendedType(ArrayList.class);

        ExtendedTypes list = TestExtendedTypes.of(tstType1);
        assertSame(tstType1, list.getType(List.class));
        assertNotSame(tstType1, list.getType(ArrayList.class));

        ExtendedTypes arrayList = TestExtendedTypes.of(tstType2);
        assertNotSame(tstType2, arrayList.getType(List.class));
        assertSame(tstType2, arrayList.getType(ArrayList.class));

        ExtendedTypes both = TestExtendedTypes.of(tstType1, tstType2);
        assertSame(tstType1, both.getType(List.class));
        assertSame(tstType2, both.getType(ArrayList.class));

        ExtendedTypes bothReversed = TestExtendedTypes.of(tstType2, tstType1);
        assertSame(tstType2, bothReversed.getType(ArrayList.class));
        assertSame(tstType1, bothReversed.getType(List.class));
    }

    @Test
    public void registeredType_LaterReplacesEarlier() {
        ExtendedType tstType1 = new MockExtendedType(List.class);
        ExtendedType tstType2 = new MockExtendedType(List.class);

        assertSame(tstType2, TestExtendedTypes.of(tstType1, tstType2).getType(List.class));
        assertSame(tstType1, TestExtendedTypes.of(tstType2, tstType1).getType(List.class));
    }

    @Test
    public void registeredType_Array() {
        ByteArrayType tstType = new ByteArrayType(false, true);
        ExtendedTypes types = TestExtendedTypes.of(tstType);

        assertSame(tstType, types.getType(tstType.getClassName()));
        assertSame(tstType, types.getType(byte[].class));
    }

    @Test
    public void registeredType_Serializable() {
        ExtendedTypes types = TestExtendedTypes.of();

        ExtendedType type = types.getType(SerializableValue.class);
        assertEquals("SerializableType", type.getClass().getSimpleName());

        // resolved once and cached
        assertSame(type, types.getType(SerializableValue.class));
    }

    @Test
    public void registeredType_Unknown() {
        ExtendedTypes types = TestExtendedTypes.of();
        assertSame(types.getTypeForValue(null), types.getType(Object.class));
        assertSame(types.getTypeForValue(null), types.getType("org.example.NoSuchClass"));
    }

    @Test
    public void delegatesRequired() {
        CharType stringType = new CharType(false, true);
        ByteArrayType bytesType = new ByteArrayType(false, true);

        assertThrows(NullPointerException.class, () -> new ByteOrCharArrayFactory(null, bytesType));
        assertThrows(NullPointerException.class, () -> new ByteOrCharArrayFactory(stringType, null));
        assertThrows(NullPointerException.class, () -> new SerializableTypeFactory(null));
    }

    @Test
    public void builtInFactories() {
        ExtendedTypes types = TestExtendedTypes.of();
        assertInstanceOf(ByteOrCharArrayFactory.CharacterType.class, types.getType(Character.class));
        assertInstanceOf(ByteOrCharArrayFactory.ByteWrapperArrayType.class, types.getType(Byte[].class));
    }

    @Test
    public void userFactoriesFirst() {
        ExtendedType tstType = new MockExtendedType(Character.class);
        ExtendedTypeFactory factory = c -> c == Character.class ? tstType : null;

        ExtendedTypes types = TestExtendedTypes.of(
                new DefaultValueObjectTypeRegistry(List.of()),
                List.of(factory));

        assertSame(tstType, types.getType(Character.class));
    }

    static class SerializableValue implements Serializable {
    }
}
