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

import org.apache.cayenne.util.Util;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stores the ExtendedTypes of a Database, implementing an algorithm to determine the right type for a given Java
 * class. See {@link #getType(String)} documentation for lookup algorithm details. Immutable, though it
 * caches internally the types created by the type factories.
 *
 * @since 6.0
 */
public class ExtendedTypes {

	// the types registered explicitly, keyed by the Java class name
	private final Map<String, ExtendedType<?>> types;

	// consulted in order for a class with no registered type
	private final List<ExtendedTypeFactory> factories;

	private final ExtendedType<?> defaultType;

	// a cache of the types resolved via the factories (or to the default type)
	private final Map<String, ExtendedType<?>> resolvedTypes;

	/**
	 * Creates the ExtendedTypes of a database.
	 *
	 * @param types     the ExtendedTypes, keyed by the name of their Java class
	 * @param factories the factories consulted in the list order for a class with no type in the map
	 */
	public ExtendedTypes(Map<String, ExtendedType<?>> types, List<ExtendedTypeFactory> factories) {
		this.types = types;
		this.factories = factories;
		this.defaultType = new ObjectType();
		this.resolvedTypes = new ConcurrentHashMap<>();
	}

	/**
	 * Returns a guaranteed non-null ExtendedType instance for a given Java class name. Primitive class names are
	 * internally replaced by the non-primitive counterparts. The following lookup sequence is used to determine the
	 * type:
	 * <ul>
	 * <li>First the method checks for an ExtendedType explicitly registered with the map for a given class name.</li>
	 * <li>Second, the method tries to obtain a type by iterating through the {@link ExtendedTypeFactory} instances.
	 * The first non-null type returned by a factory is used.</li>
	 * <li>If all the methods above failed, the default type is returned that relies on default JDBC driver mapping to
	 * set and get objects.</li>
	 * </ul>
	 * <i>Note that for array types class name must be in the form 'MyClass[]'</i>.
	 */
	public ExtendedType<?> getType(String javaClassName) {

		if (javaClassName == null) {
			return defaultType;
		}

		String name = canonicalizedTypeName(javaClassName);

		ExtendedType<?> type = types.get(name);
		return type != null ? type : resolvedTypes.computeIfAbsent(name, this::createType);
	}

	/**
	 * Returns a type registered for the class name. If no such type exists, returns the default type. It is guaranteed
	 * that this method returns a non-null ExtendedType instance.
	 */
	public ExtendedType<?> getType(Class<?> javaClass) {
		return getType(javaClass.getCanonicalName());
	}

	/**
	 * Returns a type for the value, which may be null: the type of the value class, or for a null value, the default
	 * type that relies on the default JDBC driver mapping. It is guaranteed that this method returns a non-null
	 * ExtendedType instance.
	 */
	public ExtendedType<?> getTypeForValue(Object value) {
		return value != null ? getType(value.getClass()) : defaultType;
	}

	// creates a type for a class with no registered type, using the type factories, falling back to the default type
	private ExtendedType<?> createType(String className) {

		Class<?> typeClass;
		try {
			typeClass = Util.getJavaClass(className);
		} catch (Throwable th) {
			// ignore exceptions...
			return defaultType;
		}

		for (ExtendedTypeFactory factory : factories) {
			ExtendedType<?> type = factory.getType(typeClass);
			if (type != null) {
				return type;
			}
		}

		return defaultType;
	}

	// for the class name returns a name "canonicalized" for the purpose of ExtendedType lookup
	private String canonicalizedTypeName(String className) {
		return switch (className) {
			case "long" -> Long.class.getName();
			case "double" -> Double.class.getName();
			case "byte" -> Byte.class.getName();
			case "boolean" -> Boolean.class.getName();
			case "float" -> Float.class.getName();
			case "short" -> Short.class.getName();
			case "int" -> Integer.class.getName();
			case "char" -> Character.class.getName();
			default -> className.replace('$', '.');
		};
	}
}
