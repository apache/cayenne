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
import org.apache.cayenne.modeler.event.model.ObjEntityEvent;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.event.model.DataMapEvent;
import org.apache.cayenne.modeler.event.model.ProjectEvent;
import org.apache.cayenne.modeler.event.model.EmbeddableEvent;
import org.apache.cayenne.modeler.event.model.ProcedureEvent;
import org.apache.cayenne.modeler.event.model.QueryEvent;

import java.util.ArrayList;
import java.util.EventObject;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;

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

    public void forgetObject(EventObject e) {

        Consumer<List<DisplayEvent>> remover = list -> {
            Iterator<DisplayEvent> it = list.iterator();
            while (it.hasNext()) {
                DisplayEvent de = it.next();
                if (e instanceof DbEntityEvent && de instanceof DbEntityDisplayEvent) {
                    if (((DbEntityEvent) e).getEntity() == ((DbEntityDisplayEvent) de).entity()) {
                        it.remove();
                    }
                } else if (e instanceof ObjEntityEvent && de instanceof ObjEntityDisplayEvent) {
                    if (((ObjEntityEvent) e).getEntity() == ((ObjEntityDisplayEvent) de).entity()) {
                        it.remove();
                    }
                } else if (e instanceof EmbeddableEvent && de instanceof EmbeddableDisplayEvent) {
                    if (((EmbeddableEvent) e).getEmbeddable() == ((EmbeddableDisplayEvent) de).embeddable()) {
                        it.remove();
                    }
                } else if (e instanceof ProcedureEvent && de instanceof ProcedureDisplayEvent) {
                    if (((ProcedureEvent) e).getProcedure() == ((ProcedureDisplayEvent) de).procedure()) {
                        it.remove();
                    }
                } else if (e instanceof QueryEvent && de instanceof QueryDisplayEvent) {
                    if (((QueryEvent) e).getQuery() == ((QueryDisplayEvent) de).query()) {
                        it.remove();
                    }
                } else if (e instanceof DataMapEvent && de instanceof DataMapDisplayEvent) {
                    if (((DataMapEvent) e).getDataMap() == ((DataMapDisplayEvent) de).dataMap()) {
                        it.remove();
                    }
                } else if (e instanceof ProjectEvent && de instanceof ProjectDisplayEvent) {
                    if (((ProjectEvent) e).getProject() == ((ProjectDisplayEvent) de).project()) {
                        it.remove();
                    }
                }
            }
        };

        remover.accept(history);
        remover.accept(replayHistory);
    }

}
