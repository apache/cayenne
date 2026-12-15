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
package org.apache.cayenne.dbsync.merge.context;

import org.apache.cayenne.dbsync.filter.NamePatternMatcher;
import org.apache.cayenne.dbsync.naming.DefaultObjectNameGenerator;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbJoin;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.DeleteRule;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ObjRelationship;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Types;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class EntityMergeSupportTest {

    private final EntityMergeSupport mergeSupport = new EntityMergeSupport(
            new DefaultObjectNameGenerator(),
            NamePatternMatcher.EXCLUDE_ALL,
            true,
            false);

    private ObjEntity artist;
    private ObjEntity painting;

    @BeforeEach
    public void createMap() {
        DataMap map = new DataMap("test");

        DbEntity artistTable = new DbEntity("ARTIST");
        artistTable.addAttribute(pk(artistTable));
        artistTable.addAttribute(new DbAttribute("NAME", Types.VARCHAR, artistTable));
        map.addDbEntity(artistTable);

        DbEntity paintingTable = new DbEntity("PAINTING");
        paintingTable.addAttribute(pk(paintingTable));
        paintingTable.addAttribute(new DbAttribute("TITLE", Types.VARCHAR, paintingTable));
        paintingTable.addAttribute(new DbAttribute("ARTIST_ID", Types.INTEGER, paintingTable));
        map.addDbEntity(paintingTable);

        DbRelationship paintings = new DbRelationship("paintings");
        paintings.setTargetEntityName("PAINTING");
        paintings.setToMany(true);
        paintings.addJoin(new DbJoin(paintings, "ID", "ARTIST_ID"));
        artistTable.addRelationship(paintings);

        DbRelationship toArtist = new DbRelationship("artist");
        toArtist.setTargetEntityName("ARTIST");
        toArtist.setForeignKey(true);
        toArtist.addJoin(new DbJoin(toArtist, "ARTIST_ID", "ID"));
        paintingTable.addRelationship(toArtist);

        artist = new ObjEntity("Artist");
        artist.setDbEntity(artistTable);
        map.addObjEntity(artist);

        painting = new ObjEntity("Painting");
        painting.setDbEntity(paintingTable);
        map.addObjEntity(painting);
    }

    private static DbAttribute pk(DbEntity table) {
        DbAttribute pk = new DbAttribute("ID", Types.INTEGER, table);
        pk.setPrimaryKey(true);
        pk.setMandatory(true);
        return pk;
    }

    @Test
    public void synchronizeWithDbEntity_Added() {
        EntityMergeResult result = mergeSupport.synchronizeWithDbEntity(artist);

        assertTrue(result.hasChanges());
        assertEquals(List.of(), result.removedAttributes());
        assertEquals(List.of(artist.getAttribute("name")), result.addedAttributes());
        assertEquals(1, result.addedRelationships().size());

        ObjRelationship toMany = result.addedRelationships().get(0);
        assertSame(artist.getRelationships().iterator().next(), toMany);
        assertEquals(DeleteRule.DENY, toMany.getDeleteRule());
    }

    @Test
    public void synchronizeWithDbEntity_RemovedMeaningfulFKs() {
        ObjAttribute fk1 = new ObjAttribute("artistId1", "java.lang.Integer", painting);
        fk1.setDbAttributePath("ARTIST_ID");
        painting.addAttribute(fk1);

        ObjAttribute fk2 = new ObjAttribute("artistId2", "java.lang.Integer", painting);
        fk2.setDbAttributePath("ARTIST_ID");
        painting.addAttribute(fk2);

        EntityMergeResult result = mergeSupport.synchronizeWithDbEntity(painting);

        assertEquals(2, result.removedAttributes().size());
        assertEquals(Set.of(fk1, fk2), Set.copyOf(result.removedAttributes()));
        assertEquals(List.of(painting.getAttribute("title")), result.addedAttributes());
        assertEquals(1, painting.getAttributes().size());

        assertEquals(1, result.addedRelationships().size());
        assertEquals(DeleteRule.NULLIFY, result.addedRelationships().get(0).getDeleteRule());
    }

    @Test
    public void synchronizeWithDbEntity_InSync() {
        mergeSupport.synchronizeWithDbEntity(artist);
        assertFalse(mergeSupport.synchronizeWithDbEntity(artist).hasChanges());
    }

    @Test
    public void synchronizeWithDbEntity_NoDbEntity() {
        assertFalse(mergeSupport.synchronizeWithDbEntity(new ObjEntity("Other")).hasChanges());
    }
}
