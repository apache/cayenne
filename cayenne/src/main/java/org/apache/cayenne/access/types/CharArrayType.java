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
 * An ExtendedType of char[], stored as a String by the String type of the Database.
 *
 * @since 6.0
 */
public class CharArrayType extends ExtendedTypeDecorator<char[], String> {

    public CharArrayType(ExtendedType<String> stringType) {
        super(Objects.requireNonNull(stringType, "No ExtendedType of String"));
    }

    @Override
    public String getClassName() {
        return "char[]";
    }

    @Override
    String fromJavaObject(char[] object) {
        return object != null ? new String(object) : null;
    }

    @Override
    char[] toJavaObject(String object) {
        return object != null ? object.toCharArray() : null;
    }

    @Override
    public String toString(char[] value) {
        if (value == null) {
            return "NULL";
        }

        StringBuilder buffer = new StringBuilder();
        ArrayUtil.appendTruncated(buffer, value);
        return buffer.toString();
    }
}
