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

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CgenTaskIT extends BaseTaskIT {

    @Test
    public void classGeneratingWithDefaultConfigSuccess() throws Exception {

        GradleRunner runner = createRunner(
                "cgen_default_config",
                "cgen",
                "-PprojectFile=cayenne-test_datamap.xml"
        );

        BuildResult result = runner.forwardOutput().build();

        String generatedDirectoryPath = projectDir.getAbsolutePath() + "/src/main/java/org/example/cayenne/persistent/";

        String generatedClassPath = generatedDirectoryPath + "City.java";
        String generatedParentClassPath = generatedDirectoryPath + "auto/_City.java";
        File generatedClass = new File(generatedClassPath);
        File generatedParentClass = new File(generatedParentClassPath);

        assertTrue(generatedClass.exists());
        assertTrue(generatedParentClass.exists());
        assertEquals(TaskOutcome.SUCCESS, result.task(":cgen").getOutcome());
    }

    @Test
    public void ignoredSettings() throws Exception {

        GradleRunner runner = createRunner(
                "cgen_ignored_settings",
                "cgen",
                "-PprojectFile=cayenne-test_datamap.xml"
        );
        BuildResult result = runner.build();

        // the same as with the default config
        Path generatedDirectory = projectDir.toPath().resolve("src/main/java/org/example/cayenne/persistent");
        assertTrue(Files.exists(generatedDirectory.resolve("Artist.java")));
        assertTrue(Files.exists(generatedDirectory.resolve("auto/_Artist.java")));
        assertFalse(Files.exists(projectDir.toPath().resolve("customDirectory")));

        assertTrue(result.getOutput().contains("The following 'cgen' settings are no longer supported in the build "
                + "file and are ignored: destDir, excludeEntities, makePairs, outputPattern."), result.getOutput());
        assertEquals(TaskOutcome.SUCCESS, result.task(":cgen").getOutcome());
    }

    @Test
    public void unknownSetting() throws Exception {
        GradleRunner runner = createRunner(
                "cgen_unknown_setting",
                "cgen",
                "-PprojectFile=cayenne-test_datamap.xml"
        );

        BuildResult result = runner.buildAndFail();
        assertTrue(result.getOutput().contains("noSuchSetting"), result.getOutput());
    }

    @Test
    public void cgenWithConfigInDm() throws Exception {
        GradleRunner runner = createRunner(
                "cgen_with_config",
                "cgen",
                "-PprojectFile=cayenne-cgen_with_config.xml"
        );

        BuildResult result = runner.forwardOutput().build();

        String generatedDirectoryPath = projectDir.getAbsolutePath() + "/customDirectory1/";

        String generatedClassPath = generatedDirectoryPath + "ObjEntity1.txt";
        String datamap = generatedDirectoryPath + "CgenMap.txt";
        String notIncludedEntity = generatedDirectoryPath + "ObjEntity.txt";
        String notIncludedEmbeddable = generatedDirectoryPath + "Embeddable.txt";

        Path generatedClass = Paths.get(generatedClassPath);
        Path generatedDataMap = Paths.get(datamap);
        Path generatedNotIncludedEntity = Paths.get(notIncludedEntity);
        Path generatedNotIncludedEmbeddable = Paths.get(notIncludedEmbeddable);

        assertTrue(Files.exists(generatedClass));
        assertFalse(Files.exists(generatedDataMap));
        assertFalse(Files.exists(generatedNotIncludedEmbeddable));
        assertFalse(Files.exists(generatedNotIncludedEntity));
        assertEquals(TaskOutcome.SUCCESS, result.task(":cgen").getOutcome());
    }
}
