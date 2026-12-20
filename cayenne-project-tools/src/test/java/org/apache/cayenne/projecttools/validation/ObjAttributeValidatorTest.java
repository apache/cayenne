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

import org.apache.cayenne.exp.path.CayennePath;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.validation.ValidationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ObjAttributeValidatorTest {

    private ObjEntity entity;

    @BeforeEach
    public void buildModel() {
        DataMap map = new DataMap("M");

        DbEntity dbEntity = new DbEntity("ARTIST");
        dbEntity.addAttribute(new DbAttribute("ARTIST_NAME"));
        map.addDbEntity(dbEntity);

        entity = new ObjEntity("Artist");
        entity.setDbEntityName("ARTIST");
        map.addObjEntity(entity);
    }

    @Test
    public void samePathIsReported() {
        ObjAttribute name = addAttribute("name", "ARTIST_NAME");
        ObjAttribute alias = addAttribute("alias", "ARTIST_NAME");

        assertTrue(hasFailure(name, "Same DB path"));
        assertTrue(hasFailure(alias, "Same DB path"));
    }

    @Test
    public void unmappedAttributesAreNotDuplicates() {
        ObjAttribute a1 = addAttribute("a1", null);
        ObjAttribute a2 = addAttribute("a2", null);

        assertFalse(hasFailure(a1, "Same DB path"));
        assertFalse(hasFailure(a2, "Same DB path"));
    }

    private ObjAttribute addAttribute(String name, String dbPath) {
        ObjAttribute attribute = new ObjAttribute(name, "java.lang.String", entity);
        if (dbPath != null) {
            attribute.setDbAttributePath(CayennePath.of(dbPath));
        }
        entity.addAttribute(attribute);
        return attribute;
    }

    private static boolean hasFailure(ObjAttribute attribute, String description) {
        ValidationResult result = new ValidationResult();
        new ObjAttributeValidator(ValidationConfig::new).validate(attribute, result);
        return result.getFailures(attribute).stream()
                .anyMatch(failure -> failure.getDescription().contains(description));
    }
}
