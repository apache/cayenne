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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class NameValidatorTest {

    @Test
    public void invalidJavaClassComponents_Valid() {
        assertFalse(NameValidator.invalidJavaClassComponents("Artist"));
        assertFalse(NameValidator.invalidJavaClassComponents("org.example.model.Artist"));
        assertFalse(NameValidator.invalidJavaClassComponents("org.example.model"));
    }

    @Test
    public void invalidJavaClassComponents_ReservedWords() {
        assertTrue(NameValidator.invalidJavaClassComponents("class"));
        assertTrue(NameValidator.invalidJavaClassComponents("com.default.Foo"));
        assertTrue(NameValidator.invalidJavaClassComponents("org.example.switch"));
    }

    @Test
    public void invalidJavaClassComponents_EmptyComponents() {
        assertTrue(NameValidator.invalidJavaClassComponents(""));
        assertTrue(NameValidator.invalidJavaClassComponents("com..Foo"));
        assertTrue(NameValidator.invalidJavaClassComponents(".Foo"));
        assertTrue(NameValidator.invalidJavaClassComponents("Foo."));
        assertTrue(NameValidator.invalidJavaClassComponents(null));
    }

    @Test
    public void invalidCharsInJavaClassName() {
        assertNull(NameValidator.invalidCharsInJavaClassName("org.example.Artist"));
        assertEquals("-", NameValidator.invalidCharsInJavaClassName("org.example.My-Class"));
        assertEquals(" ", NameValidator.invalidCharsInJavaClassName("My Class"));
    }

    @Test
    public void invalidStart() {

        // a digit is valid in a name, but not at its start, so it is reported apart from the invalid chars
        assertNull(NameValidator.invalidCharsInObjPathComponent("20WinSeasons"));
        assertEquals("2", NameValidator.invalidStartInObjPathComponent("20WinSeasons"));
        assertNull(NameValidator.invalidStartInObjPathComponent("winSeasons20"));
        assertNull(NameValidator.invalidStartInObjPathComponent("_20WinSeasons"));

        assertNull(NameValidator.invalidCharsInJavaClassName("org.example.3rd.Party"));
        assertEquals("3", NameValidator.invalidStartInJavaClassName("org.example.3rd.Party"));
        assertNull(NameValidator.invalidStartInJavaClassName("org.example.Party"));

        // a char that is invalid anywhere is an invalid char
        assertEquals("#", NameValidator.invalidCharsInObjPathComponent("#name"));
        assertNull(NameValidator.invalidStartInObjPathComponent("#name"));
    }

    @Test
    public void invalidPersistentProperty() {
        assertTrue(NameValidator.invalidPersistentProperty("class"));
        assertTrue(NameValidator.invalidPersistentProperty("objectId"));
        assertTrue(NameValidator.invalidPersistentProperty("objectContext"));
        assertTrue(NameValidator.invalidPersistentProperty("persistenceState"));
        assertTrue(NameValidator.invalidPersistentProperty("snapshotVersion"));
        assertTrue(NameValidator.invalidPersistentProperty(null));

        assertFalse(NameValidator.invalidPersistentProperty("name"));
        assertFalse(NameValidator.invalidPersistentProperty("classRoom"));
    }
}
