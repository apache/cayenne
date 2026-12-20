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

/**
 * @since 5.0
 */
// TODO: Some of these probably need a better description.
public enum Inspection {
    DATA_MAP_NO_NAME(Group.DATA_MAP, "Empty DataMap name"),
    DATA_MAP_NAME_DUPLICATE(Group.DATA_MAP, "Duplicate of a DataMap name"),
    DATA_MAP_JAVA_PACKAGE(Group.DATA_MAP, "Invalid Java package of a DataMap"),

    OBJ_ENTITY_NO_NAME(Group.OBJ_ENTITY, "Empty ObjEntity name"),
    OBJ_ENTITY_NAME_DUPLICATE(Group.OBJ_ENTITY, "Duplicate of ObjEntity name"),
    OBJ_ENTITY_NO_DB_ENTITY(Group.OBJ_ENTITY, "ObjEntity has no DbEntity mapping"),
    OBJ_ENTITY_INVALID_CLASS(Group.OBJ_ENTITY, "ObjEntity has invalid Java class"),
    OBJ_ENTITY_INVALID_SUPER_CLASS(Group.OBJ_ENTITY, "ObjEntity has invalid Java super class"),

    OBJ_ATTRIBUTE_NO_NAME(Group.OBJ_ATTRIBUTE, "Empty ObjAttribute name"),
    OBJ_ATTRIBUTE_INVALID_NAME(Group.OBJ_ATTRIBUTE, "Invalid ObjAttribute name"),
    OBJ_ATTRIBUTE_NO_TYPE(Group.OBJ_ATTRIBUTE, "Empty ObjAttribute type"),
    OBJ_ATTRIBUTE_NO_EMBEDDABLE(Group.OBJ_ATTRIBUTE, "Embedded ObjAttribute has no Embeddable"),
    OBJ_ATTRIBUTE_INVALID_MAPPING(Group.OBJ_ATTRIBUTE, "ObjAttribute has invalid mapping to a DbAttribute"),
    OBJ_ATTRIBUTE_PATH_DUPLICATE(Group.OBJ_ATTRIBUTE, "Duplicate of DB path of ObjAttribute"),
    OBJ_ATTRIBUTE_SUPER_NAME_DUPLICATE(Group.OBJ_ATTRIBUTE, "Duplicate of an ObjAttribute name in a super entity"),

    OBJ_RELATIONSHIP_NO_NAME(Group.OBJ_RELATIONSHIP, "Empty ObjRelationship name"),
    OBJ_RELATIONSHIP_NAME_DUPLICATE(Group.OBJ_RELATIONSHIP, "Duplicate of an ObjRelationship name"),
    OBJ_RELATIONSHIP_INVALID_NAME(Group.OBJ_RELATIONSHIP, "Invalid ObjRelationship name"),
    OBJ_RELATIONSHIP_NO_TARGET(Group.OBJ_RELATIONSHIP, "No ObjRelationship target"),
    OBJ_RELATIONSHIP_TARGET_NOT_PK(Group.OBJ_RELATIONSHIP, "ObjRelationship target attribute is not a primary key"),
    OBJ_RELATIONSHIP_INVALID_REVERSED(Group.OBJ_RELATIONSHIP, "Invalid reversed ObjRelationship"),
    OBJ_RELATIONSHIP_SEMANTIC_DUPLICATE(Group.OBJ_RELATIONSHIP,
            "ObjRelationships with same source and target entities"),
    OBJ_RELATIONSHIP_INVALID_MAPPING(Group.OBJ_RELATIONSHIP, "ObjRelationship has invalid mapping to a DbRelationship"),
    OBJ_RELATIONSHIP_NULLIFY_NOT_NULL(Group.OBJ_RELATIONSHIP, "Nullify delete rule with a mandatory foreign key"),
    /**
     * @deprecated the same as {@link #OBJ_RELATIONSHIP_SEMANTIC_DUPLICATE}, so it is not checked anymore. Kept, so that
     * the projects that turned it off still load.
     */
    @Deprecated(since = "6.0")
    OBJ_RELATIONSHIP_DUPLICATE_IN_ENTITY(Group.OBJ_RELATIONSHIP,
            "Duplicate of an ObjRelationship in the same ObjEntity", true),

    DB_ENTITY_NO_NAME(Group.DB_ENTITY, "Empty DbEntity name"),
    DB_ENTITY_NAME_DUPLICATE(Group.DB_ENTITY, "Duplicate of a DbEntity name"),
    DB_ENTITY_NO_ATTRIBUTES(Group.DB_ENTITY, "DbEntity has no attributes"),
    DB_ENTITY_NO_PK(Group.DB_ENTITY, "DbEntity has no primary key"),

    DB_ATTRIBUTE_NO_NAME(Group.DB_ATTRIBUTE, "Empty DbAttribute name"),
    DB_ATTRIBUTE_INVALID_NAME(Group.DB_ATTRIBUTE, "Invalid DbAttribute name"),
    DB_ATTRIBUTE_NO_TYPE(Group.DB_ATTRIBUTE, "Empty DbAttribute type"),

    DB_RELATIONSHIP_NO_NAME(Group.DB_RELATIONSHIP, "Empty DbRelationship name"),
    DB_RELATIONSHIP_NAME_DUPLICATE(Group.DB_RELATIONSHIP, "Duplicate of a DbRelationship name"),
    DB_RELATIONSHIP_INVALID_NAME(Group.DB_RELATIONSHIP, "Invalid DbRelationship name"),
    DB_RELATIONSHIP_PATH_DUPLICATE(Group.DB_RELATIONSHIP, "Duplicate of a DbRelationship path"),
    DB_RELATIONSHIP_NO_TARGET(Group.DB_RELATIONSHIP, "No DbRelationship target"),
    DB_RELATIONSHIP_TARGET_NOT_PK(Group.DB_RELATIONSHIP, "DbRelationship target attribute is not a primary key"),
    DB_RELATIONSHIP_NO_JOINS(Group.DB_RELATIONSHIP, "No DbRelationship joins"),
    DB_RELATIONSHIP_INVALID_JOIN(Group.DB_RELATIONSHIP, "Invalid DbRelationship join"),
    DB_RELATIONSHIP_BOTH_TO_MANY(Group.DB_RELATIONSHIP, "Both DbRelationship and the reversed one are to-many"),
    DB_RELATIONSHIP_DIFFERENT_TYPES(Group.DB_RELATIONSHIP,
            "Source and target DbRelationship attributes are of different types"),
    DB_RELATIONSHIP_FOREIGN_KEY_IN_GENERATED_PK(Group.DB_RELATIONSHIP,
            "DbRelationship foreign key is a part of a database-generated primary key"),
    DB_RELATIONSHIP_ONE_TO_ONE_NO_FOREIGN_KEY(Group.DB_RELATIONSHIP,
            "DbRelationship is a one-to-one, but the side that holds the foreign key is not marked"),
    DB_RELATIONSHIP_FOREIGN_KEY_MISMATCH(Group.DB_RELATIONSHIP,
            "DbRelationship foreign key flag doesn't match its multiplicity"),

    EMBEDDABLE_NO_NAME(Group.EMBEDDABLE, "Empty Embeddable name"),
    EMBEDDABLE_NAME_DUPLICATE(Group.EMBEDDABLE, "Duplicate of an Embeddable name"),

    EMBEDDABLE_ATTRIBUTE_NO_NAME(Group.EMBEDDABLE_ATTRIBUTE, "Empty EmbeddableAttribute name"),
    EMBEDDABLE_ATTRIBUTE_NO_TYPE(Group.EMBEDDABLE_ATTRIBUTE, "Empty EmbeddableAttribute type"),

    PROCEDURE_NO_NAME(Group.PROCEDURE, "Empty Procedure name"),
    PROCEDURE_NAME_DUPLICATE(Group.PROCEDURE, "Duplicate of Procedure name"),
    PROCEDURE_NO_PARAMS(Group.PROCEDURE, "Procedure returns a value but has no params"),

    PROCEDURE_PARAMETER_NO_NAME(Group.PROCEDURE_PARAMETER, "Empty ProcedureParameter name"),
    PROCEDURE_PARAMETER_NO_TYPE(Group.PROCEDURE_PARAMETER, "Empty ProcedureParameter type"),
    PROCEDURE_PARAMETER_NO_DIRECTION(Group.PROCEDURE_PARAMETER, "ProcedureParameter has no direction"),

    QUERY_NO_NAME(Group.QUERY, "Empty Query name"),
    QUERY_NAME_DUPLICATE(Group.QUERY, "Duplicate of a Query name"),
    QUERY_MULTI_CACHE_GROUP(Group.QUERY, "Query has several cache groups"),

    OBJECT_SELECT_NO_ROOT(Group.OBJECT_SELECT, "Empty ObjectSelect root",
            "ObjectSelect is empty, or its root entity is not mapped"),
    OBJECT_SELECT_INVALID_QL(Group.OBJECT_SELECT, "Invalid ObjectSelect syntax"),
    OBJECT_SELECT_INVALID_QUALIFIER(Group.OBJECT_SELECT, "Invalid ObjectSelect qualifier",
            "Invalid paths in the 'select', 'where' or 'having' clauses of an ObjectSelect"),
    OBJECT_SELECT_INVALID_ORDERING_PATH(Group.OBJECT_SELECT, "Invalid ObjectSelect ordering path"),
    OBJECT_SELECT_INVALID_PREFETCH_PATH(Group.OBJECT_SELECT, "Invalid ObjectSelect prefetch path"),

    PROCEDURE_QUERY_NO_ROOT(Group.PROCEDURE_QUERY, "Empty ProcedureQuery root"),
    PROCEDURE_QUERY_INVALID_ROOT(Group.PROCEDURE_QUERY, "Invalid ProcedureQuery root"),

    SQL_QUERY_NO_ROOT(Group.SQL_QUERY, "Empty SQLQuery root"),
    SQL_QUERY_NO_DEFAULT_SQL(Group.SQL_QUERY, "SQLQuery has no default SQL"),

    /**
     * @since 6.0
     */
    SQL_QUERY_INVALID_DIALECT(Group.SQL_QUERY, "SQLQuery has SQL for an invalid dialect name");

    private final Group group;
    private final String readableName;
    private final String description;
    private final boolean deprecated;

    Inspection(Group group, String name) {
        this(group, name, name, false);
    }

    Inspection(Group group, String name, boolean deprecated) {
        this(group, name, name, deprecated);
    }

    Inspection(Group group, String name, String description) {
        this(group, name, description, false);
    }

    Inspection(Group group, String name, String description, boolean deprecated) {
        this.group = group;
        this.readableName = name;
        this.description = description;
        this.deprecated = deprecated;
    }

    public Group group() {
        return group;
    }

    public String readableName() {
        return readableName;
    }

    public String description() {
        return description;
    }

    /**
     * Returns true if this inspection is no longer performed and is retained only so previously saved project
     * configurations that reference it still load. Deprecated inspections are hidden from the UI and not stored by
     * {@link ValidationConfig#applyTo}.
     *
     * @since 5.0
     */
    public boolean isDeprecated() {
        return deprecated;
    }

    @Override
    public String toString() {
        return readableName();
    }

    /**
     * @since 5.0
     */
    public enum Group {
        DATA_MAP("DataMap"),
        OBJ_ENTITY("ObjEntity"),
        OBJ_ATTRIBUTE("ObjAttribute"),
        OBJ_RELATIONSHIP("ObjRelationship"),
        DB_ENTITY("DbEntity"),
        DB_ATTRIBUTE("DbAttribute"),
        DB_RELATIONSHIP("DbRelationship"),
        EMBEDDABLE("Embeddable"),
        EMBEDDABLE_ATTRIBUTE("EmbeddableAttribute"),
        PROCEDURE("Procedure"),
        PROCEDURE_PARAMETER("ProcedureParameter"),
        QUERY("Query"),
        OBJECT_SELECT("ObjectSelect"),
        PROCEDURE_QUERY("ProcedureQuery"),
        SQL_QUERY("SQLQuery");

        private final String readableName;

        Group(String readableName) {
            this.readableName = readableName;
        }

        public String readableName() {
            return readableName;
        }

        @Override
        public String toString() {
            return readableName();
        }
    }
}
