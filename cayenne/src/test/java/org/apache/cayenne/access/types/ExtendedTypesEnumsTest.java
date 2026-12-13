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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.cayenne.access.types.InnerEnumHolder.InnerEnum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class ExtendedTypesEnumsTest {

	private ExtendedTypes types;

	@BeforeEach
	public void before() {
		this.types = TestExtendedTypes.of();
	}

	@Test
	public void registeredType_NoFactory() {
		assertSame(types.getTypeForValue(null), types.getType(Object.class.getName()));
	}

	@Test
	public void registeredType_Enum() {

		ExtendedType type1 = types.getType(MockEnum.class.getName());
		assertTrue(type1 instanceof EnumType);
		assertEquals(MockEnum.class, ((EnumType<?>) type1).enumClass);

		ExtendedType type2 = types.getType(MockEnum2.class.getName());
		assertNotSame(type1, type2);
	}

	@Test
	public void registeredType_InnerEnumNames() {

		ExtendedType type = types.getType(InnerEnumHolder.InnerEnum.class.getName());
		assertTrue(type instanceof EnumType);
		assertEquals(InnerEnumHolder.InnerEnum.class, ((EnumType<?>) type).enumClass);

		// use a string name with $
		ExtendedType type1 = types.getType(InnerEnumHolder.class.getName() + "$InnerEnum");
		assertNotNull(type1);
		assertEquals(type.getClassName(), type1.getClassName());

		// use a string name with .
		ExtendedType type2 = types.getType(InnerEnumHolder.class.getName() + ".InnerEnum");
		assertNotNull(type2);
		assertEquals(type.getClassName(), type2.getClassName());
	}

	@Test
	public void getType() {
		ExtendedType type = types.getType(MockEnum.class);
		assertNotNull(type);
		assertTrue(type instanceof EnumType);

		assertSame(type, types.getType(MockEnum.class));
		assertSame(type, types.getType(MockEnum.class.getName()));
	}

	@Test
	public void getRegisteredType_InnerEnum() {

		// the type is created once and reused for all the names of the class (CAY-2066)
		ExtendedType byType = types.getType(InnerEnum.class);
		assertSame(byType, types.getType(InnerEnum.class));
		assertSame(byType, types.getType(InnerEnumHolder.class.getName() + "$InnerEnum"));
		assertSame(byType, types.getType(InnerEnumHolder.class.getName() + ".InnerEnum"));
	}
}
