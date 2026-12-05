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

import org.apache.cayenne.mcp.TestMcpClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CreateProjectMcpIT {

    @RegisterExtension
    TestMcpClient client = new TestMcpClient();

    @TempDir
    Path tempDir;

    @Test
    public void toolsListIncludesCreateProject() {
        client.send("""
                {"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}""");

        String response = client.readLine(5_000);
        assertTrue(response.contains("\"create_project\""), "tools/list missing 'create_project': " + response);
    }

    @Test
    public void create() {
        Path projectFile = tempDir.resolve("cayenne-myproject.xml");
        client.sendToolCall(3, "create_project", projectFile, "mymap");

        assertEquals("""
                {
                  "status" : "created",
                  "version" : "15",
                  "projectPath" : "%s",
                  "dataMapPath" : "%s",
                  "error" : null
                }""".formatted(json(projectFile), json(tempDir.resolve("mymap.map.xml"))),
                client.readLineAsJson(5_000));

        assertTrue(Files.exists(projectFile));
    }

    @Test
    public void createWithDefaultPackage() throws Exception {
        Path projectFile = tempDir.resolve("cayenne-myproject.xml");
        client.send("""
                {"jsonrpc":"2.0","id":5,"method":"tools/call","params":{\
                "name":"create_project","arguments":{\
                "projectPath":"%s","dataMap":"mymap","defaultPackage":"com.example.model"}}}""".formatted(
                json(projectFile)));

        assertTrue(client.readLineAsJson(5_000).contains("\"status\" : \"created\""));
        assertTrue(Files.readString(tempDir.resolve("mymap.map.xml")).contains("defaultPackage=\"com.example.model\""));
    }

    @Test
    public void projectExists() throws Exception {
        Path projectFile = Files.writeString(tempDir.resolve("cayenne-myproject.xml"), "x");
        client.sendToolCall(4, "create_project", projectFile, "mymap");

        assertEquals("""
                {
                  "status" : "error",
                  "version" : "15",
                  "projectPath" : null,
                  "dataMapPath" : null,
                  "error" : {
                    "code" : "project_exists",
                    "message" : "File already exists: %s"
                  }
                }""".formatted(json(projectFile)), client.readLineAsJson(5_000));
    }

    private static String json(Path path) {
        return path.toString().replace("\\", "\\\\");
    }
}
