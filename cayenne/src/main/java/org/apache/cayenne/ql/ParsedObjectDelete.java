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
package org.apache.cayenne.ql;

import org.apache.cayenne.exp.DbPathExp;
import org.apache.cayenne.exp.Expression;
import org.apache.cayenne.query.ObjectDelete;

import java.util.Map;
import java.util.Objects;

/**
 * An ObjectDelete subclass produced by parsing Cayenne QL. Extends super with methods to inspect its contents.
 *
 * @since 6.0
 */
public final class ParsedObjectDelete extends ObjectDelete {

    /**
     * Parses a query String for inspection, keeping its "$name" parameters in the "where" clause unpruned.
     */
    public static ParsedObjectDelete parseUnbound(String ql) {
        return QLParser.parse(ql, QLParser::delete);
    }

    /**
     * Parses a query String, binding the values of its "$name" parameters by name, and pruning the conditions whose
     * parameters have no value, as {@link ObjectDelete#parse(String, Map)} does.
     */
    public static ParsedObjectDelete parse(String ql, Map<String, ?> params) {
        Objects.requireNonNull(params, "Null parameters, use parseUnbound(..) to keep the parameters of the query");
        return QLParser.parse(ql, parser -> {
            parser.setParameters(params);
            return parser.delete();
        });
    }

    ParsedObjectDelete(String entityName, boolean dbRoot, Expression where) {
        entityName(dbRoot ? DbPathExp.DB_PREFIX + entityName : entityName);
        if (where != null) {
            where(dbRoot ? QLSelectBuilder.dbRootPaths(where) : where);
        }
    }

    /**
     * Returns the name of the root ObjEntity, or null if the query is rooted in a DbEntity.
     */
    public String getEntityName() {
        return entityName;
    }

    /**
     * Returns the name of the root DbEntity, or null if the query is rooted in an ObjEntity.
     */
    public String getDbEntityName() {
        return dbEntityName;
    }

    /**
     * Returns whether the query is rooted in a DbEntity, i.e. is "delete from db:NAME".
     */
    public boolean isDbQuery() {
        return dbEntityName != null;
    }

    /**
     * Returns the "where" clause, or null if there is none.
     */
    public Expression getWhere() {
        return where;
    }
}
