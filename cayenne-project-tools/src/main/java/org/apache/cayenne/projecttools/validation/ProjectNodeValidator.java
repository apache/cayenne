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

import org.apache.cayenne.project.ProjectNode;
import org.apache.cayenne.validation.SimpleValidationFailure;
import org.apache.cayenne.validation.ValidationFailure;
import org.apache.cayenne.validation.ValidationResult;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * A base superclass of various node validators.
 *
 * @since 3.1
 */
public abstract class ProjectNodeValidator<T extends ProjectNode> {

    protected final Supplier<ValidationConfig> configSupplier;

    /**
     * @param configSupplier the config defining the behavior of this validator.
     * @since 5.0
     */
    public ProjectNodeValidator(Supplier<ValidationConfig> configSupplier) {
        this.configSupplier = configSupplier;
    }

    /**
     * @param node             the node that needs to be validated.
     * @param validationResult the appendable validation result.
     * @since 5.0
     */
    public abstract void validate(T node, ValidationResult validationResult);

    public void addFailure(ValidationResult validationResult, T source, String messageFormat,
                           Object... messageParameters) {
        String message = String.format(messageFormat, messageParameters);
        validationResult.addFailure(new ProjectValidationFailure(source, message));
    }

    /**
     * Formats the invalid chars of a name for a message, e.g. "'#', '-'".
     *
     * @since 6.0
     */
    protected static String quotedChars(String chars) {
        StringBuilder buf = new StringBuilder();
        for (int i = 0; i < chars.length(); i++) {
            if (i > 0) {
                buf.append(", ");
            }
            buf.append('\'').append(chars.charAt(i)).append('\'');
        }
        return buf.toString();
    }

    public void addFailure(ValidationResult validationResult, SimpleValidationFailure failure) {
        validationResult.addFailure(failure);
    }

    protected Performer<T> on(T node, ValidationResult validationResult) {
        return new Performer<>(node, validationResult);
    }

    protected class Performer<N> {

        private final N node;
        private final ValidationResult validationResult;

        protected Performer(N node, ValidationResult validationResult) {
            this.node = node;
            this.validationResult = validationResult;
        }

        protected Performer<N> performIfEnabled(Inspection inspection, BiConsumer<N, ValidationResult> action) {
            return performIfEnabled(inspection, () -> action.accept(node, validationResult));
        }

        protected Performer<N> performIfEnabled(Inspection inspection, Runnable action) {
            if (configSupplier.get().isEnabled(inspection)) {
                performAndMarkFailures(inspection, action);
            }
            return this;
        }

        private void performAndMarkFailures(Inspection inspection, Runnable action) {

            // the result keeps the failures in the order they were added, so the new ones are past the old size
            int sizeBefore = validationResult.getFailures().size();
            action.run();

            List<ValidationFailure> failures = validationResult.getFailures();
            for (int i = sizeBefore; i < failures.size(); i++) {
                ((ProjectValidationFailure) failures.get(i)).setInspection(inspection);
            }
        }
    }
}
