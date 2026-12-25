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

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.EmbeddableAttribute;
import org.apache.cayenne.map.Entity;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.ProcedureParameter;
import org.apache.cayenne.map.Attribute;
import org.apache.cayenne.map.Relationship;
import org.apache.cayenne.project.Project;

/**
 * Finds the project objects by name, ignoring the case. The search string is a regular expression that matches any part
 * of a name, or plain text if it is not a valid expression. A DbEntity is also found by its catalog and schema.
 */
public class ProjectSearch {

    private final Pattern pattern;

    public ProjectSearch(String text) {
        this.pattern = compile(text);
    }

    private static Pattern compile(String text) {
        try {
            return Pattern.compile(text, Pattern.CASE_INSENSITIVE);
        } catch (PatternSyntaxException e) {
            return Pattern.compile(text, Pattern.CASE_INSENSITIVE | Pattern.LITERAL);
        }
    }

    /**
     * Returns the matching objects of all DataMaps. An object with members, such as an entity, is directly followed by
     * its matching members, whether or not it matches itself.
     */
    public List<Object> find(Project project) {
        List<Object> found = new ArrayList<>();
        for (DataMap map : sorted(project.getDataMaps(), DataMap::getName)) {
            sorted(map.getObjEntities(), Entity::getName).forEach(e -> findInEntity(e, found));
            sorted(map.getDbEntities(), Entity::getName).forEach(e -> findInEntity(e, found));
            sorted(map.getEmbeddables(), Embeddable::getClassName).forEach(e -> findInEmbeddable(e, found));
            sorted(map.getProcedures(), Procedure::getName).forEach(p -> findInProcedure(p, found));
            findAll(map.getNamedQueries(), NamedQuery::getName, found);
        }
        return found;
    }

    private void findInEntity(Entity<?, ?, ?> entity, List<Object> found) {
        if (matches(entity.getName())
                || entity instanceof DbEntity e && (matches(e.getCatalog()) || matches(e.getSchema()))) {
            found.add(entity);
        }
        findAll(entity.getAttributes(), Attribute::getName, found);
        findAll(entity.getRelationships(), Relationship::getName, found);
    }

    private void findInEmbeddable(Embeddable embeddable, List<Object> found) {
        if (matches(embeddable.getClassName())) {
            found.add(embeddable);
        }
        findAll(embeddable.getAttributes(), EmbeddableAttribute::getName, found);
    }

    private void findInProcedure(Procedure procedure, List<Object> found) {
        if (matches(procedure.getName())) {
            found.add(procedure);
        }
        findAll(procedure.getCallParameters(), ProcedureParameter::getName, found);
    }

    private <T> void findAll(Collection<? extends T> objects, Function<T, String> name, List<Object> found) {
        for (T object : sorted(objects, name)) {
            if (matches(name.apply(object))) {
                found.add(object);
            }
        }
    }

    private boolean matches(String name) {
        return name != null && pattern.matcher(name).find();
    }

    private static <T> List<T> sorted(Collection<? extends T> objects, Function<T, String> name) {
        List<T> sorted = new ArrayList<>(objects);
        sorted.sort(Comparator.comparing(name, Comparator.nullsFirst(String.CASE_INSENSITIVE_ORDER)));
        return sorted;
    }
}
