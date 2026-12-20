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

import org.apache.cayenne.project.Project;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.util.Util;
import org.apache.cayenne.validation.ValidationResult;

import java.util.Objects;
import java.util.function.Supplier;

class ObjEntityValidator extends ProjectNodeValidator<ObjEntity> {

    /**
     * @param configSupplier the config defining the behavior of this validator.
     * @since 5.0
     */
    public ObjEntityValidator(Supplier<ValidationConfig> configSupplier) {
        super(configSupplier);
    }

    @Override
    public void validate(ObjEntity node, ValidationResult validationResult) {
        on(node, validationResult)
                .performIfEnabled(Inspection.OBJ_ENTITY_NO_NAME, this::checkForName)
                .performIfEnabled(Inspection.OBJ_ENTITY_NAME_DUPLICATE, this::checkForNameDuplicates)
                .performIfEnabled(Inspection.OBJ_ENTITY_NO_DB_ENTITY, this::checkForDbEntity)
                .performIfEnabled(Inspection.OBJ_ENTITY_INVALID_CLASS, this::validateClassName)
                .performIfEnabled(Inspection.OBJ_ENTITY_INVALID_SUPER_CLASS, this::validateSuperClassName);
    }

    private void checkForName(ObjEntity entity, ValidationResult validationResult) {

        // Must have name
        String name = entity.getName();
        if (Util.isEmptyString(name)) {
            addFailure(validationResult, entity, "Name is not set");
        }
    }

    private void checkForNameDuplicates(ObjEntity entity, ValidationResult validationResult) {
        String name = entity.getName();
        DataMap map = entity.getDataMap();
        if (map == null || Util.isEmptyString(name)) {
            return;
        }

        // check for duplicate names in the parent context
        for (ObjEntity otherEnt : map.getObjEntities()) {
            if (otherEnt == entity) {
                continue;
            }
            if (name.equals(otherEnt.getName())) {
                addFailure(validationResult, entity, "Another ObjEntity has the same name");
                break;
            }
        }

        // check for duplicates in other DataMaps
        Project project = entity.getDataMap().getProject();
        if (project == null) {
            return;
        }
        for (DataMap nextMap : project.getDataMaps()) {
            if (nextMap == map) {
                continue;
            }

            ObjEntity conflictingEntity = nextMap.getObjEntity(name);
            if (conflictingEntity != null
                    && !Objects.equals(conflictingEntity.getClassName(), entity.getClassName())) {
                addFailure(validationResult, entity, "An ObjEntity in DataMap '%s' has the same name",
                        nextMap.getName());
                break;
            }
        }
    }

    private void checkForDbEntity(ObjEntity entity, ValidationResult validationResult) {

        // validate DbEntity presence
        if (entity.getDbEntity() == null && !entity.isAbstract()) {
            addFailure(validationResult, entity, "DbEntity is not set");
        }
    }

    private void validateClassName(ObjEntity entity, ValidationResult validationResult) {
        String className = entity.getClassName();

        // if mapped to default class, ignore...
        if (Util.isEmptyString(className)) {
            return;
        }

        String invalidChars = NameValidator.invalidCharsInJavaClassName(className);
        String invalidStart = NameValidator.invalidStartInJavaClassName(className);

        if (invalidChars != null) {
            addFailure(validationResult, entity, "Java class contains invalid characters: %s",
                    quotedChars(invalidChars));
        } else if (invalidStart != null) {
            addFailure(validationResult, entity, "Java class contains a part starting with '%s'", invalidStart);
        } else if (NameValidator.invalidJavaClassComponents(className)) {
            addFailure(validationResult, entity, "Java class contains a reserved word or an empty part");
        } else if (className.indexOf('.') < 0) {
            addFailure(validationResult, entity, "Java class has no package");
        }
    }

    private void validateSuperClassName(ObjEntity entity, ValidationResult validationResult) {
        String superClassName = entity.getSuperClassName();

        if (Util.isEmptyString(superClassName)) {
            return; // null is Ok
        }

        String invalidChars = NameValidator.invalidCharsInJavaClassName(superClassName);

        if (invalidChars != null) {
            addFailure(validationResult, entity, "Java superclass contains invalid characters: %s",
                    quotedChars(invalidChars));
        } else if (NameValidator.invalidStartInJavaClassName(superClassName) != null) {
            addFailure(validationResult, entity, "Java superclass contains a part starting with '%s'",
                    NameValidator.invalidStartInJavaClassName(superClassName));
        } else if (NameValidator.invalidJavaClassComponents(superClassName)) {
            addFailure(validationResult, entity, "Java superclass contains a reserved word or an empty part");
        }

        if (entity.getDbEntityName() != null && entity.getSuperEntityName() != null) {
            addFailure(validationResult, entity, "Has its own DbEntity, but must use the one of its super entity '%s'",
                    entity.getSuperEntityName());
        }
    }
}
