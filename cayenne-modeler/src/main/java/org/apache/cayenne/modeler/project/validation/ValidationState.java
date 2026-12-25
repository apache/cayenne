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
package org.apache.cayenne.modeler.project.validation;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.EventListenerList;

import org.apache.cayenne.map.Attribute;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.EmbeddableAttribute;
import org.apache.cayenne.map.Entity;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.ProcedureParameter;
import org.apache.cayenne.map.Relationship;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.projecttools.validation.Inspection;
import org.apache.cayenne.projecttools.validation.ProjectValidationFailure;
import org.apache.cayenne.projecttools.validation.ValidationConfig;
import org.apache.cayenne.validation.ValidationFailure;

/**
 * The validation problems of a project: the result of the last full validation run, and the results of the live
 * checks of the objects edited since. A live result of an object replaces the problems of that object from the full
 * run, everywhere except the Problems panel, until the next full run. The failures of the inspections disabled in the
 * project are not shown. The problems are grouped by their "owner": the entity, embeddable, procedure, query or
 * DataMap shown in an editor.
 */
public class ValidationState {

    private final Project project;
    private final EventListenerList listeners;

    private List<ValidationFailure> fullResult;
    private int runs;
    private final Map<Object, List<ValidationFailure>> liveResults;

    // derived from the above, rebuilt on each change
    private ValidationConfig config;
    private List<ValidationFailure> shownFullResult;
    private Map<Object, List<ValidationFailure>> byOwner;

    public ValidationState(Project project) {
        this.project = project;
        this.listeners = new EventListenerList();
        this.fullResult = List.of();
        this.liveResults = new IdentityHashMap<>();
        rebuild();
    }

    /**
     * Returns the object, whose editor shows a validation failure source: an entity for its attributes and
     * relationships, an embeddable for its attributes, a procedure for its parameters, or the source itself.
     */
    public static Object ownerOf(Object source) {
        return switch (source) {
            case Attribute<?, ?, ?> a -> a.getEntity();
            case Relationship<?, ?, ?> r -> r.getSourceEntity();
            case EmbeddableAttribute a -> a.getEmbeddable();
            case ProcedureParameter p -> p.getProcedure();
            case null, default -> source;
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
     * Returns the inspection that produced a failure, or null if unknown.
     */
    public static Inspection inspectionOf(ValidationFailure failure) {
        return failure instanceof ProjectValidationFailure pf ? pf.getInspection() : null;
    }

    /**
     * Returns the messages of the failures.
     */
    public static List<String> messages(List<ValidationFailure> failures) {
        List<String> messages = new ArrayList<>(failures.size());
        for (ValidationFailure f : failures) {
            messages.add(f.getDescription());
        }
        return messages;
    }

    public void addChangeListener(ChangeListener listener) {
        listeners.add(ChangeListener.class, listener);
    }

    public void removeChangeListener(ChangeListener listener) {
        listeners.remove(ChangeListener.class, listener);
    }

    /**
     * Stores the result of a full validation run, dropping the results of the live checks.
     */
    public void setFullResult(List<ValidationFailure> failures) {
        this.fullResult = failures;
        this.runs++;
        this.liveResults.clear();
        rebuild();
        fireChange();
    }

    /**
     * Stores the result of a live check of an owner. The failures of other owners are ignored.
     */
    public void setLiveResult(Object owner, List<ValidationFailure> failures) {
        List<ValidationFailure> own = new ArrayList<>();
        for (ValidationFailure f : failures) {
            if (ownerOf(f.getSource()) == owner) {
                own.add(f);
            }
        }

        liveResults.put(owner, own);
        rebuild();
        fireChange();
    }

    /**
     * Applies a change of the project inspections to the shown problems, with no new validation run.
     */
    public void inspectionsChanged() {
        rebuild();
        fireChange();
    }

    /**
     * Returns whether there was a full validation run.
     */
    public boolean hasRun() {
        return runs > 0;
    }

    /**
     * Returns the number of full validation runs, which tells a new run from a change of the shown result, when an
     * inspection is turned off.
     */
    public int getRuns() {
        return runs;
    }

    /**
     * Returns the shown failures of the last full run, as the live checks don't change them.
     */
    public List<ValidationFailure> getFullResult() {
        return shownFullResult;
    }

    /**
     * Returns the number of inspections disabled in the project.
     */
    public int getDisabledCount() {
        int count = 0;
        for (Inspection inspection : Inspection.values()) {
            if (!inspection.isDeprecated() && !config.isEnabled(inspection)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Returns the shown failures of an owner (an entity, embeddable, procedure, query or DataMap), including those
     * of its members, from the live check of the owner, if any, otherwise from the full run.
     */
    public List<ValidationFailure> failuresOf(Object owner) {
        return byOwner.getOrDefault(owner, List.of());
    }

    /**
     * Returns the shown failures of a source object: an owner itself or one of its members. An inherited
     * ObjAttribute is a new copy each time it is read, so the ObjAttributes match by entity and name.
     */
    public List<ValidationFailure> failuresFor(Object source) {
        List<ValidationFailure> result = new ArrayList<>(1);
        for (ValidationFailure f : failuresOf(ownerOf(source))) {
            if (sameSource(f.getSource(), source)) {
                result.add(f);
            }
        }
        return result;
    }

    /**
     * Returns the shown failures of a source object produced by one of the inspections.
     */
    public List<ValidationFailure> failuresFor(Object source, Set<Inspection> inspections) {
        List<ValidationFailure> result = new ArrayList<>(1);
        for (ValidationFailure f : failuresFor(source)) {
            if (inspections.contains(inspectionOf(f))) {
                result.add(f);
            }
        }
        return result;
    }

    private static boolean sameSource(Object a, Object b) {
        if (a == b) {
            return true;
        }

        return a instanceof ObjAttribute oa
                && b instanceof ObjAttribute ob
                && oa.getEntity() == ob.getEntity()
                && oa.getName() != null
                && oa.getName().equals(ob.getName());
    }

    private void rebuild() {
        config = ValidationConfig.fromProject(project);

        shownFullResult = new ArrayList<>();
        byOwner = new IdentityHashMap<>();
        for (ValidationFailure f : fullResult) {
            if (isShown(f)) {
                shownFullResult.add(f);

                Object owner = ownerOf(f.getSource());
                if (!liveResults.containsKey(owner)) {
                    byOwner.computeIfAbsent(owner, o -> new ArrayList<>()).add(f);
                }
            }
        }

        for (Map.Entry<Object, List<ValidationFailure>> e : liveResults.entrySet()) {
            for (ValidationFailure f : e.getValue()) {
                if (isShown(f)) {
                    byOwner.computeIfAbsent(e.getKey(), o -> new ArrayList<>()).add(f);
                }
            }
        }
    }

    private boolean isShown(ValidationFailure failure) {
        Inspection inspection = inspectionOf(failure);
        return inspection == null || config.isEnabled(inspection);
    }

    private void fireChange() {
        ChangeEvent event = new ChangeEvent(this);
        for (ChangeListener l : listeners.getListeners(ChangeListener.class)) {
            l.stateChanged(event);
        }
    }
}
