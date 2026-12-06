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
package org.apache.cayenne;

import org.apache.cayenne.di.Key;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class CayenneRuntimeBuilderTest {

	private CayenneRuntime runtime;

	@AfterEach
	public void stopRuntime() {

		// even without the real configs, the runtime starts EventManager threads that need to be shutdown
		if (runtime != null) {
			runtime.shutdown();
		}
	}

	@Test
	public void noLocation() {

		// this is meaningless (no DataSource), but should work...
		runtime = new CayenneRuntimeBuilder(null).build();
		assertTrue(runtime.getMapping().schema().maps().isEmpty());
	}

	@Test
	public void singleLocation() {
		runtime = new CayenneRuntimeBuilder(null).addProject("cayenne-testmap.xml").build();
		assertEquals(List.of("testmap"), mapNames(runtime));
	}

	@Test
	public void multipleLocations() {
		runtime = new CayenneRuntimeBuilder(null).addProjects("cayenne-testmap.xml", "cayenne-compound.xml").build();
		assertEquals(List.of("compound", "testmap"), mapNames(runtime));
	}

	@Test
	public void missingLocation() {
		CayenneRuntimeBuilder builder = new CayenneRuntimeBuilder(null).addProject("no-such-project.xml");
		assertThrows(CayenneRuntimeException.class, builder::build);
	}

	@Test
	public void extraModules() {

		Module m = binder -> binder.bind(Key.get(String.class, "test")).toInstance("xyz");

		runtime = new CayenneRuntimeBuilder(null).addModule(m).build();
		assertEquals("xyz", runtime.getInjector().getInstance(Key.get(String.class, "test")));
	}

	@Test
	public void unnamedDomain_NoLocation() {
		runtime = new CayenneRuntimeBuilder(null).build();
		assertEquals("cayenne", runtime.getName());
	}

	@Test
	public void namedDomain_NoLocation() {
		runtime = new CayenneRuntimeBuilder("myd").build();
		assertEquals("myd", runtime.getName());
	}

	@Test
	public void unnamedDomain_SingleLocation() {
		runtime = new CayenneRuntimeBuilder(null).addProject("cayenne-testmap.xml").build();
		assertEquals("testmap", runtime.getName());
	}

	@Test
	public void unnamedDomain_MultipleLocations() {
		runtime = new CayenneRuntimeBuilder(null).addProjects("cayenne-testmap.xml", "cayenne-compound.xml").build();
		assertEquals("cayenne", runtime.getName());
	}

	@Test
	public void namedDomain_NameProperty() {
		runtime = new CayenneRuntimeBuilder("myd")
				.addModule(b -> CoreModule.extend(b).setProperty(RuntimeProperties.DOMAIN_NAME_PROPERTY, "fromprop"))
				.build();
		assertEquals("fromprop", runtime.getName());
	}

	private static List<String> mapNames(CayenneRuntime runtime) {
		return runtime.getMapping().schema().maps().stream().map(CompiledDataMap::name).sorted().toList();
	}
}
