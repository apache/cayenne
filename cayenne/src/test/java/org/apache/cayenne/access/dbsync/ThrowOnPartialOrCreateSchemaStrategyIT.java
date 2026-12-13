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

package org.apache.cayenne.access.dbsync;

import org.apache.cayenne.CayenneRuntimeException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ThrowOnPartialOrCreateSchemaStrategyIT extends SchemaUpdateStrategyBase {

	@Test
	public void allTables() throws Exception {
		createOneTable("SUS1");
		createOneTable("SUS2");

		updateSchema(new ThrowOnPartialOrCreateSchemaStrategy(database.getSqlLogger()));
		assertEquals(2, existingTables().size());
	}

	@Test
	public void noTables() throws Exception {
		ThrowOnPartialOrCreateSchemaStrategy strategy = new ThrowOnPartialOrCreateSchemaStrategy(database.getSqlLogger());

		updateSchema(strategy);
		assertTrue(tablesMap().get("SUS1"));
		assertEquals(2, existingTables().size());

		// a rerun on a full schema is a no-op
		updateSchema(strategy);
		assertEquals(2, existingTables().size());
	}

	@Test
	public void oneTable() {
		createOneTable("SUS1");

		assertThrows(CayenneRuntimeException.class,
				() -> updateSchema(new ThrowOnPartialOrCreateSchemaStrategy(database.getSqlLogger())));
	}
}
