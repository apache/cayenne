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

package org.apache.cayenne.modeler.project;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.project.Project;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;

public class ProjectObjectsTest {

    @Test
    public void neighborOf_DataMapObject() {
        DataMap map = new DataMap("gallery");
        ObjEntity artist = new ObjEntity("Artist");
        ObjEntity painting = new ObjEntity("Painting");
        DbEntity table = new DbEntity("ARTIST");
        map.addObjEntity(artist);
        map.addObjEntity(painting);
        map.addDbEntity(table);

        // the next one
        map.removeObjEntity("Artist");
        assertSame(painting, ProjectObjects.neighborOf(map, artist));

        // the next one of another type
        map.removeObjEntity("Painting");
        assertSame(table, ProjectObjects.neighborOf(map, painting));

        // nothing left
        map.removeDbEntity("ARTIST");
        assertSame(map, ProjectObjects.neighborOf(map, table));
    }

    @Test
    public void neighborOf_Last() {
        DataMap map = new DataMap("gallery");
        DbEntity artist = new DbEntity("ARTIST");
        map.addDbEntity(artist);
        assertSame(artist, ProjectObjects.neighborOf(map, new DbEntity("PAINTING")));
    }

    @Test
    public void neighborOf_DataMap() {
        Project project = new Project();
        DataMap a = new DataMap("a");
        DataMap b = new DataMap("b");
        assertSame(project, ProjectObjects.neighborOf(project, a));

        project.getDataMaps().add(b);
        assertSame(b, ProjectObjects.neighborOf(project, a));
    }
}
