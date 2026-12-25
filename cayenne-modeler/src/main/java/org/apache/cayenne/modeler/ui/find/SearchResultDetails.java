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

package org.apache.cayenne.modeler.ui.find;


import org.apache.cayenne.db.TypesMapping;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.EmbeddableAttribute;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ProcedureParameter;
import org.apache.cayenne.map.Relationship;

/**
 * Describes a project object by what tells it from the objects with the same name: its type, target, table or schema.
 */
final class SearchResultDetails {

    private SearchResultDetails() {
    }

    static String of(Object object) {
        String detail = switch (object) {
            case ObjEntity e -> e.getDbEntityName();
            case DbEntity e -> join(".", e.getCatalog(), e.getSchema());
            case ObjAttribute a -> join("  ", simpleName(a.getType()),
                    a.getDbAttributePath() != null ? a.getDbAttributePath().value() : null);
            case DbAttribute a -> sqlType(a.getType(), a.getMaxLength());
            case EmbeddableAttribute a -> simpleName(a.getType());
            case ProcedureParameter p -> sqlType(p.getType(), p.getMaxLength());
            case Relationship<?, ?, ?> r -> r.getTargetEntityName() != null ? "→ " + r.getTargetEntityName() : null;
            default -> null;
        };
        return detail != null ? detail : "";
    }

    private static String join(String separator, String s1, String s2) {
        boolean empty1 = s1 == null || s1.isEmpty();
        boolean empty2 = s2 == null || s2.isEmpty();
        return empty1 ? s2 : empty2 ? s1 : s1 + separator + s2;
    }

    private static String simpleName(String className) {
        return className != null ? className.substring(className.lastIndexOf('.') + 1) : null;
    }

    private static String sqlType(int type, int length) {
        String name = TypesMapping.getSqlNameByType(type);
        return name != null && length > 0 ? name + "(" + length + ")" : name;
    }
}
