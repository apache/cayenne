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

import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbJoin;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.util.Util;
import org.apache.cayenne.validation.ValidationResult;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

class DbRelationshipValidator extends ProjectNodeValidator<DbRelationship> {

    /**
     * @param configSupplier the config defining the behavior of this validator.
     * @since 5.0
     */
    public DbRelationshipValidator(Supplier<ValidationConfig> configSupplier) {
        super(configSupplier);
    }

    @Override
    public void validate(DbRelationship node, ValidationResult validationResult) {
        on(node, validationResult)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_NO_NAME, this::checkForName)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_NAME_DUPLICATE, this::checkForNameDuplicates)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_INVALID_NAME, this::validateName)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_PATH_DUPLICATE, this::checkForPathDuplicates)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_NO_TARGET, this::checkForTarget)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_TARGET_NOT_PK, this::checkForTargetPK)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_NO_JOINS, this::checkForJoins)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_INVALID_JOIN, this::validateJoins)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_BOTH_TO_MANY, this::validateReverse)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_DIFFERENT_TYPES, this::checkForSameTypes)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_FOREIGN_KEY_IN_GENERATED_PK,
                        this::checkOnGeneratedStrategyConflict)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_ONE_TO_ONE_NO_FOREIGN_KEY, this::checkForOneToOneForeignKey)
                .performIfEnabled(Inspection.DB_RELATIONSHIP_FOREIGN_KEY_MISMATCH, this::checkForForeignKeyMismatch);
    }

    private void checkForName(DbRelationship relationship, ValidationResult validationResult) {
        if (Util.isEmptyString(relationship.getName())) {
            addFailure(validationResult, relationship, "Name is not set");
        }
    }

    private void checkForNameDuplicates(DbRelationship relationship, ValidationResult validationResult) {
        if (relationship.getSourceEntity().getAttribute(relationship.getName()) != null) {
            // check if there are attributes having the same name
            addFailure(validationResult, relationship, "A DbAttribute has the same name");
        }
    }

    private void validateName(DbRelationship relationship, ValidationResult validationResult) {
        String invalidChars = NameValidator.invalidCharsInDbPathComponent(relationship.getName());
        if (invalidChars != null) {
            addFailure(validationResult, relationship, "Name contains invalid characters: %s",
                    quotedChars(invalidChars));
        }
    }

    /**
     * Per CAY-1813, make sure two (or more) DbRelationships do not map to the
     * same database path.
     */
    private void checkForPathDuplicates(DbRelationship relationship, ValidationResult validationResult) {
        if (relationship == null || relationship.getName() == null || relationship.getTargetEntityName() == null) {
            return;
        }
        String dbRelationshipPath = relationship.getTargetEntityName() + "." + getJoins(relationship);
        DbEntity entity = relationship.getSourceEntity();

        for (DbRelationship otherRelationship : entity.getRelationships()) {
            if (relationship == otherRelationship) {
                continue;
            }
            String otherDbRelationshipPath = otherRelationship.getTargetEntityName() + "." + getJoins(otherRelationship);
            if (dbRelationshipPath.equals(otherDbRelationshipPath)) {
                addFailure(validationResult, relationship, "Same target and joins as '%s'",
                        otherRelationship.getName());
                return;
            }
        }
    }

    private void checkForTarget(DbRelationship relationship, ValidationResult validationResult) {
        if (relationship.getTargetEntity() == null) {
            addFailure(validationResult, relationship, "Target is not set");
        }
    }

    private void checkForTargetPK(DbRelationship relationship, ValidationResult validationResult) {
        if (!relationship.isToPrimaryKey()) {
            DbRelationship reverseRelationship = relationship.getReverseRelationship();
            if (reverseRelationship != null && !reverseRelationship.isToPrimaryKey()) {
                addFailure(validationResult, relationship,
                        "Neither it nor its reverse joins to a primary key, which Cayenne doesn't support");
            }
        }
    }

    private void checkForJoins(DbRelationship relationship, ValidationResult validationResult) {
        if (relationship.getJoins().isEmpty()) {
            addFailure(validationResult, relationship, "No joins");
        }
    }

    private void validateJoins(DbRelationship relationship, ValidationResult validationResult) {
        for (DbJoin join : relationship.getJoins()) {
            if (join.getSource() == null && join.getTarget() == null) {
                addFailure(validationResult, relationship, "A join has neither a source nor a target column");
            } else if (join.getSource() == null) {
                addFailure(validationResult, relationship, "A join has no source column");
            } else if (join.getTarget() == null) {
                addFailure(validationResult, relationship, "A join has no target column");
            }
        }
    }

    private void validateReverse(DbRelationship relationship, ValidationResult validationResult) {
        if (relationship.getReverseRelationship() != null
                && relationship.isToMany()
                && relationship.getReverseRelationship().isToMany()) {
            addFailure(validationResult, relationship, "To-many, and so is its reverse '%s'",
                    relationship.getReverseRelationship().getName());
        }
    }

    private void checkForSameTypes(DbRelationship relationship, ValidationResult validationResult) {
        for (DbJoin join : relationship.getJoins()) {
            if (join.getSource() != null && join.getTarget() != null
                    && join.getSource().getType() != join.getTarget().getType()) {
                addFailure(validationResult, relationship, "Joined columns '%s' and '%s' have different types",
                        join.getSourceName(), join.getTargetName());
            }
        }
    }

    // exactly one side of a one-to-one must be marked as the FK; when it is joined PK to PK, the columns don't tell
    private void checkForOneToOneForeignKey(DbRelationship relationship, ValidationResult validationResult) {
        DbRelationship reverse = relationship.getReverseRelationship();
        if (relationship.isToMany() || reverse == null || reverse.isToMany()) {
            return;
        }
        if (!relationship.isForeignKey() && !reverse.isForeignKey()) {
            addFailure(validationResult, relationship,
                    "Neither it nor its reverse '%s' is marked as the foreign key", reverse.getName());
        } else if (relationship.isForeignKey() && reverse.isForeignKey()) {
            addFailure(validationResult, relationship,
                    "Both it and its reverse '%s' are marked as the foreign key", reverse.getName());
        }
    }

    // a to-many never holds the FK, and the to-one of a one-to-many always does
    private void checkForForeignKeyMismatch(DbRelationship relationship, ValidationResult validationResult) {
        if (relationship.isToMany()) {
            if (relationship.isForeignKey()) {
                addFailure(validationResult, relationship, "To-many, but marked as the foreign key");
            }
            return;
        }
        DbRelationship reverse = relationship.getReverseRelationship();
        if (reverse != null && reverse.isToMany() && !relationship.isForeignKey()) {
            addFailure(validationResult, relationship,
                    "To-one side of a one-to-many, but not marked as the foreign key");
        }
    }

    private void checkOnGeneratedStrategyConflict(DbRelationship relationship, ValidationResult validationResult) {
        if (!relationship.isIdentifying()) {
            return;
        }
        // one failure for the relationship, however many generated attributes there are
        Collection<DbAttribute> attributes = relationship.getSourceEntity().getGeneratedAttributes();
        for (DbAttribute attribute : attributes) {
            if (attribute.isGenerated()) {
                addFailure(validationResult, relationship,
                        "Its foreign key is part of the primary key, so the primary key can't be database-generated");
                return;
            }
        }
    }

    private String getJoins(DbRelationship relationship) {
        List<String> joins = new ArrayList<>();
        for (DbJoin join : relationship.getJoins()) {
            joins.add("[source=" + join.getSourceName() + ",target=" + join.getTargetName() + "]");
        }
        Collections.sort(joins);

        return String.join(",", joins);
    }
}
