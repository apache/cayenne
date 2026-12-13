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

package org.apache.cayenne.mcp.tools.createproject;

import org.apache.cayenne.di.Injector;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.mcp.project.McpProjectLoaderModule;
import org.apache.cayenne.mcp.tools.createproject.protocol.CreateProjectErrorCode;
import org.apache.cayenne.mcp.tools.createproject.protocol.CreateProjectResult;
import org.apache.cayenne.mcp.tools.upgrade.UpgradeProjectTool;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.projecttools.ProjectToolsModule;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.spi.ModuleLoader;
import org.apache.cayenne.tools.CayenneToolsModuleProvider;
import org.apache.cayenne.di.Module;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CreateProjectToolTest {

    // DI bootstrap is expensive, so the tools are shared by the tests
    private static CreateProjectTool tool;
    private static Injector loaderInjector;

    @TempDir
    Path tempDir;

    @BeforeAll
    public static void createTool() {
        tool = new CreateProjectTool();
        ClassLoader classLoader = CreateProjectToolTest.class.getClassLoader();
        List<Module> modules = new ArrayList<>(
                new ModuleLoader().load(CayenneToolsModuleProvider.class, classLoader));
        modules.add(new ProjectToolsModule());
        modules.add(new McpProjectLoaderModule());
        loaderInjector = DIBootstrap.createInjector(modules);
    }

    @Test
    public void create() throws Exception {
        Path projectFile = tempDir.resolve("src/main/resources/cayenne-myproject.xml");

        CreateProjectResult result = tool.run(projectFile.toString(), "mymap", null);

        assertNull(result.error());
        assertEquals("created", result.status());
        assertEquals("15", result.version());
        assertEquals(projectFile.toString(), result.projectPath());
        assertEquals(List.of("cayenne-myproject.xml"), List.of(projectFile.getParent().toFile().list()));

        String xml = Files.readString(projectFile);
        assertTrue(xml.contains("http://cayenne.apache.org/schema/15/project"));
        assertTrue(xml.contains("<dataMap name=\"mymap\""));

        Project project = loaderInjector.getInstance(ProjectLoader.class)
                .load(projectFile.toUri().toURL());
        assertEquals(List.of("mymap"), project.getDataMaps().stream().map(DataMap::getName).toList());
        assertTrue(project.getDataMap("mymap").getObjEntities().isEmpty());
        assertNull(project.getDataMap("mymap").getDefaultPackage());

        assertEquals("up_to_date", new UpgradeProjectTool().run(projectFile.toString()).status());
    }

    @Test
    public void defaultPackage() throws Exception {
        Path projectFile = tempDir.resolve("cayenne-p.xml");

        CreateProjectResult result = tool.run(projectFile.toString(), "m", "com.example.model");
        assertEquals("created", result.status());

        Project project = loaderInjector.getInstance(ProjectLoader.class)
                .load(projectFile.toUri().toURL());
        assertEquals("com.example.model", project.getDataMap("m").getDefaultPackage());
    }

    @Test
    public void blankDefaultPackage() {
        CreateProjectResult result = tool.run(tempDir.resolve("cayenne-p.xml").toString(), "m", " ");
        assertEquals("created", result.status());
    }

    @Test
    public void badDefaultPackage() {
        String projectPath = tempDir.resolve("cayenne-p.xml").toString();
        assertError(CreateProjectErrorCode.invalid_default_package, tool.run(projectPath, "m", "com.example-x"));
        assertError(CreateProjectErrorCode.invalid_default_package, tool.run(projectPath, "m", "com.class"));
        assertEquals(0, tempDir.toFile().list().length);
    }

    @Test
    public void relativePath() {
        assertError(CreateProjectErrorCode.invalid_project_path, tool.run("cayenne-p.xml", "m", null));
    }

    @Test
    public void badFileName() {
        assertError(CreateProjectErrorCode.invalid_project_path,
                tool.run(tempDir.resolve("project.txt").toString(), "m", null));
        assertError(CreateProjectErrorCode.invalid_project_path,
                tool.run(tempDir.resolve(".xml").toString(), "m", null));
        assertEquals(0, tempDir.toFile().list().length);
    }

    @Test
    public void anyXmlFileName() {
        CreateProjectResult result = tool.run(tempDir.resolve("model.xml").toString(), "m", null);
        assertEquals("created", result.status());
        assertTrue(Files.exists(tempDir.resolve("model.xml")));
    }

    @Test
    public void badDataMapName() {
        String projectPath = tempDir.resolve("cayenne-p.xml").toString();
        assertError(CreateProjectErrorCode.invalid_data_map_name, tool.run(projectPath, "", null));
        assertEquals(0, tempDir.toFile().list().length);
    }

    @Test
    public void projectExists() throws IOException {
        Path projectFile = tempDir.resolve("cayenne-p.xml");
        Files.writeString(projectFile, "x");

        assertError(CreateProjectErrorCode.project_exists, tool.run(projectFile.toString(), "m", null));
        assertEquals("x", Files.readString(projectFile));
    }

    private static void assertError(CreateProjectErrorCode expected, CreateProjectResult result) {
        assertEquals("error", result.status());
        assertEquals(expected, result.error().code(), result.error().message());
        assertNull(result.projectPath());
    }
}
