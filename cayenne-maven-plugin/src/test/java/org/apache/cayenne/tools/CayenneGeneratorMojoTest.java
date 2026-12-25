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

import org.apache.maven.api.plugin.testing.InjectMojo;
import org.apache.maven.api.plugin.testing.MojoTest;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MojoTest
public class CayenneGeneratorMojoTest {

    @Test
    public void cgenExecution(@InjectMojo(goal = "cgen", pom = "src/test/resources/cgen/project-to-test/pom.xml")
                              CayenneGeneratorMojo myMojo) throws Exception {
        assertNotNull(myMojo);
        myMojo.execute();

        File superTestEntity = new File("target/cayenneGeneratedClasses/superPkg/_TestEntity.txt");
        File testEntity = new File("target/cayenneGeneratedClasses/pack/TestEntity.txt");

        File superEmbeddable = new File("target/cayenneGeneratedClasses/superPkg/_Embeddable.txt");
        File embeddable = new File("target/cayenneGeneratedClasses/pack/Embeddable.txt");

        File superNotIncludedEntity = new File("target/cayenneGeneratedClasses/pack/_NotIncludedEntity.txt");

        File notIncludedEntity = new File("target/cayenneGeneratedClasses/pack/NotIncludedEntity.txt");

        File superExcludedEntity = new File("target/cayenneGeneratedClasses/pack/_TestExcludedEntity.txt");
        File excludedEntity = new File("target/cayenneGeneratedClasses/pack/TestExcludedEntity.txt");

        assertTrue(superTestEntity.exists());
        assertTrue(testEntity.exists());

        assertTrue(superEmbeddable.exists());
        assertTrue(embeddable.exists());

        assertFalse(superNotIncludedEntity.exists());
        assertFalse(notIncludedEntity.exists());

        assertFalse(superExcludedEntity.exists());
        assertFalse(excludedEntity.exists());

        String content = Files.readString(superTestEntity.toPath());
        assertTrue(content.contains("public static final ListProperty<TestRelEntity> ADDITIONAL_REL = PropertyFactory.createList(\"additionalRel\", TestRelEntity.class);"));
        assertTrue(content.contains("public void addToAdditionalRel(TestRelEntity obj)"));
        assertTrue(content.contains("public void removeFromAdditionalRel(TestRelEntity obj)"));
    }

    @Test
    public void ignoredSettings(
            @InjectMojo(goal = "cgen", pom = "src/test/resources/cgen/project-to-test/ignored-settings-pom.xml")
            CayenneGeneratorMojo myMojo) throws Exception {
        List<String> warnings = new ArrayList<>();
        myMojo.setLog(new SystemStreamLog() {
            @Override
            public void warn(CharSequence content) {
                warnings.add(content.toString());
            }
        });

        myMojo.execute();

        assertEquals(List.of("The following 'cgen' settings are no longer supported in the build file and are ignored: "
                + "createPropertyNames, dataMapSuperTemplate, dataMapTemplate, destDir, embeddableSuperTemplate, "
                + "embeddableTemplate, encoding, makePairs, mode, outputPattern, overwrite, superPkg, superTemplate, "
                + "template, usePkgPath. "
                + "Define them in the <cgen> section of the DataMap in the Cayenne project file."), warnings);

        assertTrue(new File("target/cgenClasses/ObjEntity1.txt").exists());
        assertFalse(new File("target/ignoredSettingsClasses").exists());
    }

    @Test
    public void cgenDataMapConfig(
            @InjectMojo(goal = "cgen", pom = "src/test/resources/cgen/project-to-test/cgen-pom.xml")
            CayenneGeneratorMojo myMojo) throws Exception {
        assertNotNull(myMojo);
        myMojo.execute();

        File testEntity = new File("target/cgenClasses/ObjEntity1.txt");
        File notIncludedDataMapEntity = new File("target/cgenClasses/TestCgenMap.txt");

        File notIncludedEntity = new File("target/cgenClasses/ObjEntity.txt");
        File notIncludedEmbeddable = new File("target/cgenClasses/Embeddable.txt");
        File notIncludedSuperDataMap = new File("target/cgenClasses/_TestCgenMap.txt");

        assertTrue(testEntity.exists());
        assertFalse(notIncludedDataMapEntity.exists());

        assertFalse(notIncludedEntity.exists());
        assertFalse(notIncludedSuperDataMap.exists());
        assertFalse(notIncludedEmbeddable.exists());
    }
}
