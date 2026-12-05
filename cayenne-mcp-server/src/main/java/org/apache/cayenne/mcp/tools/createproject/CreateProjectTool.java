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

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.mcp.project.McpProjectLoaderModule;
import org.apache.cayenne.mcp.tools.createproject.protocol.CreateProjectError;
import org.apache.cayenne.mcp.tools.createproject.protocol.CreateProjectErrorCode;
import org.apache.cayenne.mcp.tools.createproject.protocol.CreateProjectResult;
import org.apache.cayenne.project.ConfigurationNameMapper;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.upgrade.UpgradeHandler;
import org.apache.cayenne.projecttools.ProjectSaver;
import org.apache.cayenne.projecttools.ProjectToolsModule;
import org.apache.cayenne.resource.URLResource;
import org.apache.cayenne.tools.ToolsInjectorBuilder;

import javax.lang.model.SourceVersion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * MCP tool that creates a new empty Cayenne project with a single empty DataMap, saved in the current project format,
 * the same as CayenneModeler does for a new project.
 *
 * @since 6.0
 */
public class CreateProjectTool {

    public static final String NAME = "create_project";

    private static final String PROJECT_PREFIX = "cayenne-";
    private static final String PROJECT_SUFFIX = ".xml";

    private final Injector injector;

    public CreateProjectTool() {
        this.injector = new ToolsInjectorBuilder()
                .addModule(new ProjectToolsModule())
                .addModule(new McpProjectLoaderModule())
                .create();
    }

    public static McpServerFeatures.SyncToolSpecification spec(McpJsonMapper jsonMapper) {
        CreateProjectTool tool = new CreateProjectTool();

        McpSchema.Tool descriptor = McpSchema.Tool.builder(
                        NAME,
                        Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "projectPath", Map.of(
                                                "type", "string",
                                                "description", """
                                                        Absolute path of the project descriptor to create. The file \
                                                        name must be "cayenne-<project name>.xml". Missing parent \
                                                        directories are created"""),
                                        "dataMap", Map.of(
                                                "type", "string",
                                                "description", """
                                                        Name of the DataMap to create. Its file \
                                                        "<name>.map.xml" is saved next to the project descriptor"""),
                                        "defaultPackage", Map.of(
                                                "type", List.of("string", "null"),
                                                "description", """
                                                        Optional Java package of the classes generated for the \
                                                        DataMap entities, e.g. "com.example.model\"""")
                                ),
                                "required", List.of("projectPath", "dataMap")
                        ))
                .description("""
                        Create a new empty Cayenne project with a single empty DataMap, in the current project \
                        format. Use it instead of writing the project XML by hand. Never overwrites existing files. \
                        Returns the paths of the created project descriptor and DataMap files.""")
                .build();

        return new McpServerFeatures.SyncToolSpecification(descriptor, (exchange, request) -> {
            Map<String, Object> args = request.arguments();
            String projectPath = args != null ? (String) args.getOrDefault("projectPath", "") : "";
            String dataMap = args != null ? (String) args.getOrDefault("dataMap", "") : "";
            String defaultPackage = args != null ? (String) args.get("defaultPackage") : null;

            CreateProjectResult result = tool.run(projectPath, dataMap, defaultPackage);

            String json;
            try {
                json = jsonMapper.writeValueAsString(result);
            } catch (IOException e) {
                json = """
                        {"status":"error","error":{"code":"create_failed",\
                        "message":"Serialization failed: %s"}}""".formatted(e.getMessage());
            }

            return McpSchema.CallToolResult.builder()
                    .content(List.of(McpSchema.TextContent.builder(json).build()))
                    .isError(false)
                    .build();
        });
    }

    /**
     * Creates a project with a single DataMap at the given path.
     *
     * @param defaultPackage the DataMap default package, or null for none
     */
    public CreateProjectResult run(String projectPath, String dataMapName, String defaultPackage) {

        Path projectFile;
        try {
            projectFile = Path.of(projectPath);
        } catch (InvalidPathException e) {
            return error(CreateProjectErrorCode.invalid_project_path, "Invalid path: " + projectPath);
        }

        if (!projectFile.isAbsolute()) {
            return error(CreateProjectErrorCode.invalid_project_path, "Path is not absolute: " + projectPath);
        }

        String fileName = projectFile.getFileName().toString();
        if (!fileName.startsWith(PROJECT_PREFIX)
                || !fileName.endsWith(PROJECT_SUFFIX)
                || fileName.length() <= PROJECT_PREFIX.length() + PROJECT_SUFFIX.length()) {
            return error(CreateProjectErrorCode.invalid_project_path, """
                    The project file name must be "cayenne-<project name>.xml", got "%s\"""".formatted(fileName));
        }

        if (dataMapName == null || dataMapName.isBlank()) {
            return error(CreateProjectErrorCode.invalid_data_map_name, "DataMap name is empty");
        }

        if (dataMapName.contains("/") || dataMapName.contains("\\")) {
            return error(CreateProjectErrorCode.invalid_data_map_name,
                    "DataMap name must not contain path separators: " + dataMapName);
        }

        if (defaultPackage != null && defaultPackage.isBlank()) {
            defaultPackage = null;
        }

        if (defaultPackage != null && !SourceVersion.isName(defaultPackage)) {
            return error(CreateProjectErrorCode.invalid_default_package,
                    "Not a valid Java package name: " + defaultPackage);
        }

        Project project = new Project();
        project.setName(fileName.substring(PROJECT_PREFIX.length(), fileName.length() - PROJECT_SUFFIX.length()));

        DataMap dataMap = new DataMap(dataMapName);
        dataMap.setDefaultPackage(defaultPackage);
        dataMap.setProject(project);
        project.getDataMaps().add(dataMap);

        Path dir = projectFile.getParent();
        ConfigurationNameMapper nameMapper = injector.getInstance(ConfigurationNameMapper.class);
        Path dataMapFile = dir.resolve(nameMapper.configurationLocation(dataMap));

        for (Path file : List.of(projectFile, dataMapFile)) {
            if (Files.exists(file)) {
                return error(CreateProjectErrorCode.project_exists, "File already exists: " + file);
            }
        }

        try {
            Files.createDirectories(dir);
            injector.getInstance(ProjectSaver.class).saveAs(project, new URLResource(dir.toUri().toURL()));
        } catch (Exception e) {
            return error(CreateProjectErrorCode.create_failed, message(e));
        }

        return new CreateProjectResult(
                "created",
                UpgradeHandler.CURRENT_VERSION,
                projectFile.toString(),
                dataMapFile.toString(),
                null);
    }

    private static CreateProjectResult error(CreateProjectErrorCode code, String message) {
        return new CreateProjectResult("error", UpgradeHandler.CURRENT_VERSION, null, null,
                new CreateProjectError(code, message));
    }

    private static String message(Exception e) {
        return e.getMessage() != null ? e.getMessage() : e.getClass().getName();
    }
}
