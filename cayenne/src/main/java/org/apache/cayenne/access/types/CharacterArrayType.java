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

import org.apache.cayenne.util.ArrayUtil;

import java.util.Objects;

/**
 * An ExtendedType of Character[], stored as a String by the String type of the Database.
 *
 * @since 6.0
 */
public class CharacterArrayType extends ExtendedTypeDecorator<Character[], String> {

    public CharacterArrayType(ExtendedType<String> stringType) {
        super(Objects.requireNonNull(stringType, "No ExtendedType of String"));
    }

    @Override
    public String getClassName() {
        return "java.lang.Character[]";
    }

    @Override
    String fromJavaObject(Character[] object) {
        if (object == null) {
            return null;
        }

        StringBuilder buffer = new StringBuilder(object.length);
        for (Character aChar : object) {
            buffer.append(aChar != null ? aChar : 0);
        }

        return buffer.toString();
    }

    @Override
    Character[] toJavaObject(String object) {
        if (object == null) {
            return null;
        }

        Character[] chars = new Character[object.length()];
        for (int i = 0; i < object.length(); i++) {
            chars[i] = object.charAt(i);
        }

        return chars;
    }

    @Override
    public String toString(Character[] value) {
        if (value == null) {
            return "NULL";
        }

        StringBuilder buffer = new StringBuilder();
        ArrayUtil.appendTruncated(buffer, value);
        return buffer.toString();
    }
}
