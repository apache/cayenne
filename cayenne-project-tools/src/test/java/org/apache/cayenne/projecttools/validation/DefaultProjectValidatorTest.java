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

package org.apache.cayenne.projecttools.validation;

import java.util.List;

import org.apache.cayenne.exp.path.CayennePath;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbJoin;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.validation.ValidationFailure;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

public class DefaultProjectValidatorTest {

    private DataMap map;
    private ObjRelationship noTarget;
    private ObjRelationship paintingArtist;

    @BeforeEach
    public void buildModel() {
        map = new DataMap("M");

        DbEntity artist = addDbEntity("ARTIST", "ARTIST_ID");
        DbEntity painting = addDbEntity("PAINTING", "PAINTING_ID");
        painting.addAttribute(new DbAttribute("ARTIST_ID"));

        addDbRelationship(artist, "paintings", "PAINTING", true, false);
        addDbRelationship(painting, "artist", "ARTIST", false, true);

        ObjEntity superArtist = addObjEntity("Artist", "ARTIST");
        ObjEntity subArtist = addObjEntity("SubArtist", null);
        subArtist.setSuperEntityName("Artist");
        ObjEntity paintingEntity = addObjEntity("Painting", "PAINTING");

        // the reverse of Painting.artist is Artist.paintings, inherited by SubArtist
        addObjRelationship(superArtist, "paintings", "Painting", "paintings");
        paintingArtist = addObjRelationship(paintingEntity, "artist", "SubArtist", "artist");

        noTarget = addObjRelationship(superArtist, "noTarget", null, "paintings");
    }

    @Test
    public void inheritedRelationshipValidatedOnce() {
        List<ValidationFailure> failures = new DefaultProjectValidator().validate(map).getFailures(noTarget).stream()
                .filter(f -> ((ProjectValidationFailure) f).getInspection() == Inspection.OBJ_RELATIONSHIP_NO_TARGET)
                .toList();
        assertEquals(1, failures.size(), String.valueOf(failures));
    }

    @Test
    public void reverseFromSubEntityReportedOnCheckedRelationship() {
        List<ValidationFailure> failures = new DefaultProjectValidator().validate(map).getFailures().stream()
                .filter(f -> ((ProjectValidationFailure) f).getInspection()
                        == Inspection.OBJ_RELATIONSHIP_INVALID_REVERSED)
                .toList();

        assertEquals(1, failures.size(), String.valueOf(failures));
        assertSame(paintingArtist, failures.get(0).getSource());
    }

    private DbEntity addDbEntity(String name, String pkName) {
        DbEntity entity = new DbEntity(name);
        DbAttribute pk = new DbAttribute(pkName);
        pk.setPrimaryKey(true);
        entity.addAttribute(pk);
        map.addDbEntity(entity);
        return entity;
    }

    private static void addDbRelationship(DbEntity source, String name, String target, boolean toMany,
                                          boolean foreignKey) {
        DbRelationship relationship = new DbRelationship(name);
        source.addRelationship(relationship);
        relationship.setTargetEntityName(target);
        relationship.setToMany(toMany);
        relationship.setForeignKey(foreignKey);
        relationship.addJoin(new DbJoin(relationship, "ARTIST_ID", "ARTIST_ID"));
    }

    private ObjEntity addObjEntity(String name, String dbEntityName) {
        ObjEntity entity = new ObjEntity(name);
        entity.setDbEntityName(dbEntityName);
        map.addObjEntity(entity);
        return entity;
    }

    private static ObjRelationship addObjRelationship(ObjEntity source, String name, String target, String path) {
        ObjRelationship relationship = new ObjRelationship(name);
        source.addRelationship(relationship);
        relationship.setTargetEntityName(target);
        relationship.setDbRelationshipPath(CayennePath.of(path));
        return relationship;
    }
}
