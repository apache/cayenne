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

package org.apache.cayenne.gen;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.apache.cayenne.gen.mock.TestClassGenerationAction;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.project.cgen.Cgen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;
import org.apache.cayenne.map.NamedSelectQuery;

import static org.junit.jupiter.api.Assertions.*;

public class ClassGenerationActionTest extends CgenCase {

	@TempDir
	public File tempFolder;

	protected ClassGenerationAction action;
	protected Collection<StringWriter> writers;

	protected CgenConfiguration cgenConfiguration;

	@BeforeEach
	public void setUp() throws Exception {
		writers = new ArrayList<>(3);
		cgenConfiguration = new CgenConfiguration();
		action = newTestAction();
	}

	@AfterEach
	public void tearDown() throws Exception {
		action = null;
		writers = null;
	}

	private ClassGenerationAction newAction() {
		return new ClassGenerationAction(
				cgenConfiguration,
				getUnitTestInjector().getInstance(ToolsUtilsFactory.class),
				getUnitTestInjector().getInstance(MetadataUtils.class),
				NOPLogger.NOP_LOGGER);
	}

	private ClassGenerationAction newTestAction() {
		return new TestClassGenerationAction(
				cgenConfiguration,
				getUnitTestInjector().getInstance(ToolsUtilsFactory.class),
				getUnitTestInjector().getInstance(MetadataUtils.class),
				NOPLogger.NOP_LOGGER,
				writers);
	}

	@Test
	public void encoding() throws Exception {
		ObjEntity entity = new ObjEntity("TE1");
		entity.setClassName("org.example.TestClass1");
		cgenConfiguration.setOutputDir(tempFolder.toPath());
		Path superclass = tempFolder.toPath().resolve("org/example/auto/_TestClass1.java");

		ClassGenerationAction action = newAction();
		action.setDefaultEncoding("UTF-16LE");
		action.execute(new EntityArtifact(entity));
		assertTrue(Files.readString(superclass, StandardCharsets.UTF_16LE).contains("class _TestClass1"));

		// the configuration takes precedence
		cgenConfiguration.setEncoding("UTF-16BE");
		action.execute(new EntityArtifact(entity));
		assertTrue(Files.readString(superclass, StandardCharsets.UTF_16BE).contains("class _TestClass1"));
	}

	@Test
	public void executeArtifactPairsImports() throws Exception {

		ObjEntity testEntity1 = new ObjEntity("TE1");
		testEntity1.setClassName("org.example.TestClass1");

		cgenConfiguration.setMakePairs(true);
		cgenConfiguration.setSuperPkg("org.example.auto");

		List<String> generated = execute(new EntityArtifact(testEntity1));
		assertNotNull(generated);
		assertEquals(2, generated.size());

		String superclass = generated.get(0);
		assertTrue(superclass.contains("package org.example.auto;"), superclass);
		assertTrue(superclass.contains("import org.apache.cayenne.PersistentObject;"), superclass);

		String subclass = generated.get(1);
		assertTrue(subclass.contains("package org.example;"), subclass);
		assertTrue(subclass.contains("import org.example.auto._TestClass1;"), subclass);
	}

	@Test
	public void executeArtifactPairsMapRelationships() throws Exception {

		ObjEntity testEntity1 = new ObjEntity("TE1");
		testEntity1.setClassName("org.example.TestClass1");

		final ObjEntity testEntity2 = new ObjEntity("TE1");
		testEntity2.setClassName("org.example.TestClass2");

		ObjRelationship relationship = new ObjRelationship("xMap") {

			@Override
			public boolean isToMany() {
				return true;
			}

			@Override
			public ObjEntity getTargetEntity() {
				return testEntity2;
			}
		};
		relationship.setCollectionType("java.util.Map");
		testEntity1.addRelationship(relationship);

		cgenConfiguration.setMakePairs(true);

		List<String> generated = execute(new EntityArtifact(testEntity1));
		assertNotNull(generated);
		assertEquals(2, generated.size());

		String superclass = generated.get(0);
		assertTrue(superclass.contains("import java.util.Map;"), superclass);
	}

	@Test
	public void executeArtifactPairsAttribute() throws Exception {

		ObjEntity testEntity1 = new ObjEntity("TE1");
		testEntity1.setClassName("org.example.TestClass1");

		ObjAttribute attr = new ObjAttribute();
		attr.setName("ID");
		attr.setType("int");

		ObjAttribute attr1 = new ObjAttribute();
		attr1.setName("name");
		attr1.setType("char");

		testEntity1.addAttribute(attr);
		testEntity1.addAttribute(attr1);

		cgenConfiguration.setMakePairs(true);

		List<String> generated = execute(new EntityArtifact(testEntity1));
		assertNotNull(generated);
		assertEquals(2, generated.size());
		String superclass = generated.get(0);

		assertTrue(superclass.contains("public void setID(int ID)"), superclass);
		assertTrue(superclass.contains("this.ID = ID;"), superclass);

		assertTrue(superclass.contains("public int getID()"), superclass);
		assertTrue(superclass.contains("return this.ID;"), superclass);

		assertTrue(superclass.contains("public void setName(char name)"), superclass);
		assertTrue(superclass.contains("this.name = name;"), superclass);

		assertTrue(superclass.contains("public char getName()"), superclass);
		assertTrue(superclass.contains("return this.name;"), superclass);

	}

	@Test
	public void executeArtifactPairsComment() throws Exception {

		ObjEntity testEntity1 = new ObjEntity("TE1");
		testEntity1.setClassName("org.example.TestClass1");
		testEntity1.setComment("A test entity");

		cgenConfiguration.setMakePairs(true);

		List<String> generated = execute(new EntityArtifact(testEntity1));
		assertEquals(2, generated.size());

		// the comment goes to the superclass Javadoc
		String superclass = generated.get(0);
		assertTrue(superclass.contains(" * A test entity"), superclass);
		assertFalse(generated.get(1).contains("A test entity"), generated.get(1));
	}

	@Test
	public void executeArtifactPairsInlineTemplates() throws Exception {

		Cgen descriptor = new Cgen();
		descriptor.setTemplate("subclass template");
		descriptor.setSuperTemplate("superclass template");
		cgenConfiguration = new CgenConfiguration(descriptor, new DataMap("testmap"));
		action = newTestAction();

		ObjEntity testEntity1 = new ObjEntity("TE1");
		testEntity1.setClassName("org.example.TestClass1");

		assertEquals(List.of("superclass template", "subclass template"), execute(new EntityArtifact(testEntity1)));
	}

	@Test
	public void executeDataMapQueryNames() throws Exception {
		runDataMapTest();
	}

	private void runDataMapTest() throws Exception {
		NamedQuery namedQuery = new NamedSelectQuery();
		namedQuery.setName("TestQuery");

		DataMap map = new DataMap();
		map.addNamedQuery(namedQuery);
		map.setName("testmap");
		List<String> generated;
		map.setDefaultPackage("testpackage");
		generated = execute(new DataMapArtifact(map, map.getNamedQueries()));
		assertEquals(2, generated.size());
		assertTrue(generated.get(0).contains("public static final String TEST_QUERY_QUERYNAME = \"TestQuery\""));
	}

	protected List<String> execute(Artifact artifact) throws Exception {

		action.execute(artifact);

		List<String> strings = new ArrayList<>(writers.size());
		for (StringWriter writer : writers) {
			strings.add(writer.toString());
		}
		return strings;
	}

	@Test
	public void fileForSuperclass() throws Exception {

		TemplateType templateType = TemplateType.DATAMAP_SUPERCLASS;

		cgenConfiguration.setRootPath(tempFolder.toPath());
		cgenConfiguration.setOutputDir(Paths.get("."));
		action = newAction();
		ObjEntity testEntity1 = new ObjEntity("TEST");
		testEntity1.setClassName("TestClass1");
		action.context.put(Artifact.SUPER_PACKAGE_KEY, "");
		action.context.put(Artifact.SUPER_CLASS_KEY, "TestClass1");

		File outFile = new File(tempFolder + "/TestClass1.java");
		assertFalse(outFile.exists());

		try(Writer out = action.openWriter(templateType)) {
			out.write("// generated");
			// the file is written on close, not on open
			assertFalse(outFile.exists());
		}
		assertEquals("// generated", Files.readString(outFile.toPath()));

		// superclasses are regenerated unconditionally
		try(Writer out = action.openWriter(templateType)) {
			assertNotNull(out);
			out.write("// regenerated");
		}
		assertEquals("// regenerated", Files.readString(outFile.toPath()));
	}

	@Test
	public void unchangedFileLeftAlone() throws Exception {

		TemplateType templateType = TemplateType.DATAMAP_SUPERCLASS;

		cgenConfiguration.setRootPath(tempFolder.toPath());
		cgenConfiguration.setOutputDir(Paths.get("."));
		action = newAction();
		action.context.put(Artifact.SUPER_PACKAGE_KEY, "");
		action.context.put(Artifact.SUPER_CLASS_KEY, "TestClass1");

		File outFile = new File(tempFolder + "/TestClass1.java");
		try(Writer out = action.openWriter(templateType)) {
			out.write("// generated");
		}

		// backdate the file, so that an actual rewrite would be detectable
		assertTrue(outFile.setLastModified(outFile.lastModified() - 5_000L));
		long backdated = outFile.lastModified();

		try(Writer out = action.openWriter(templateType)) {
			out.write("// generated");
		}

		assertEquals(backdated, outFile.lastModified(), "Identical file must not be rewritten");
		assertEquals("// generated", Files.readString(outFile.toPath()));
	}

	@Test
	public void fileForClass() throws Exception {

		TemplateType templateType = TemplateType.DATAMAP_SINGLE_CLASS;

		cgenConfiguration.setRootPath(tempFolder.toPath());
		cgenConfiguration.setOutputDir(Paths.get("."));
		action = newAction();
		ObjEntity testEntity1 = new ObjEntity("TEST");
		testEntity1.setClassName("TestClass1");
		action.context.put(Artifact.SUB_PACKAGE_KEY, "");
		action.context.put(Artifact.SUB_CLASS_KEY, "TestClass1");

		File outFile = new File(tempFolder + "/TestClass1.java");
		assertFalse(outFile.exists());

		try(Writer out = action.openWriter(templateType)) {
			out.write("// generated");
		}
		assertTrue(outFile.exists());

		// existing subclasses are preserved when generating class pairs...
		assertNull(action.openWriter(templateType));

		// ... and when generating single classes without "overwrite"
		cgenConfiguration.setMakePairs(false);
		assertNull(action.openWriter(templateType));

		// "overwrite" regenerates the subclass unconditionally
		cgenConfiguration.setOverwrite(true);
		try(Writer out = action.openWriter(templateType)) {
			assertNotNull(out);
			out.write("// regenerated");
		}
		assertEquals("// regenerated", Files.readString(outFile.toPath()));
	}
}
