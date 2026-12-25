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
package org.apache.cayenne.modeler.project;

import org.apache.cayenne.map.Attribute;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.EmbeddableAttribute;
import org.apache.cayenne.map.Entity;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.ProcedureParameter;
import org.apache.cayenne.map.Relationship;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * Finds the place of an object in the project.
 */
public final class ProjectObjects {

    private ProjectObjects() {
    }

    /**
     * Returns the object, whose editor shows a project object: an entity for its attributes and relationships, an
     * embeddable for its attributes, a procedure for its parameters, or the object itself.
     */
    public static Object ownerOf(Object object) {
        return switch (object) {
            case Attribute<?, ?, ?> a -> a.getEntity();
            case Relationship<?, ?, ?> r -> r.getSourceEntity();
            case EmbeddableAttribute a -> a.getEmbeddable();
            case ProcedureParameter p -> p.getProcedure();
            case null, default -> object;
        };
    }

    /**
     * Returns the DataMap of an owner, or null if the owner is not in a DataMap.
     */
    public static DataMap dataMapOf(Object owner) {
        return switch (owner) {
            case DataMap m -> m;
            case Entity<?, ?, ?> e -> e.getDataMap();
            case Embeddable e -> e.getDataMap();
            case Procedure p -> p.getDataMap();
            case NamedQuery q -> q.getDataMap();
            case null, default -> null;
        };
    }

    /**
     * Returns the object that the project has now in place of the given one: the object itself, or for a member that
     * was replaced by an edited copy, the member of the same owner with the same name. Returns null if the object was
     * removed. The removed objects can't be told by their parents, as they keep the references to them.
     */
    public static Object current(Project project, Object object) {
        if (object == null || object == project) {
            return object;
        }

        Object owner = ownerOf(object);
        DataMap map = dataMapOf(owner);
        if (map == null || !project.getDataMaps().contains(map) || !contains(siblings(map, owner), owner)) {
            return null;
        }

        return switch (object) {
            case ObjAttribute a -> currentMember(a.getEntity().getAttributes(), a, ObjAttribute::getName);
            case DbAttribute a -> currentMember(a.getEntity().getAttributes(), a, DbAttribute::getName);
            case ObjRelationship r ->
                    currentMember(r.getSourceEntity().getRelationships(), r, ObjRelationship::getName);
            case DbRelationship r -> currentMember(r.getSourceEntity().getRelationships(), r, DbRelationship::getName);
            case EmbeddableAttribute a ->
                    currentMember(a.getEmbeddable().getAttributes(), a, EmbeddableAttribute::getName);
            case ProcedureParameter p ->
                    currentMember(p.getProcedure().getCallParameters(), p, ProcedureParameter::getName);
            default -> object;
        };
    }

    /**
     * Returns the object that is next to a removed one in the project tree: the one after it, the last one if there is
     * none after it, or the parent if there is nothing left.
     *
     * @param parent  the project or the DataMap the object was in
     * @param removed an object that is no longer in the parent
     */
    public static ProjectNode neighborOf(ProjectNode parent, ProjectNode removed) {
        List<ProjectNode> children = new ArrayList<>();
        Comparator<ProjectNode> order = ProjectComparators.forDataMapChildren();
        switch (parent) {
            case Project p -> {
                children.addAll(p.getDataMaps());
                order = ProjectComparators.forProjectChildren();
            }
            case DataMap m -> {
                children.addAll(m.getObjEntities());
                children.addAll(m.getEmbeddables());
                children.addAll(m.getDbEntities());
                children.addAll(m.getProcedures());
                children.addAll(m.getNamedQueries());
            }
            default -> {
            }
        }

        children.sort(order);
        for (ProjectNode child : children) {
            if (order.compare(child, removed) > 0) {
                return child;
            }
        }
        return children.isEmpty() ? parent : children.getLast();
    }

    private static Collection<?> siblings(DataMap map, Object owner) {
        return switch (owner) {
            case ObjEntity e -> map.getObjEntities();
            case DbEntity e -> map.getDbEntities();
            case Embeddable e -> map.getEmbeddables();
            case Procedure p -> map.getProcedures();
            case NamedQuery q -> map.getNamedQueries();
            default -> List.of(owner);
        };
    }

    private static <T> T currentMember(Collection<? extends T> members, T member, Function<T, String> nameOf) {
        if (contains(members, member)) {
            return member;
        }

        String name = nameOf.apply(member);
        for (T m : members) {
            if (name != null && name.equals(nameOf.apply(m))) {
                return m;
            }
        }
        return null;
    }

    private static boolean contains(Collection<?> objects, Object object) {
        for (Object o : objects) {
            if (o == object) {
                return true;
            }
        }
        return false;
    }
}
