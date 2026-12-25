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

import org.apache.cayenne.gen.CgenConfiguration;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.project.cgen.Cgen;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.gradle.api.Project;
import org.gradle.testfixtures.ProjectBuilder;

import java.io.File;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CgenTaskTest {

    @TempDir
    File temp;

    private CgenTask createCgenTask() {
        Project project = ProjectBuilder.builder().withProjectDir(temp).build();
        project.getPlugins().apply("java");
        return project.getTasks().create("cgenTask", CgenTask.class);
    }

    private static DataMap dataMap() {
        DataMap dataMap = new DataMap("map");
        ObjEntity entity = new ObjEntity("Artist");
        entity.setClassName("org.example.Artist");
        dataMap.addObjEntity(entity);
        return dataMap;
    }

    @Test
    public void defaultConfiguration() {
        List<CgenConfiguration> configurations = createCgenTask().buildConfigurations(dataMap());

        assertEquals(1, configurations.size());
        assertEquals(Set.of("Artist"), Set.copyOf(configurations.getFirst().getEntities()));
        assertTrue(configurations.getFirst().requireOutputDirectory().endsWith("src/main/java"));
    }

    @Test
    public void dataMapConfigurations() {
        Cgen first = new Cgen();
        first.setName("first");
        first.setEncoding("UTF-16");
        Cgen second = new Cgen();
        second.setName("second");

        DataMap dataMap = dataMap();
        dataMap.addCgen(first);
        dataMap.addCgen(second);

        List<CgenConfiguration> configurations = createCgenTask().buildConfigurations(dataMap);

        assertEquals(2, configurations.size());
        assertSame(first, configurations.get(0).getDescriptor());
        assertSame(second, configurations.get(1).getDescriptor());
        assertEquals("UTF-16", configurations.get(0).getEncoding());
    }
}
