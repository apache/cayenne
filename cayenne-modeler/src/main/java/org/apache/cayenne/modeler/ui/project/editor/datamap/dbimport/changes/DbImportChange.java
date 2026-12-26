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
package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.changes;

import org.apache.cayenne.dbsync.merge.token.MergerToken;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A change found by a DB import: an object of the DB layer to add, change or remove. The user either applies it as a
 * whole or skips it.
 */
class DbImportChange {

    enum Type {
        ADD, CHANGE, REMOVE
    }

    // in the order the changes of a table are listed
    enum Kind {
        TABLE("table"), COLUMN("column"), RELATIONSHIP("relationship"), PROCEDURE("procedure"), OTHER("");

        private final String label;

        Kind(String label) {
            this.label = label;
        }
    }

    private final Type type;
    private final Kind kind;
    private final String table;
    private final String name;
    private final String detail;
    private final List<MergerToken> tokens;
    private final Set<DbImportChange> needs;

    /**
     * @param table the name of the table that the changed object belongs to, or null for a table or a procedure
     */
    DbImportChange(Type type, Kind kind, String table, String name, String detail, MergerToken token) {
        this.type = type;
        this.kind = kind;
        this.table = table;
        this.name = name;
        this.detail = detail;
        this.tokens = new ArrayList<>();
        this.needs = new LinkedHashSet<>();
        tokens.add(token);
    }

    Type type() {
        return type;
    }

    Kind kind() {
        return kind;
    }

    String name() {
        return name;
    }

    /**
     * Returns what is different in a changed object, e.g. "NULL → NOT NULL". Empty for the added and removed objects.
     */
    String detail() {
        return detail;
    }

    /**
     * Returns the tokens that make the change. There may be more than one, e.g. a table is removed together with its
     * relationships. A token may also belong to more than one change, like that of a multi-column primary key.
     */
    List<MergerToken> tokens() {
        return tokens;
    }

    /**
     * Returns the changes that this one can't be applied without.
     */
    Set<DbImportChange> needs() {
        return needs;
    }

    /**
     * Returns whether the two changes can only be applied together, like the two sides of a relationship.
     */
    boolean isMutual(DbImportChange other) {
        return needs.contains(other) && other.needs.contains(this);
    }

    /**
     * Returns the kind and the full name of the changed object, e.g. "column PAINTING.PRICE".
     */
    String label() {
        String fullName = table != null ? table + "." + name : name;
        return kind == Kind.OTHER ? fullName : kind.label + " " + fullName;
    }

    @Override
    public String toString() {
        return type + " " + label();
    }
}
