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

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.db.Dialects;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.NamedSQLQuery;
import org.apache.cayenne.util.Util;
import org.apache.cayenne.validation.ValidationResult;

import java.util.Map;
import java.util.function.Supplier;

class SQLQueryValidator extends BaseQueryValidator<NamedSQLQuery> {

    /**
     * @param configSupplier the config defining the behavior of this validator.
     * @since 5.0
     */
    public SQLQueryValidator(Supplier<ValidationConfig> configSupplier) {
        super(configSupplier);
    }

    @Override
    protected ProjectNodeValidator<NamedSQLQuery>.Performer<NamedSQLQuery> validateQuery(
            NamedSQLQuery query, ValidationResult validationResult) {
        return super.validateQuery(query, validationResult)
                .performIfEnabled(Inspection.SQL_TEMPLATE_NO_ROOT, this::checkForRoot)
                .performIfEnabled(Inspection.SQL_TEMPLATE_NO_DEFAULT_SQL, this::checkForDefaultSQL)
                .performIfEnabled(Inspection.SQL_TEMPLATE_INVALID_DIALECT, this::checkDialects);
    }

    private void checkForRoot(NamedSQLQuery query, ValidationResult validationResult) {
        DataMap map = query.getDataMap();
        if (query.getRoot() == null && map != null) {
            addFailure(validationResult, query, "SQLTemplate query '%s' has no root", query.getName());
        }
    }

    private void checkForDefaultSQL(NamedSQLQuery query, ValidationResult validationResult) {
        if (!Util.isEmptyString(query.getSql())) {
            return;
        }
        // see if there is at least one dialect-specific template...
        for (Map.Entry<String, String> entry : query.getDialectSql().entrySet()) {
            if (!Util.isEmptyString(entry.getValue())) {
                return;
            }
        }
        addFailure(validationResult, query, "SQLTemplate query '%s' has no default SQL template", query.getName());
    }

    // the dialect names are checked for the format only, as the dialects of the runtime are not known here
    private void checkDialects(NamedSQLQuery query, ValidationResult validationResult) {
        for (String dialect : query.getDialectSql().keySet()) {
            try {
                Dialects.checkName(dialect);
            } catch (CayenneRuntimeException e) {
                addFailure(validationResult, query, "SQLTemplate query '%s' has SQL for an invalid dialect name '%s'",
                        query.getName(), dialect);
            }
        }
    }
}
