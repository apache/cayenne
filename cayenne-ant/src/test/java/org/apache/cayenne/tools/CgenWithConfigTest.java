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

import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.Location;
import org.apache.tools.ant.Project;
import org.apache.tools.ant.ProjectHelper;
import org.apache.tools.ant.UnknownElement;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CgenWithConfigTest {

    @TempDir
    static Path tempDir;

    private static File baseDir;
    private static File map;

    @BeforeAll
    static void setUpClass() throws Exception {
        baseDir = tempDir.toFile();
        map = new File(baseDir, "cayenne-cgenTest.xml");

        Files.copy(CgenWithConfigTest.class.getResourceAsStream("/cayenne-cgenTest.xml"), map.toPath());
    }

    protected CayenneGeneratorTask task;

    @BeforeEach
    public void setUp() {

        Project project = new Project();
        project.setBaseDir(baseDir);

        task = new CayenneGeneratorTask();
        task.setProject(project);
        task.setTaskName("Test");
        task.setLocation(Location.UNKNOWN_LOCATION);
    }

    @Test
    public void cgenWithDmConfig() {
        File mapDir = new File(baseDir, "cgenConfigTest");

        task.setCayenneProject(map);

        // run task
        task.execute();

        // check results
        File entity = new File(mapDir, convertPath("ObjEntity1.txt"));
        assertTrue(entity.isFile());

        File datamap = new File(mapDir, convertPath("CgenTest.txt"));
        assertTrue(datamap.isFile());

        File notIncludedEntity = new File(mapDir, "ObjEntity.txt");
        assertFalse(notIncludedEntity.exists());

        File notIncludeSuperDatamap = new File(mapDir, convertPath("auto/_CgenTest.txt"));
        assertFalse(notIncludeSuperDatamap.exists());
    }

    @Test
    public void ignoredSettings() throws Exception {
        CayenneGeneratorTask task = getCgen("build-cgen-ignored-settings.xml");

        BuildLog log = new BuildLog();
        task.getProject().addBuildListener(log);
        task.execute();

        assertEquals(List.of("The following 'cgen' settings are no longer supported in the build file and are ignored: "
                + "destdir, excludeentities, makepairs, outputpattern, superpkg. "
                + "Define them in the <cgen> section of the DataMap in the Cayenne project file."), log.warnings);

        assertTrue(new File(baseDir, "cgenConfigTest/ObjEntity1.txt").isFile());
        assertFalse(new File(baseDir, "ignoredSettings").exists());
    }

    @Test
    public void unknownAttribute() {
        BuildException e = assertThrows(BuildException.class, () -> getCgen("build-cgen-unknown-attribute.xml"));
        assertTrue(e.getMessage().contains("nosuchattribute"), e.getMessage());
    }

    private CayenneGeneratorTask getCgen(String buildFile) throws IOException {
        File file = new File(baseDir, buildFile);
        Files.copy(getClass().getResourceAsStream(buildFile), file.toPath());

        Project project = new Project();
        ProjectHelper.configureProject(project, file);

        UnknownElement task = (UnknownElement) project.getTargets().get("dist").getTasks()[0];
        task.maybeConfigure();
        return (CayenneGeneratorTask) task.getRealThing();
    }

    private String convertPath(String unixPath) {
        return unixPath.replace('/', File.separatorChar);
    }
}
