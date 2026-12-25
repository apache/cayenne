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

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;

import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.CliArgs;
import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.modeler.event.display.EditorPart;
import org.apache.cayenne.modeler.event.model.ObjAttributeEvent;
import org.apache.cayenne.modeler.platform.UIInitializer;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.service.validator.ConfigurableProjectValidator;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectNode;
import org.apache.cayenne.projecttools.validation.Inspection;
import org.apache.cayenne.projecttools.validation.ProjectValidationFailure;
import org.apache.cayenne.validation.ValidationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class LiveValidatorTest {

    private ObjEntity artist;
    private ObjAttribute name;
    private Object selected;
    private List<EditorHighlights> highlights;
    private LiveValidator validator;

    @BeforeEach
    public void before() {
        artist = new ObjEntity("Artist");
        name = new ObjAttribute("name", null, artist);
        artist.addAttribute(name);
        selected = artist;
        highlights = new ArrayList<>();

        Application app = new Application(DIBootstrap.createInjector(binder -> {
        }), new UIInitializer() {
        }, CliArgs.parse(new String[0]));

        ProjectSession session = new ProjectSession(app) {
            @Override
            public Object getSelectedObject() {
                return selected;
            }

            @Override
            public void displayHighlights(EditorHighlights h) {
                highlights.add(h);
            }
        };

        ConfigurableProjectValidator projectValidator = new ConfigurableProjectValidator(app) {
            @Override
            public ValidationResult validate(ProjectNode node) {
                ValidationResult result = new ValidationResult();
                result.addFailure(new ProjectValidationFailure(name, "No type", Inspection.OBJ_ATTRIBUTE_NO_TYPE));
                result.addFailure(new ProjectValidationFailure(artist, "No table", Inspection.OBJ_ENTITY_NO_DB_ENTITY));
                return result;
            }
        };
        validator = new LiveValidator(session, projectValidator, new ValidationState(new Project()));
    }

    @Test
    public void changeOfOpenObject() throws Exception {
        change();

        assertEquals(1, highlights.size());
        assertTrue(highlights.getFirst().ofMember(name).contains("No type"));
        assertTrue(highlights.getFirst().ofPart(EditorPart.DB_MAPPING).contains("No table"));
        assertNull(highlights.getFirst().ofPart(EditorPart.NAME));
    }

    @Test
    public void changeOfOtherObject() throws Exception {
        selected = new ObjEntity("Painting");
        change();
        assertEquals(List.of(), highlights);
    }

    private void change() throws InterruptedException, InvocationTargetException {
        // two changes of one edit are checked once
        SwingUtilities.invokeAndWait(() -> {
            validator.objAttributeChanged(ObjAttributeEvent.ofChange(this, name, artist));
            validator.objAttributeChanged(ObjAttributeEvent.ofChange(this, name, artist));
        });
        SwingUtilities.invokeAndWait(() -> {
        });
    }
}
