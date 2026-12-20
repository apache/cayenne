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

import org.apache.cayenne.project.dbimport.FilterContainer;
import org.apache.cayenne.project.dbimport.IncludeTable;
import org.apache.cayenne.project.dbimport.PatternParam;

/**
 * A rule of a DB import config, together with the place in the config it was written at.
 *
 * @param rule      the rule itself: an {@link IncludeTable}, an exclude-table, an include-column, etc.
 * @param container where the rule was written: the DbImport (applies to all catalogs and schemas), a Catalog or a
 *                  Schema. For a rule nested in an include-table rule, it is the container of that include-table rule
 * @param parent    the include-table rule the rule is nested in, or null
 * @since 6.0
 */
public record FilterRule(PatternParam rule, FilterContainer container, IncludeTable parent) {

    // compares the rule objects by identity, as their own equals() only compares the pattern text, and two rules with
    // the same text can be in different places
    @Override
    public boolean equals(Object o) {
        return o instanceof FilterRule that
                && rule == that.rule
                && container == that.container
                && parent == that.parent;
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(rule);
    }
}
