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
package org.apache.cayenne.modeler.service.validator;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.projecttools.validation.DefaultProjectValidator;
import org.apache.cayenne.projecttools.validation.ValidationConfig;
import org.apache.cayenne.validation.ValidationResult;

public class ConfigurableProjectValidator extends DefaultProjectValidator {

    public ConfigurableProjectValidator(Application application) {
        super(() -> {
            Project project = application.getFrame().getProjectSession().project();
            return ValidationConfig.fromProject(project);
        });
    }

    /**
     * Validates the fields of a DataMap itself. Unlike {@code validate(map)}, doesn't validate its entities,
     * embeddables, procedures and queries.
     */
    public ValidationResult validateOwnFields(DataMap map) {
        ValidationResult result = new ValidationResult();
        getValidator(DataMap.class).validate(map, result);
        return result;
    }
}
