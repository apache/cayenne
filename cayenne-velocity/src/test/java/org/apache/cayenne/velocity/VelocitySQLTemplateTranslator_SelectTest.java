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

package org.apache.cayenne.velocity;

import org.apache.cayenne.access.jdbc.RSColumn;
import org.apache.cayenne.access.translator.TranslatedSQL;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.TestMappings;
import org.apache.cayenne.query.SQLQuery;
import org.apache.cayenne.unit.db.TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

public class VelocitySQLTemplateTranslator_SelectTest {

	private VelocitySQLTemplateTranslator processor;
	private Database database;

	@BeforeEach
	public void before() {
		processor = new VelocitySQLTemplateTranslator();
		database = TestDatabase.genericDatabase();
	}

	@Test
	public void processTemplateUnchanged() throws Exception {
		String sqlTemplate = "SELECT * FROM ME";

		TranslatedSQL compiled = translate(sqlTemplate, Collections.<String, Object> emptyMap());

		assertEquals(sqlTemplate, compiled.sql());
		assertEquals(0, compiled.bindings().length);
		assertEquals(0, compiled.resultColumns().length);
	}

	@Test
	public void processSelectTemplate1() throws Exception {
		String sqlTemplate = "SELECT #result('A') FROM ME";

		TranslatedSQL compiled = translate(sqlTemplate, Collections.<String, Object> emptyMap());

		assertEquals("SELECT A FROM ME", compiled.sql());
		assertEquals(0, compiled.bindings().length);
		assertEquals(1, compiled.resultColumns().length);
		assertEquals("A", compiled.resultColumns()[0].rsName());
		assertSame(database.getExtendedTypes().getDefaultType(), compiled.resultColumns()[0].reader());
	}

	@Test
	public void processSelectTemplate2() throws Exception {
		String sqlTemplate = "SELECT #result('A' 'String') FROM ME";

		TranslatedSQL compiled = translate(sqlTemplate, Collections.<String, Object> emptyMap());

		assertEquals("SELECT A FROM ME", compiled.sql());
		assertEquals(0, compiled.bindings().length);

		assertEquals(1, compiled.resultColumns().length);
		assertEquals("A", compiled.resultColumns()[0].rsName());
		assertSame(database.getExtendedTypes().getRegisteredType(String.class), compiled.resultColumns()[0].reader());
	}

	@Test
	public void processSelectTemplate3() throws Exception {
		String sqlTemplate = "SELECT #result('A' 'String' 'B') FROM ME";

		TranslatedSQL compiled = translate(sqlTemplate, Collections.<String, Object> emptyMap());

		assertEquals("SELECT A AS B FROM ME", compiled.sql());
		assertEquals(0, compiled.bindings().length);

		assertEquals(1, compiled.resultColumns().length);
		RSColumn column = compiled.resultColumns()[0];
		assertEquals("A", column.rsName());
		assertEquals("B", column.dataRowName());
		assertSame(database.getExtendedTypes().getRegisteredType(String.class), column.reader());
	}

	@Test
	public void processSelectTemplate4() throws Exception {
		String sqlTemplate = "SELECT #result('A'), #result('B'), #result('C') FROM ME";

		TranslatedSQL compiled = translate(sqlTemplate, Collections.<String, Object> emptyMap());

		assertEquals("SELECT A, B, C FROM ME", compiled.sql());
		assertEquals(0, compiled.bindings().length);

		assertEquals(3, compiled.resultColumns().length);
		assertEquals("A", compiled.resultColumns()[0].rsName());
		assertEquals("B", compiled.resultColumns()[1].rsName());
		assertEquals("C", compiled.resultColumns()[2].rsName());
	}

	private TranslatedSQL translate(String template, Map<?, ?> params) {
		Map<String, Object> named = new HashMap<>();
		params.forEach((k, v) -> named.put(String.valueOf(k), v));
		return processor.translate(SQLQuery.of(template).params(named).resolve(emptyMapping()), database);
	}

	private TranslatedSQL translate(String template, List<Object> params) {
		return processor.translate(SQLQuery.of(template).paramsList(params).resolve(emptyMapping()), database);
	}

	private static CompiledMapping emptyMapping() {
		return TestMappings.compile();
	}
}
