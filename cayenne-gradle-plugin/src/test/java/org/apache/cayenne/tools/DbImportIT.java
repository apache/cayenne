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

package org.apache.cayenne.tools;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class DbImportIT extends BaseTaskIT {

    @Test
    public void notConfiguredTaskFailure() throws Exception {
        GradleRunner runner = createRunner("dbimport_failure", "cdbimport", "--info");

        BuildResult result = runner.buildAndFail();

        // new version of Gradle (4.3.1 as of 05/12/2017) seems not return task status, so ignore this
//        assertNotNull(result.task(":cdbimport"));
//        assertEquals(TaskOutcome.FAILED, result.task(":cdbimport").getOutcome());

        assertTrue(result.getOutput().contains("No Cayenne project configured in task or in cayenne.defaultProject"));
    }

    @Test
    public void emptyDbTaskSuccess() throws Exception {
        String dbUrl = prepareDerbyDatabase("empty_db");
        GradleRunner runner = createRunner("dbimport_empty_db", "cdbimport", "--info", "-PdbUrl=" + dbUrl);

        BuildResult result = runner.build();

        assertNotNull(result.task(":cdbimport"));
        assertEquals(TaskOutcome.SUCCESS, result.task(":cdbimport").getOutcome());

        File projectFile = new File(projectDir.getAbsolutePath() + "/cayenne-datamap.xml");
        assertTrue(projectFile.exists());
        assertTrue(result.getOutput().contains("Detected changes: No changes to import."));
    }

    @Test
    public void emptyDbTaskWithDependency() throws Exception {
        String dbUrl = prepareDerbyDatabase("empty_db");
        GradleRunner runner = createRunner("dbimport-with-project-dependency", "cdbimport", "--info", "-PdbUrl=" + dbUrl);

        BuildResult result = runner.build();

        assertNotNull(result.task(":cdbimport"));
        assertEquals(TaskOutcome.SUCCESS, result.task(":cdbimport").getOutcome());

        File projectFile = new File(projectDir.getAbsolutePath() + "/cayenne-datamap.xml");
        assertTrue(projectFile.exists());
        assertTrue(result.getOutput().contains("Detected changes: No changes to import."));
    }

    @Test
    public void simpleDbTaskSuccess() throws Exception {
        String dbUrl = prepareDerbyDatabase("test_map_db");
        File projectFile = new File(projectDir.getAbsolutePath() + "/cayenne-datamap.xml");
        copyProject("cayenne-dbimport_exclude_table.xml", projectFile);

        GradleRunner runner = createRunner("dbimport_simple_db", "cdbimport", "--info", "-PdbUrl=" + dbUrl);

        BuildResult result = runner.build();

        assertNotNull(result.task(":cdbimport"));
        assertEquals(TaskOutcome.SUCCESS, result.task(":cdbimport").getOutcome());

        assertTrue(projectFile.exists());

        // Check few lines from reverse engineering output
        assertTrue(result.getOutput().contains("Table: APP.PAINTING"));
        assertTrue(result.getOutput().contains("Db Relationship : toOne  (EXHIBIT.GALLERY_ID, GALLERY.GALLERY_ID)"));
        assertTrue(result.getOutput().contains("Db Relationship : toMany (GALLERY.GALLERY_ID, PAINTING.GALLERY_ID)"));
        assertTrue(result.getOutput().contains("Create Table         ARTIST"));
        assertFalse(result.getOutput().contains("Create Table         PAINTING1"));
        assertTrue(result.getOutput().contains("Skip relation: '.APP.PAINTING1.ARTIST_ID -> .APP.ARTIST.ARTIST_ID # 1'"));
        assertTrue(result.getOutput().contains("Migration Complete Successfully."));
    }

    @Test
    public void ignoredSettings() throws Exception {
        String dbUrl = prepareDerbyDatabase("exclude_Table");
        File projectFile = new File(projectDir.getAbsolutePath() + "/cayenne-datamap.xml");
        assertFalse(projectFile.exists());

        GradleRunner runner = createRunner("dbimport_ignored_settings", "cdbimport", "--info", "-PdbUrl=" + dbUrl);

        BuildResult result = runner.build();

        assertNotNull(result.task(":cdbimport"));
        assertEquals(TaskOutcome.SUCCESS, result.task(":cdbimport").getOutcome());

        assertTrue(projectFile.exists());

        // Check few lines from reverse engineering output
        assertTrue(result.getOutput().contains("Table: SCHEMA_01.TEST1"));
        assertTrue(result.getOutput().contains("Table: SCHEMA_01.TEST2"));
        assertTrue(result.getOutput().contains("Db Relationship : toMany (TEST1.ID, TEST2.TEST1_ID)"));

        assertTrue(result.getOutput().contains("The following 'cdbimport' settings are no longer supported in the "
                + "build file and are ignored: excludeTable, excludeTables, schema, skipRelationshipsLoading."));
    }

    @Test
    public void withProjectTaskSuccess() throws Exception {
        String dbUrl = prepareDerbyDatabase("test_project_db");
        File project = new File(projectDir.getAbsolutePath() + "/cayenne-project.xml");
        copyProject("cayenne-dbimport_exclude_table.xml", project);

        GradleRunner runner = createRunner("dbimport_with_project", "cdbimport", "--info", "-PdbUrl=" + dbUrl);

        BuildResult result = runner.build();

        assertNotNull(result.task(":cdbimport"));
        assertEquals(TaskOutcome.SUCCESS, result.task(":cdbimport").getOutcome());

        // the DataMap is saved in the project file
        assertTrue(project.isFile());
        assertTrue(Files.readString(project.toPath()).contains("<dataMap name=\"datamap\""));
        assertEquals(List.of("cayenne-project.xml"), xmlFiles());

        // Check few lines from reverse engineering output
        assertTrue(result.getOutput().contains("Table: APP.PAINTING"));
        assertTrue(result.getOutput().contains("Db Relationship : toOne  (EXHIBIT.GALLERY_ID, GALLERY.GALLERY_ID)"));
        assertTrue(result.getOutput().contains("Db Relationship : toMany (GALLERY.GALLERY_ID, PAINTING.GALLERY_ID)"));
        assertTrue(result.getOutput().contains("Create Table         ARTIST"));
        assertFalse(result.getOutput().contains("Create Table         PAINTING1"));
        assertTrue(result.getOutput().contains("Skip relation: '.APP.PAINTING1.ARTIST_ID -> .APP.ARTIST.ARTIST_ID # 1'"));
        assertTrue(result.getOutput().contains("Migration Complete Successfully."));
    }

    private void copyProject(String resource, File projectFile) throws Exception {
        URL url = Objects.requireNonNull(getClass().getResource(resource), "Resource not found: " + resource);
        Files.copy(Path.of(url.toURI()), projectFile.toPath());
    }

    private String prepareDerbyDatabase(String sqlFile) throws Exception {
        URL sqlUrl = Objects.requireNonNull(getClass().getResource(sqlFile + ".sql"), "Resource not found: " + sqlFile + ".sql");
        String dbUrl = "jdbc:derby:" + projectDir.getAbsolutePath() + "/build/" + sqlFile;

        // Try to open connection, it may fail at first time, so ignore it
        try (Connection unused = DriverManager.getConnection(dbUrl + ";create=true")) {
        } catch (SQLException ignore) {
        }

        try (Connection connection = DriverManager.getConnection(dbUrl + ";create=true")) {
            try (Statement stmt = connection.createStatement()) {
                for (String sql : parseSqlStatements(sqlUrl)) {
                    stmt.execute(sql);
                }
            }
        }

        // shutdown Derby DB, so it can be used by test build later
        try(Connection connection = DriverManager.getConnection(dbUrl + ";shutdown=true")) {
        } catch (SQLException ignored) {
            // should be thrown according to the Derby docs...
        }

        return dbUrl + ";create=true";
    }

    private static Collection<String> parseSqlStatements(URL sqlSource) throws Exception {
        var statements = new ArrayList<String>();
        try (var reader = new BufferedReader(new InputStreamReader(sqlSource.openStream(), StandardCharsets.UTF_8))) {
            String line;
            var statement = new StringBuilder();
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("-- ")) continue;
                line = line.trim();
                boolean end = line.endsWith(";");
                if (end) line = line.substring(0, line.length() - 1);
                if (!line.isEmpty()) statement.append('\n').append(line);
                if (end) { statements.add(statement.toString()); statement = new StringBuilder(); }
            }
            if (!statement.isEmpty()) statements.add(statement.toString());
        }
        return statements;
    }

    private List<String> xmlFiles() {
        return Arrays.stream(Objects.requireNonNull(projectDir.list()))
                .filter(name -> name.endsWith(".xml"))
                .sorted()
                .toList();
    }
}
