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

import org.apache.cayenne.modeler.event.display.DataMapDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.DisplayEvent;
import org.apache.cayenne.modeler.event.display.ProjectDisplayEvent;
import org.apache.cayenne.modeler.event.display.EmbeddableDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProcedureDisplayEvent;
import org.apache.cayenne.modeler.event.display.QueryDisplayEvent;
import org.apache.cayenne.modeler.event.model.DataMapEvent;
import org.apache.cayenne.modeler.event.model.DbAttributeEvent;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.event.model.DbRelationshipEvent;
import org.apache.cayenne.modeler.event.model.EmbeddableAttributeEvent;
import org.apache.cayenne.modeler.event.model.EmbeddableEvent;
import org.apache.cayenne.modeler.event.model.ModelEvent;
import org.apache.cayenne.modeler.event.model.ObjAttributeEvent;
import org.apache.cayenne.modeler.event.model.ObjEntityEvent;
import org.apache.cayenne.modeler.event.model.ObjRelationshipEvent;
import org.apache.cayenne.modeler.event.model.ProcedureEvent;
import org.apache.cayenne.modeler.event.model.ProcedureParameterEvent;
import org.apache.cayenne.modeler.event.model.ProjectEvent;
import org.apache.cayenne.modeler.event.model.QueryEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public class ProjectNavigationHistory {
    private final static int MAX_HISTORY_SIZE = 20;

    private final List<DisplayEvent> history;
    private final List<DisplayEvent> replayHistory;
    private DisplayEvent currentEvent;

    public ProjectNavigationHistory() {
        this.history = new ArrayList<>(MAX_HISTORY_SIZE);
        this.replayHistory = new ArrayList<>(MAX_HISTORY_SIZE);
    }

    /**
     * Records an event that opened an object. The selection of members and of multiple objects is not a part of the
     * history.
     */
    public void recordEvent(DisplayEvent e) {
        switch (e) {
            case ProjectDisplayEvent ignored -> recordEvent(history, e);
            case DataMapDisplayEvent ignored -> recordEvent(history, e);
            case ObjEntityDisplayEvent ignored -> recordEvent(history, e);
            case DbEntityDisplayEvent ignored -> recordEvent(history, e);
            case EmbeddableDisplayEvent ignored -> recordEvent(history, e);
            case ProcedureDisplayEvent ignored -> recordEvent(history, e);
            case QueryDisplayEvent ignored -> recordEvent(history, e);
            default -> {
            }
        }
    }

    public void replayLastEvent(ProjectSession session) {

        if (history.isEmpty()) {
            return;
        }

        DisplayEvent e = history.remove(history.size() - 1);
        recordEvent(replayHistory, e);
        session.display(e);
    }


    public void replayNextEvent(ProjectSession session) {
        if (replayHistory.isEmpty()) {
            return;
        }

        DisplayEvent e = replayHistory.remove(replayHistory.size() - 1);
        recordEvent(history, e);
        session.display(e);
    }

    private void recordEvent(List<DisplayEvent> target, DisplayEvent e) {

        // "currentEvent" will be the same as "e" if this was caused by replay
        if (this.currentEvent != null && this.currentEvent != e) {
            if (target.size() >= MAX_HISTORY_SIZE) {
                target.remove(0);
            }

            target.add(this.currentEvent);
        }

        this.currentEvent = e;
    }

    public void forgetObject(ModelEvent event) {

        Predicate<DisplayEvent> displaysObject = switch (event) {
            case ProjectEvent e -> de -> de instanceof ProjectDisplayEvent d && d.project() == e.project();
            case DataMapEvent e -> de -> de instanceof DataMapDisplayEvent d && d.dataMap() == e.dataMap();
            case ObjEntityEvent e -> de -> de instanceof ObjEntityDisplayEvent d && d.entity() == e.entity();
            case DbEntityEvent e -> de -> de instanceof DbEntityDisplayEvent d && d.entity() == e.entity();
            case EmbeddableEvent e -> de -> de instanceof EmbeddableDisplayEvent d && d.embeddable() == e.embeddable();
            case ProcedureEvent e -> de -> de instanceof ProcedureDisplayEvent d && d.procedure() == e.procedure();
            case QueryEvent e -> de -> de instanceof QueryDisplayEvent d && d.query() == e.query();

            // the selection of members is not a part of the history
            case ObjAttributeEvent ignored -> de -> false;
            case DbAttributeEvent ignored -> de -> false;
            case ObjRelationshipEvent ignored -> de -> false;
            case DbRelationshipEvent ignored -> de -> false;
            case EmbeddableAttributeEvent ignored -> de -> false;
            case ProcedureParameterEvent ignored -> de -> false;
        };

        history.removeIf(displaysObject);
        replayHistory.removeIf(displaysObject);
    }
}
