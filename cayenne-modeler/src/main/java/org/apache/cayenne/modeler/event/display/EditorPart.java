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
package org.apache.cayenne.modeler.event.display;

/**
 * A part of the editor of a project object that a display event can point to: a field, a table column or a tab.
 */
public enum EditorPart {
    NAME,
    TYPE,

    JAVA_PACKAGE,
    JAVA_CLASS,
    JAVA_SUPER_CLASS,

    /**
     * The mapping to the DB: a DbEntity or a path.
     */
    DB_MAPPING,

    /**
     * The attributes and relationships of an entity, or the parameters of a procedure.
     */
    MEMBERS,

    TARGET,
    CARDINALITY,
    FOREIGN_KEY,
    DELETE_RULE,
    DIRECTION,

    QUERY_ROOT,
    QUERY_TEXT,
    CACHE_GROUP,
    DEFAULT_SQL,

    /**
     * The SQL of a query for a dialect that Cayenne doesn't know.
     */
    UNKNOWN_DIALECT_SQL,

    /**
     * The inspections of a project.
     */
    INSPECTIONS
}
