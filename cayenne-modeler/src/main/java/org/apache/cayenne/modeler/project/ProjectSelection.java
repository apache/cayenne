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

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.EmbeddableAttribute;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.map.ProcedureParameter;
import org.apache.cayenne.modeler.event.display.DataMapDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbAttributeDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbRelationshipDisplayEvent;
import org.apache.cayenne.modeler.event.display.DisplayEvent;
import org.apache.cayenne.modeler.event.display.EmbeddableAttributeDisplayEvent;
import org.apache.cayenne.modeler.event.display.EmbeddableDisplayEvent;
import org.apache.cayenne.modeler.event.display.MultipleObjectsDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjAttributeDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjRelationshipDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProcedureDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProcedureParameterDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProjectDisplayEvent;
import org.apache.cayenne.modeler.event.display.QueryDisplayEvent;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectNode;

import java.util.Arrays;

/**
 * What is selected in a project: either an open object with the members selected in its editor, or several nodes of the
 * project tree. Changed by the display events.
 */
class ProjectSelection {

    Project project;
    DataMap dataMap;

    // the open project, DataMap, entity, embeddable, procedure or query
    ProjectNode object;

    ObjAttribute[] objAttributes;
    DbAttribute[] dbAttributes;
    ObjRelationship[] objRelationships;
    DbRelationship[] dbRelationships;
    EmbeddableAttribute[] embeddableAttributes;
    ProcedureParameter[] procedureParameters;

    ProjectNode[] nodes;
    ProjectNode parent;

    ProjectSelection() {
        clear();
    }

    /**
     * Returns the open object if it is of a given type, or null otherwise.
     */
    <T extends ProjectNode> T object(Class<T> type) {
        return type.isInstance(object) ? type.cast(object) : null;
    }

    /**
     * Selects what the event displays.
     *
     * @return false if it is selected already
     */
    boolean change(DisplayEvent event) {
        return switch (event) {
            case ProjectDisplayEvent e -> open(e.project(), null, e.project());
            case DataMapDisplayEvent e -> open(e.project(), e.dataMap(), e.dataMap());
            case ObjEntityDisplayEvent e -> open(e.project(), e.dataMap(), e.entity());
            case DbEntityDisplayEvent e -> open(e.project(), e.dataMap(), e.entity());
            case EmbeddableDisplayEvent e -> open(e.project(), e.dataMap(), e.embeddable());
            case ProcedureDisplayEvent e -> open(e.project(), e.dataMap(), e.procedure());
            case QueryDisplayEvent e -> open(e.project(), e.dataMap(), e.query());

            case ObjAttributeDisplayEvent e when !Arrays.equals(e.attributes(), objAttributes) -> {
                open(e.project(), e.dataMap(), e.entity());
                objAttributes = e.attributes();
                yield true;
            }
            case DbAttributeDisplayEvent e when !Arrays.equals(e.attributes(), dbAttributes) -> {
                open(e.project(), e.dataMap(), e.entity());
                dbAttributes = e.attributes();
                yield true;
            }
            case ObjRelationshipDisplayEvent e when !Arrays.equals(e.relationships(), objRelationships) -> {
                open(e.project(), e.dataMap(), e.entity());
                objRelationships = e.relationships();
                yield true;
            }
            case DbRelationshipDisplayEvent e when !Arrays.equals(e.relationships(), dbRelationships) -> {
                open(e.project(), e.dataMap(), e.entity());
                dbRelationships = e.relationships();
                yield true;
            }
            case EmbeddableAttributeDisplayEvent e when !Arrays.equals(e.attributes(), embeddableAttributes) -> {
                open(e.project(), e.dataMap(), e.embeddable());
                embeddableAttributes = e.attributes();
                yield true;
            }
            case ProcedureParameterDisplayEvent e when !Arrays.equals(e.parameters(), procedureParameters) -> {
                open(e.project(), e.dataMap(), e.procedure());
                procedureParameters = e.parameters();
                yield true;
            }

            case MultipleObjectsDisplayEvent e -> {
                clear();
                nodes = e.nodes();
                parent = e.parentNode();
                yield true;
            }

            // the members are selected already
            default -> false;
        };
    }

    private boolean open(Project project, DataMap dataMap, ProjectNode object) {
        if (this.object == object) {
            return false;
        }

        clear();
        this.project = project;
        this.dataMap = dataMap;
        this.object = object;
        return true;
    }

    private void clear() {
        project = null;
        dataMap = null;
        object = null;
        nodes = null;
        parent = null;

        // life is much easier if these guys are never null
        objAttributes = new ObjAttribute[0];
        dbAttributes = new DbAttribute[0];
        objRelationships = new ObjRelationship[0];
        dbRelationships = new DbRelationship[0];
        embeddableAttributes = new EmbeddableAttribute[0];
        procedureParameters = new ProcedureParameter[0];
    }
}
