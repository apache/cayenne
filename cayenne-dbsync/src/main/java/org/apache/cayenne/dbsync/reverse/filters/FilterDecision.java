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
package org.apache.cayenne.dbsync.reverse.filters;

import java.util.List;

/**
 * Whether the DB import filters take a DB object (a catalog, a schema, a table, a column or a procedure), and why.
 * Returned by the "decide*" methods of {@link FiltersConfig}.
 *
 * @param outcome whether the object is included. For a catalog or a schema, {@link Outcome#INCLUDED} means that it
 *                is in scope, and its tables and procedures are decided by the rules
 * @param reason  why
 * @param rule    the rule that decided it, when the reason is {@link Reason#RULE}. Null otherwise, and also for the
 *                filters built in code rather than from a DbImport config
 * @param matches all the rules whose pattern matches the object's name, deciding or not, in the order they are
 *                checked
 * @since 6.0
 */
public record FilterDecision(Outcome outcome, Reason reason, FilterRule rule, List<FilterRule> matches) {

    public enum Outcome {
        INCLUDED, EXCLUDED, IGNORED
    }

    public enum Reason {

        /**
         * Decided by the {@link FilterDecision#rule()}.
         */
        RULE,

        /**
         * Included, as nothing limits it: there are no include rules for its kind of objects, or, for a catalog or a
         * schema, the config lists none.
         */
        DEFAULT,

        /**
         * A catalog or a schema listed in the config.
         */
        LISTED,

        /**
         * The config lists catalogs, and this one is not among them (or is a system catalog).
         */
        CATALOG_NOT_LISTED,

        /**
         * The config lists schemas, and this one is not among them (or is a system schema).
         */
        SCHEMA_NOT_LISTED,

        /**
         * There are include rules for its kind of objects, and none matches it.
         */
        NO_INCLUDE_MATCHED,

        /**
         * A table in a schema with procedure include rules and no table include rules. Such a schema imports no
         * tables.
         */
        PROCEDURES_ONLY,

        /**
         * A column of a table that is not included.
         */
        TABLE_NOT_INCLUDED
    }
}
