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

import org.apache.cayenne.modeler.event.display.EditorPart;
import org.apache.cayenne.projecttools.validation.Inspection;

/**
 * Tells which part of the editor of an object each validation inspection checks.
 */
public final class InspectionParts {

    private InspectionParts() {
    }

    /**
     * Returns the part of the editor that an inspection checks, or null if it checks the object as a whole.
     */
    public static EditorPart partOf(Inspection inspection) {
        return switch (inspection) {
            case DATA_MAP_NO_NAME, DATA_MAP_NAME_DUPLICATE,
                 OBJ_ENTITY_NO_NAME, OBJ_ENTITY_NAME_DUPLICATE,
                 OBJ_ATTRIBUTE_NO_NAME, OBJ_ATTRIBUTE_INVALID_NAME, OBJ_ATTRIBUTE_SUPER_NAME_DUPLICATE,
                 OBJ_RELATIONSHIP_NO_NAME, OBJ_RELATIONSHIP_NAME_DUPLICATE, OBJ_RELATIONSHIP_INVALID_NAME,
                 DB_ENTITY_NO_NAME, DB_ENTITY_NAME_DUPLICATE,
                 DB_ATTRIBUTE_NO_NAME, DB_ATTRIBUTE_INVALID_NAME,
                 DB_RELATIONSHIP_NO_NAME, DB_RELATIONSHIP_NAME_DUPLICATE, DB_RELATIONSHIP_INVALID_NAME,
                 EMBEDDABLE_NO_NAME, EMBEDDABLE_NAME_DUPLICATE, EMBEDDABLE_ATTRIBUTE_NO_NAME,
                 PROCEDURE_NO_NAME, PROCEDURE_NAME_DUPLICATE, PROCEDURE_PARAMETER_NO_NAME,
                 QUERY_NO_NAME, QUERY_NAME_DUPLICATE -> EditorPart.NAME;

            case OBJ_ATTRIBUTE_NO_TYPE, DB_ATTRIBUTE_NO_TYPE, EMBEDDABLE_ATTRIBUTE_NO_TYPE,
                 PROCEDURE_PARAMETER_NO_TYPE -> EditorPart.TYPE;

            case DATA_MAP_JAVA_PACKAGE -> EditorPart.JAVA_PACKAGE;
            case OBJ_ENTITY_INVALID_CLASS -> EditorPart.JAVA_CLASS;
            case OBJ_ENTITY_INVALID_SUPER_CLASS -> EditorPart.JAVA_SUPER_CLASS;

            case OBJ_ENTITY_NO_DB_ENTITY, OBJ_ATTRIBUTE_INVALID_MAPPING, OBJ_ATTRIBUTE_PATH_DUPLICATE,
                 OBJ_RELATIONSHIP_INVALID_MAPPING -> EditorPart.DB_MAPPING;

            case DB_ENTITY_NO_ATTRIBUTES, DB_ENTITY_NO_PK, PROCEDURE_NO_PARAMS -> EditorPart.MEMBERS;

            case OBJ_RELATIONSHIP_NO_TARGET, DB_RELATIONSHIP_NO_TARGET -> EditorPart.TARGET;
            case DB_RELATIONSHIP_BOTH_TO_MANY -> EditorPart.CARDINALITY;
            case DB_RELATIONSHIP_ONE_TO_ONE_NO_FOREIGN_KEY, DB_RELATIONSHIP_FOREIGN_KEY_MISMATCH ->
                    EditorPart.FOREIGN_KEY;
            case OBJ_RELATIONSHIP_NULLIFY_NOT_NULL -> EditorPart.DELETE_RULE;
            case PROCEDURE_PARAMETER_NO_DIRECTION -> EditorPart.DIRECTION;

            case PROCEDURE_QUERY_NO_ROOT, PROCEDURE_QUERY_INVALID_ROOT, SQL_QUERY_NO_ROOT -> EditorPart.QUERY_ROOT;
            case OBJECT_SELECT_NO_ROOT, OBJECT_SELECT_INVALID_QL, OBJECT_SELECT_INVALID_QUALIFIER,
                 OBJECT_SELECT_INVALID_ORDERING_PATH, OBJECT_SELECT_INVALID_PREFETCH_PATH -> EditorPart.QUERY_TEXT;
            case QUERY_MULTI_CACHE_GROUP -> EditorPart.CACHE_GROUP;
            case SQL_QUERY_NO_DEFAULT_SQL -> EditorPart.DEFAULT_SQL;
            case SQL_QUERY_INVALID_DIALECT -> EditorPart.UNKNOWN_DIALECT_SQL;

            case null, default -> null;
        };
    }
}
