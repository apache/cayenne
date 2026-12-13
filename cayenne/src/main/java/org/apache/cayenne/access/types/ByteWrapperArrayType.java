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
 * An ExtendedType of Byte[], stored by the byte[] type of the Database.
 *
 * @since 6.0
 */
public class ByteWrapperArrayType extends ExtendedTypeDecorator<Byte[], byte[]> {

    public ByteWrapperArrayType(ExtendedType<byte[]> byteArrayType) {
        super(Objects.requireNonNull(byteArrayType, "No ExtendedType of byte[]"));
    }

    @Override
    public String getClassName() {
        return "java.lang.Byte[]";
    }

    @Override
    byte[] fromJavaObject(Byte[] bytes) {
        if (bytes == null) {
            return null;
        }

        byte[] buffer = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            buffer[i] = bytes[i] != null ? bytes[i] : 0;
        }

        return buffer;
    }

    @Override
    Byte[] toJavaObject(byte[] bytes) {
        if (bytes == null) {
            return null;
        }

        Byte[] byteWrappers = new Byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            byteWrappers[i] = bytes[i];
        }

        return byteWrappers;
    }

    @Override
    public String toString(Byte[] value) {
        if (value == null) {
            return "NULL";
        }

        StringBuilder buffer = new StringBuilder();
        ArrayUtil.appendTruncated(buffer, value);
        return buffer.toString();
    }
}
