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
package org.apache.cayenne.modeler.project.validation;

import java.util.List;
import java.util.Set;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.projecttools.validation.Inspection;
import org.apache.cayenne.projecttools.validation.ProjectValidationFailure;
import org.apache.cayenne.validation.ValidationFailure;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

public class ValidationStateTest {

    private Project project;
    private DataMap map;
    private ObjEntity artist;
    private ObjEntity subArtist;
    private ObjAttribute name;

    @BeforeEach
    public void setUp() {
        project = new Project();

        map = new DataMap("map");

        artist = new ObjEntity("Artist");
        name = new ObjAttribute("name", "java.lang.String", artist);
        artist.addAttribute(name);
        map.addObjEntity(artist);

        subArtist = new ObjEntity("SubArtist");
        subArtist.setSuperEntityName("Artist");
        map.addObjEntity(subArtist);
    }

    private static ValidationFailure failure(Object source, Inspection inspection) {
        return new ProjectValidationFailure(source, inspection.readableName(), inspection);
    }

    @Test
    public void failuresGroupedByOwner() {
        ValidationState state = new ValidationState(project);
        ValidationFailure attrFailure = failure(name, Inspection.OBJ_ATTRIBUTE_NO_TYPE);
        ValidationFailure entityFailure = failure(artist, Inspection.OBJ_ENTITY_INVALID_CLASS);
        state.setFullResult(List.of(attrFailure, entityFailure));

        assertEquals(List.of(attrFailure, entityFailure), state.failuresOf(artist));
        assertEquals(List.of(attrFailure), state.failuresFor(name));
        assertEquals(List.of(entityFailure), state.failuresFor(artist));
        assertEquals(List.of(), state.failuresFor(artist, Set.of(Inspection.OBJ_ENTITY_NO_DB_ENTITY)));
        assertEquals(List.of(), state.failuresOf(subArtist));
    }

    @Test
    public void inheritedAttributeMatchedByName() {

        // an inherited attribute is a new copy on each read, so the validator and the table hold different copies
        ObjAttribute validated = subArtist.getAttribute("name");
        ObjAttribute shown = subArtist.getAttribute("name");
        assertNotSame(validated, shown);

        ValidationState state = new ValidationState(project);
        ValidationFailure failure = failure(validated, Inspection.OBJ_ATTRIBUTE_INVALID_MAPPING);
        state.setFullResult(List.of(failure));

        assertEquals(List.of(failure), state.failuresFor(shown));

        // the attribute of the super entity is another attribute
        assertEquals(List.of(), state.failuresFor(name));
    }

    @Test
    public void liveResultOverridesFullResultOfOwner() {
        ValidationState state = new ValidationState(project);
        ValidationFailure attrFailure = failure(name, Inspection.OBJ_ATTRIBUTE_NO_TYPE);
        state.setFullResult(List.of(attrFailure));

        state.setLiveResult(artist, List.of());
        assertEquals(List.of(), state.failuresOf(artist));

        // the panel keeps showing the full result until the next run
        assertEquals(List.of(attrFailure), state.getFullResult());

        state.setFullResult(List.of(attrFailure));
        assertEquals(List.of(attrFailure), state.failuresOf(artist));
    }

    @Test
    public void disabledInspectionsHidden() {
        project.setDisabledInspections(List.of(Inspection.OBJ_ATTRIBUTE_NO_TYPE.name()));
        ValidationState state = new ValidationState(project);
        state.setFullResult(List.of(failure(name, Inspection.OBJ_ATTRIBUTE_NO_TYPE)));

        assertEquals(List.of(), state.getFullResult());
        assertEquals(List.of(), state.failuresOf(artist));
        assertEquals(1, state.getDisabledCount());
    }
}
