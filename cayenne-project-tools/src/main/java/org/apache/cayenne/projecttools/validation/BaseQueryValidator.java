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
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.util.Util;
import org.apache.cayenne.validation.ValidationResult;

import java.util.function.Supplier;

/**
 * Base validation for all query types
 */
abstract class BaseQueryValidator<T extends NamedQuery> extends ProjectNodeValidator<T> {

    /**
     * @param configSupplier the config defining the behavior of this validator.
     * @since 5.0
     */
    public BaseQueryValidator(Supplier<ValidationConfig> configSupplier) {
        super(configSupplier);
    }

    @Override
    public void validate(T node, ValidationResult validationResult) {
        validateQuery(node, validationResult);
    }

    protected Performer<T> validateQuery(T query, ValidationResult validationResult) {
        return on(query, validationResult)
                .performIfEnabled(Inspection.QUERY_NO_NAME, this::checkForName)
                .performIfEnabled(Inspection.QUERY_NAME_DUPLICATE, this::checkForNameDuplicates)
                .performIfEnabled(Inspection.QUERY_MULTI_CACHE_GROUP, this::checkForMultiCacheGroup);
    }

    void checkForName(T query, ValidationResult validationResult) {

        // Must have name
        String name = query.getName();
        if (Util.isEmptyString(name)) {
            addFailure(validationResult, query, "Name is not set");
        }
    }

    void checkForNameDuplicates(T query, ValidationResult validationResult) {
        String name = query.getName();
        DataMap map = query.getDataMap();
        if (map == null || Util.isEmptyString(name)) {
            return;
        }

        // check for duplicate names in the parent context
        if (hasDuplicateNamedQueryInDataMap(query, map)) {
            addFailure(validationResult, query, "Another query has the same name");
            return;
        }

        Project project = query.getDataMap().getProject();
        if (project == null) {
            return;
        }

        // check for duplicate names in sibling contexts
        for (DataMap nextMap : project.getDataMaps()) {
            if (nextMap == map) {
                continue;
            }

            if (hasDuplicateNamedQueryInDataMap(query, nextMap)) {
                addFailure(validationResult, query, "A query in another DataMap has the same name");
                return;
            }
        }
    }

    void checkForMultiCacheGroup(T query, ValidationResult validationResult) {
        String cacheGroup = query.getCacheGroup();
        if (cacheGroup != null && cacheGroup.contains(",")) {
            addFailure(validationResult, query, "Several cache groups, which is deprecated");
        }
    }

    private boolean hasDuplicateNamedQueryInDataMap(NamedQuery namedQuery, DataMap dataMap) {
        for (final NamedQuery otherQuery : dataMap.getNamedQueries()) {
            if (otherQuery == namedQuery) {
                continue;
            }

            if (namedQuery.getName().equals(otherQuery.getName())) {
                return true;
            }
        }

        return false;
    }
}
