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

package org.apache.cayenne.projecttools;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.project.Project;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DataMapSelectorTest {

    @Test
    public void byName() {
        DataMap map2 = new DataMap("map2");
        assertSame(map2, DataMapSelector.select(projectWith(new DataMap("map1"), map2), "map2"));
    }

    @Test
    public void byNameMissing() {
        CayenneRuntimeException e = assertThrows(CayenneRuntimeException.class,
                () -> DataMapSelector.select(projectWith(new DataMap("map1")), "map2"));
        assertTrue(e.getMessage().contains("No DataMap 'map2'"), e.getMessage());
    }

    @Test
    public void onlyDataMap() {
        DataMap map1 = new DataMap("map1");
        assertSame(map1, DataMapSelector.select(projectWith(map1), null));
    }

    @Test
    public void noDataMaps() {
        CayenneRuntimeException e = assertThrows(CayenneRuntimeException.class,
                () -> DataMapSelector.select(projectWith(), null));
        assertTrue(e.getMessage().contains("has no DataMaps"), e.getMessage());
    }

    @Test
    public void ambiguous() {
        CayenneRuntimeException e = assertThrows(CayenneRuntimeException.class,
                () -> DataMapSelector.select(projectWith(new DataMap("map2"), new DataMap("map1")), null));
        assertTrue(e.getMessage().contains("[map1, map2]"), e.getMessage());
    }

    private static Project projectWith(DataMap... dataMaps) {
        Project project = new Project();
        for (DataMap dataMap : dataMaps) {
            dataMap.setProject(project);
            project.getDataMaps().add(dataMap);
        }
        return project;
    }
}
