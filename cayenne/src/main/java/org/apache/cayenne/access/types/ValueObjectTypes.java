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
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.cayenne.di.Inject;

/**
 * Stores the descriptors of the value object classes, used to convert the value objects into values that can be used
 * directly with JDBC, to compare them and to build the query cache keys. Includes the standard types of BigInteger,
 * BigDecimal, Period and Character, and the types added with {@code CoreModuleExtender.addValueObjectType(..)}.
 *
 * @see ValueObjectType
 * @since 6.0
 */
public class ValueObjectTypes {

    // the types by the name of their value class
    private final Map<String, ValueObjectType<?, ?>> types;

    /**
     * Creates the standard value object types (of BigInteger, BigDecimal, Period and Character), followed by the
     * given types, that replace a standard type of the same value class.
     */
    public ValueObjectTypes(@Inject List<ValueObjectType<?, ?>> addedTypes) {
        this.types = new HashMap<>();

        types.put(BigInteger.class.getName(), new BigIntegerValueType());
        types.put(BigDecimal.class.getName(), new BigDecimalValueType());
        types.put(Period.class.getName(), new PeriodValueType());
        types.put(Character.class.getName(), new CharacterValueType());

        addedTypes.forEach(t -> types.put(t.getValueType().getName(), t));
    }

    /**
     * Returns all the value object types.
     */
    public Collection<ValueObjectType<?, ?>> getTypes() {
        return types.values();
    }

    /**
     * Returns the descriptor of the value object class, or null if the class is not a value object class.
     */
    @SuppressWarnings("unchecked")
    public <T> ValueObjectType<T, ?> getType(Class<? extends T> valueClass) {
        return (ValueObjectType<T, ?>) types.get(valueClass.getName());
    }
}
