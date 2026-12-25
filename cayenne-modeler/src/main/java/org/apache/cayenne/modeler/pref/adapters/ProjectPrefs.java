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

package org.apache.cayenne.modeler.pref.adapters;

import org.apache.cayenne.project.ProjectNode;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.map.Attribute;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.EmbeddableAttribute;
import org.apache.cayenne.map.Entity;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.ProcedureParameter;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.map.Relationship;
import org.apache.cayenne.modeler.pref.PrefsAdapter;
import org.apache.cayenne.modeler.project.ProjectSession;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import java.util.stream.Stream;

/**
 * Binding-style handler for the Modeler's last project selection. Loaded on project
 * open to restore selection, flushed on project close or Modeler close to persist it.
 */
public final class ProjectPrefs extends PrefsAdapter {

    private static final String EVENT_KEY = "event";

    private static final String DATA_MAP_KEY = "dataMap";
    private static final String OBJ_ENTITY_KEY = "objEntity";
    private static final String DB_ENTITY_KEY = "dbEntity";
    private static final String EMBEDDABLE_KEY = "embeddable";
    private static final String EMBEDDABLE_ATTRS_KEY = "embAttrs";
    private static final String OBJ_ATTRS_KEY = "objAttrs";
    private static final String DB_ATTRS_KEY = "dbAttrs";
    private static final String OBJ_RELS_KEY = "objRels";
    private static final String DB_RELS_KEY = "dbRels";
    private static final String PROCEDURE_KEY = "procedure";
    private static final String PROCEDURE_PARAMS_KEY = "procedureParams";
    private static final String QUERY_KEY = "query";
    private static final String MULTIPLE_OBJECTS_KEY = "multipleObjects";
    private static final String PARENT_OBJECT_KEY = "parentObject";

    private enum Kind {
        domain, dataMap,
        objEntity, dbEntity,
        objAttributes, dbAttributes,
        objRelationships, joins,
        embeddable, embeddableAttributes,
        procedure, procedureParameters,
        query, multipleObjects
    }

    public ProjectPrefs(Preferences prefs) {
        super(prefs);
    }

    public void load(ProjectSession session) {
        Kind kind = parseKind(prefs.get(EVENT_KEY, ""));
        if (kind == null) {
            return;
        }

        Project project = session.project();

        switch (kind) {
            case domain -> session.navigateTo(project);
            case multipleObjects -> restoreMultipleObjects(session, project);
            default -> {
                DataMap dataMap = project.getDataMap(prefs.get(DATA_MAP_KEY, ""));
                if (dataMap != null) {
                    restoreInDataMap(session, dataMap, kind);
                }
            }
        }
    }

    public void flush(ProjectSession session) {
        if (prefs == null) {
            return;
        }
        try {
            prefs.clear();
        } catch (BackingStoreException e) {
            // ignore
        }

        Kind kind = leafKind(session);
        if (kind == null) {
            return;
        }
        prefs.put(EVENT_KEY, kind.name());

        switch (kind) {
            case domain:
                break;
            case dataMap:
                saveDataMapPath(session);
                break;
            case objEntity:
            case dbEntity:
                saveEntityPath(session);
                break;
            case objAttributes:
                saveEntityPath(session);
                prefs.put(OBJ_ATTRS_KEY, joinNames(session.getSelectedObjAttributes()));
                break;
            case dbAttributes:
                saveEntityPath(session);
                prefs.put(DB_ATTRS_KEY, joinNames(session.getSelectedDbAttributes()));
                break;
            case objRelationships:
                saveEntityPath(session);
                prefs.put(OBJ_RELS_KEY, joinNames(session.getSelectedObjRelationships()));
                break;
            case joins:
                saveEntityPath(session);
                prefs.put(DB_RELS_KEY, joinNames(session.getSelectedDbRelationships()));
                break;
            case embeddable:
                saveEmbeddablePath(session);
                break;
            case embeddableAttributes:
                saveEmbeddablePath(session);
                prefs.put(EMBEDDABLE_ATTRS_KEY, joinNames(session.getSelectedEmbeddableAttributes()));
                break;
            case procedure:
                saveProcedurePath(session);
                break;
            case procedureParameters:
                saveProcedurePath(session);
                prefs.put(PROCEDURE_PARAMS_KEY, joinNames(session.getSelectedProcedureParameters()));
                break;
            case query:
                saveQueryPath(session);
                break;
            case multipleObjects:
                saveMultipleObjects(session);
                break;
        }
    }

    private static Kind leafKind(ProjectSession c) {
        if (c.getSelectedObjAttributes() != null && c.getSelectedObjAttributes().length > 0) {
            return Kind.objAttributes;
        }
        if (c.getSelectedDbAttributes() != null && c.getSelectedDbAttributes().length > 0) {
            return Kind.dbAttributes;
        }
        if (c.getSelectedObjRelationships() != null && c.getSelectedObjRelationships().length > 0) {
            return Kind.objRelationships;
        }
        if (c.getSelectedDbRelationships() != null && c.getSelectedDbRelationships().length > 0) {
            return Kind.joins;
        }
        if (c.getSelectedEmbeddableAttributes() != null && c.getSelectedEmbeddableAttributes().length > 0) {
            return Kind.embeddableAttributes;
        }
        if (c.getSelectedProcedureParameters() != null && c.getSelectedProcedureParameters().length > 0) {
            return Kind.procedureParameters;
        }
        if (c.getSelectedObjEntity() != null) {
            return Kind.objEntity;
        }
        if (c.getSelectedDbEntity() != null) {
            return Kind.dbEntity;
        }
        if (c.getSelectedEmbeddable() != null) {
            return Kind.embeddable;
        }
        if (c.getSelectedProcedure() != null) {
            return Kind.procedure;
        }
        if (c.getSelectedQuery() != null) {
            return Kind.query;
        }
        if (c.getSelectedDataMap() != null) {
            return Kind.dataMap;
        }
        if (c.getSelectedPaths() != null && c.getSelectedPaths().length > 0) {
            return Kind.multipleObjects;
        }
        if (c.getSelectedProject() != null) {
            return Kind.domain;
        }
        return null;
    }

    private static Kind parseKind(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            return Kind.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // -------------------- save helpers --------------------

    private void saveDataMapPath(ProjectSession session) {
        Project project = session.getSelectedProject();
        if (project == null) {
            return;
        }
        DataMap dataMap = session.getSelectedDataMap();
        if (dataMap != null) {
            prefs.put(DATA_MAP_KEY, dataMap.getName());
        }
    }

    private void saveEntityPath(ProjectSession session) {
        prefs.put(DATA_MAP_KEY, session.getSelectedDataMap().getName());

        ObjEntity objEntity = session.getSelectedObjEntity();
        DbEntity dbEntity = session.getSelectedDbEntity();
        if (objEntity != null) {
            prefs.put(OBJ_ENTITY_KEY, objEntity.getName());
        } else if (dbEntity != null) {
            prefs.put(DB_ENTITY_KEY, dbEntity.getName());
        }
    }

    private void saveEmbeddablePath(ProjectSession session) {
        prefs.put(DATA_MAP_KEY, session.getSelectedDataMap().getName());
        prefs.put(EMBEDDABLE_KEY, session.getSelectedEmbeddable().getClassName());
    }

    private void saveProcedurePath(ProjectSession session) {
        prefs.put(DATA_MAP_KEY, session.getSelectedDataMap().getName());
        prefs.put(PROCEDURE_KEY, session.getSelectedProcedure().getName());
    }

    private void saveQueryPath(ProjectSession session) {
        prefs.put(DATA_MAP_KEY, session.getSelectedDataMap().getName());
        prefs.put(QUERY_KEY, session.getSelectedQuery().getName());
    }

    private void saveMultipleObjects(ProjectSession session) {
        prefs.put(PARENT_OBJECT_KEY, nameOf(session.getSelectedParentPath()));

        ProjectNode[] paths = session.getSelectedPaths();
        if (paths == null) {
            prefs.put(MULTIPLE_OBJECTS_KEY, "");
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (ProjectNode object : paths) {
            String objectName = nameOf(object);
            if (!objectName.isEmpty()) {
                sb.append(objectName).append(",");
            }
        }
        prefs.put(MULTIPLE_OBJECTS_KEY, sb.toString());
    }

    // -------------------- restore helpers --------------------

    private void restoreInDataMap(ProjectSession session, DataMap dataMap, Kind kind) {
        Entity<?, ?, ?> entity = lookupEntity(dataMap);
        Embeddable embeddable = dataMap.getEmbeddable(prefs.get(EMBEDDABLE_KEY, ""));
        Procedure procedure = dataMap.getProcedure(prefs.get(PROCEDURE_KEY, ""));

        switch (kind) {
            case dataMap -> session.navigateTo(dataMap);
            case objEntity, dbEntity -> session.navigateTo(entity);
            case objAttributes -> restoreMembers(session, entity, OBJ_ATTRS_KEY, n -> entity.getAttribute(n));
            case dbAttributes -> restoreMembers(session, entity, DB_ATTRS_KEY, n -> entity.getAttribute(n));
            case objRelationships -> restoreMembers(session, entity, OBJ_RELS_KEY, n -> entity.getRelationship(n));
            case joins -> restoreMembers(session, entity, DB_RELS_KEY, n -> entity.getRelationship(n));
            case embeddable -> session.navigateTo(embeddable);
            case embeddableAttributes ->
                    restoreMembers(session, embeddable, EMBEDDABLE_ATTRS_KEY, n -> embeddable.getAttribute(n));
            case procedure -> session.navigateTo(procedure);
            case procedureParameters ->
                    restoreMembers(session, procedure, PROCEDURE_PARAMS_KEY, n -> lookupParameter(procedure, n));
            case query -> session.navigateTo(dataMap.getNamedQuery(prefs.get(QUERY_KEY, "")));
            default -> throw new IllegalArgumentException("Not in a DataMap: " + kind);
        }
    }

    private void restoreMembers(ProjectSession session, Object owner, String namesKey, Function<String, ?> byName) {
        if (owner != null) {
            session.navigateToAll(owner, lookupAll(namesKey, byName));
        }
    }

    private void restoreMultipleObjects(ProjectSession session, Project project) {
        DataMap parentMap = project.getDataMap(prefs.get(PARENT_OBJECT_KEY, ""));
        if (parentMap != null) {
            session.navigateToAll(parentMap, lookupAll(MULTIPLE_OBJECTS_KEY, n -> lookupInDataMap(parentMap, n)));
        } else {
            session.navigateToAll(project, lookupAll(MULTIPLE_OBJECTS_KEY, project::getDataMap));
        }
    }

    // -------------------- name lookups --------------------

    private Entity<?, ?, ?> lookupEntity(DataMap dataMap) {
        String objName = prefs.get(OBJ_ENTITY_KEY, "");
        return !objName.isEmpty()
                ? dataMap.getObjEntity(objName)
                : dataMap.getDbEntity(prefs.get(DB_ENTITY_KEY, ""));
    }

    private List<?> lookupAll(String namesKey, Function<String, ?> byName) {
        return Stream.of(prefs.get(namesKey, "").split(",")).map(byName).filter(Objects::nonNull).toList();
    }

    private static ProcedureParameter lookupParameter(Procedure procedure, String name) {
        for (ProcedureParameter p : procedure.getCallParameters()) {
            if (name.equals(p.getName())) {
                return p;
            }
        }
        return null;
    }

    private static ProjectNode lookupInDataMap(DataMap dataMap, String name) {
        if (dataMap.getObjEntity(name) != null) {
            return dataMap.getObjEntity(name);
        } else if (dataMap.getDbEntity(name) != null) {
            return dataMap.getDbEntity(name);
        } else if (dataMap.getEmbeddable(name) != null) {
            return dataMap.getEmbeddable(name);
        } else if (dataMap.getProcedure(name) != null) {
            return dataMap.getProcedure(name);
        } else {
            return dataMap.getNamedQuery(name);
        }
    }

    // -------------------- name formatting --------------------

    private static String joinNames(ProjectNode[] entries) {
        if (entries == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (ProjectNode entry : entries) {
            if (entry == null) {
                continue;
            }
            sb.append(nameOf(entry)).append(",");
        }
        return sb.toString();
    }

    private static String nameOf(ProjectNode object) {
        return switch (object) {
            case Entity<?, ?, ?> e -> e.getName();
            case Attribute<?, ?, ?> a -> a.getName();
            case Relationship<?, ?, ?> r -> r.getName();
            case Procedure p -> p.getName();
            case ProcedureParameter p -> p.getName();
            case DataMap dm -> dm.getName();
            case Embeddable e -> e.getClassName();
            case EmbeddableAttribute ea -> ea.getName();
            case NamedQuery qd -> qd.getName();
            default -> "";
        };
    }
}
