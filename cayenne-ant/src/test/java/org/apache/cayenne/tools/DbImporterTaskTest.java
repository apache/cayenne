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

import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfiguration;
import org.apache.cayenne.test.jdbc.SQLReader;
import org.apache.tools.ant.Project;
import org.apache.tools.ant.ProjectHelper;
import org.apache.tools.ant.UnknownElement;
import org.apache.tools.ant.util.FileUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xmlunit.matchers.CompareMatcher;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.apache.cayenne.dbsync.reverse.dbimport.ReverseEngineeringUtils.assertCatalog;
import static org.apache.cayenne.dbsync.reverse.dbimport.ReverseEngineeringUtils.assertCatalogAndSchema;
import static org.apache.cayenne.dbsync.reverse.dbimport.ReverseEngineeringUtils.assertFlat;
import static org.apache.cayenne.dbsync.reverse.dbimport.ReverseEngineeringUtils.assertSchema;
import static org.apache.cayenne.dbsync.reverse.dbimport.ReverseEngineeringUtils.assertSkipRelationshipsLoading;
import static org.apache.cayenne.dbsync.reverse.dbimport.ReverseEngineeringUtils.assertTableTypes;
import static org.apache.cayenne.util.Util.isBlank;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// TODO: we are only testing on Derby. We may need to dynamically switch between DBs 
// based on "cayenneTestConnection", like we do in cayenne-server, etc.
public class DbImporterTaskTest {

    @TempDir
    Path tempDir;

    private File distDir(String name) {
        File distDir = tempDir.resolve("cdbImport").toFile();
        File file = new File(distDir, name);
        distDir = file.getParentFile();
        // prepare destination directory
        if (!distDir.exists()) {
            assertTrue(distDir.mkdirs());
        }
        return file;
    }

    @Test
    public void loadCatalog() throws Exception {
        assertCatalog(getCdbImport("build-catalog.xml").getReverseEngineering());
    }

    @Test
    public void loadSchema() throws Exception {
        assertSchema(getCdbImport("build-schema.xml").getReverseEngineering());
    }

    @Test
    public void loadCatalogAndSchema() throws Exception {
        assertCatalogAndSchema(getCdbImport("build-catalog-and-schema.xml").getReverseEngineering());
    }

    @Test
    public void loadFlat() throws Exception {
        assertFlat(getCdbImport("build-flat.xml").getReverseEngineering());
    }

    @Test
    public void skipRelationshipsLoading() throws Exception {
        assertSkipRelationshipsLoading(getCdbImport("build-skip-relationships-loading.xml").getReverseEngineering());
    }

    @Test
    public void tableTypes() throws Exception {
        assertTableTypes(getCdbImport("build-table-types.xml").getReverseEngineering());
    }

    @Test
    public void buildWithProject() throws Exception {
        assertNotNull(getCdbImport("build-with-project.xml").getCayenneProject());
    }

    @Test
    public void includeTable() throws Exception {
        test("build-include-table.xml");
    }

    private DbImporterTask getCdbImport(String buildFile) throws IOException {
        Project project = new Project();

        File map = distDir(buildFile);
        Files.copy(getClass().getResourceAsStream("/" + getPackagePath() + "/" + buildFile), map.toPath());
        ProjectHelper.configureProject(project, map);

        UnknownElement task = (UnknownElement) project.getTargets().get("dist").getTasks()[0];
        task.maybeConfigure();

        return (DbImporterTask) task.getRealThing();
    }

    private String getPackagePath() {
        return getClass().getPackage().getName().replace('.', '/');
    }

    private void test(String name) throws Exception {
        DbImporterTask cdbImport = getCdbImport(name);
        File projectFile = cdbImport.getCayenneProject();

        URL resultUrl = this.getClass().getResource(projectFile.getName() + "-result");
        assertTrue(resultUrl != null && new File(resultUrl.toURI()).exists());
        Files.copy(resultUrl.openStream(),
                new File(projectFile.getParentFile(), projectFile.getName() + "-result").toPath());

        // the copy is a "cayenne-*.xml" file too, as the file name of a saved project follows its name
        File projectFileCopy = distDir(projectFile.getName().replaceFirst("^cayenne-", "cayenne-copy-"));
        if (projectFile.exists()) {
            FileUtils.getFileUtils().copyFile(projectFile, projectFileCopy);
            cdbImport.setCayenneProject(projectFileCopy);
        } else {
            projectFileCopy = projectFile;
        }

        prepareDatabase(name, cdbImport.toParameters());

        try {
            cdbImport.execute();
            verifyResult(projectFile, projectFileCopy);
        } finally {
            cleanDb(cdbImport.toParameters());
        }
    }

    private void cleanDb(DbImportConfiguration dbImportConfiguration) throws Exception {
        Class.forName(dbImportConfiguration.getDriver()).getDeclaredConstructor().newInstance();
        // Get a connection
        Connection connection = DriverManager.getConnection(dbImportConfiguration.getUrl());
        Statement stmt = connection.createStatement();

        ResultSet tables = connection.getMetaData().getTables(null, null, null, new String[]{"TABLE"});
        while (tables.next()) {
            String schema = tables.getString("TABLE_SCHEM");
            stmt.execute("DROP TABLE " + (isBlank(schema) ? "" : schema + ".") + tables.getString("TABLE_NAME"));
        }

        ResultSet schemas = connection.getMetaData().getSchemas();
        while (schemas.next()) {
            String schem = schemas.getString("TABLE_SCHEM");
            if (schem.startsWith("SCHEMA")) {
                stmt.execute("DROP SCHEMA " + schem + " RESTRICT");
            }
        }
    }

    private void verifyResult(File project, File projectFileCopy) {
        // compare Files, not Readers: XMLUnit's Input.from() has no Reader branch and would silently fall back to
        // its JAXB builder, making the comparison a no-op. Comments are ignored, as the "-result" files carry an
        // ASF license header that the project writer does not emit.
        File control = new File(project.getAbsolutePath() + "-result");

        assertThat(projectFileCopy, CompareMatcher.isSimilarTo(control).ignoreWhitespace().ignoreComments());
    }

    private void prepareDatabase(String sqlFile, DbImportConfiguration dbImportConfiguration) throws Exception {

        URL sqlUrl = getClass().getResource(sqlFile + ".sql");
        assertNotNull(sqlUrl);

        Class.forName(dbImportConfiguration.getDriver()).getDeclaredConstructor().newInstance();

        try (Connection c = DriverManager.getConnection(dbImportConfiguration.getUrl())) {

            // TODO: move parsing SQL files to a common utility (DBHelper?) .
            // Also see UnitDbApater.executeDDL - this should use the same utility

            try (Statement stmt = c.createStatement()) {
                for (String sql : SQLReader.statements(sqlUrl, ";")) {

                    // skip comments
                    if (sql.startsWith("-- ")) {
                        continue;
                    }

                    stmt.execute(sql);
                }
            }
        }
    }

}