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

import org.apache.cayenne.modeler.project.validation.LiveValidator;
import org.apache.cayenne.modeler.project.validation.ValidationState;
import org.apache.cayenne.project.ProjectNode;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.EmbeddableAttribute;
import org.apache.cayenne.map.EntityResolver;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.ProcedureParameter;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.event.display.*;
import org.apache.cayenne.modeler.event.model.*;
import org.apache.cayenne.modeler.pref.adapters.ProjectPrefs;
import org.apache.cayenne.modeler.service.action.GlobalActions;
import org.apache.cayenne.projecttools.ProjectNodeParentGetter;

import javax.swing.event.EventListenerList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EventListener;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;



/**
 * Per-project state and event hub. Tracks selection, dispatches model/display events,
 * manages dirty flag, navigation history, entity resolver, and project file change tracking.
 *
 * <p>Lives between project-open and project-close. Components that need to react to project
 * changes (selection, model edits) subscribe to events on this class. Components that need
 * to react to dirty-flag transitions register a {@link ProjectDirtyListener}.
 */
public class ProjectSession {

    protected final Application app;
    private final List<ProjectDirtyListener> dirtyListeners;
    private final ProjectNavigator navigator;

    private ProjectNavigationHistory navigationHistory;
    private EventListenerList listeners;
    private boolean dirty;
    private Project project;
    private State state;
    private EntityResolver entityResolver;
    private ProjectFileChangeTracker fileChangeTracker;
    private ValidationState validation;

    public ProjectSession(Application app) {
        this.app = app;
        this.dirtyListeners = new ArrayList<>();
        this.navigator = new ProjectNavigator(this);
    }

    public Application app() {
        return app;
    }

    public Project project() {
        return project;
    }

    /**
     * Returns the navigator, that goes to any object of the open project.
     */
    public ProjectNavigator navigator() {
        return navigator;
    }

    /**
     * Returns the validation problems of the open project, or null if no project is open.
     */
    public ValidationState validation() {
        return validation;
    }

    public EntityResolver entityResolver() {
        return entityResolver;
    }

    public void updateEntityResolver() {

        Collection<DataMap> dataMaps = project.getDataMaps();

        for (DataMap dataMap : dataMaps) {
            entityResolver.addDataMap(dataMap);
            dataMap.setNamespace(entityResolver);
        }
    }

    /**
     * Returns currently selected object, null if there are none, List if there are several
     */
    public Object getSelectedObject() {
        if (getSelectedObjEntity() != null) {
            return getSelectedObjEntity();
        } else if (getSelectedDbEntity() != null) {
            return getSelectedDbEntity();
        } else if (getSelectedEmbeddable() != null) {
            return getSelectedEmbeddable();
        } else if (getSelectedQuery() != null) {
            return getSelectedQuery();
        } else if (getSelectedProcedure() != null) {
            return getSelectedProcedure();
        } else if (getSelectedDataMap() != null) {
            return getSelectedDataMap();
        } else if (getSelectedProject() != null) {
            return getSelectedProject();
        } else if (getSelectedPaths() != null) { // multiple objects
            ProjectNode[] paths = getSelectedPaths();

            ProjectNodeParentGetter parentGetter = app.getProjectNodeParentGetter();
            Object parent = parentGetter.getParent(paths[0]);

            List<ProjectNode> result = new ArrayList<>(Arrays.asList(paths));

            /*
             * Here we sort the list of objects to minimize the risk that
             * objects will be pasted incorrectly. For instance, ObjEntity
             * should go before Query, to increase chances that Query's root
             * would be set.
             */
            result.sort(parent instanceof DataMap
                    ? ProjectComparators.forDataMapChildren()
                    : ProjectComparators.forProjectChildren());

            return result;
        }

        return null;
    }

    public void projectOpened(Project project) {

        this.project = project;

        this.navigationHistory = new ProjectNavigationHistory();
        this.state = new State();
        this.listeners = new EventListenerList();

        if (fileChangeTracker != null) {
            fileChangeTracker.interrupt();
        }

        fileChangeTracker = new ProjectFileChangeTracker(this);
        fileChangeTracker.setDaemon(true);
        fileChangeTracker.start();
        fileChangeTracker.reset();

        this.entityResolver = new EntityResolver();
        updateEntityResolver();

        GlobalActions globalActions = app.getActionManager();

        addDataMapDisplayListener(e -> globalActions.dataMapSelected());
        addObjEntityDisplayListener(e -> globalActions.objEntitySelected());
        addDbEntityDisplayListener(e -> globalActions.dbEntitySelected());
        addQueryDisplayListener(e -> globalActions.querySelected());
        addProcedureDisplayListener(e -> globalActions.procedureSelected());
        addMultipleObjectsDisplayListener(e -> globalActions.objectsSelected(e.getNodes()));
        addEmbeddableDisplayListener(e -> globalActions.embeddableSelected());

        this.validation = new ValidationState(project);
        new LiveValidator(this, app.getProjectValidator(), validation).listen();

        // the inspections are turned on and off in the project
        addProjectListener(e -> validation.inspectionsChanged());
    }

    public void projectClosed() {

        setDirty(false);
        app.getPrefsManager().resetTransientState(project);

        this.project = null;
        this.entityResolver = null;
        this.validation = null;

        if (fileChangeTracker != null) {
            fileChangeTracker.interrupt();
            fileChangeTracker = null;
        }

        this.state = null;
        this.listeners = null;
        this.navigationHistory = null;
    }

    public void saveSelectionToPrefs() {
        if (project == null) {
            return;
        }
        new ProjectPrefs(app.getPrefsManager().projectPref(project, null)).flush(this);
    }

    public void restoreSelectionFromPrefs() {
        if (project == null) {
            return;
        }
        new ProjectPrefs(app.getPrefsManager().projectPref(project, null)).load(this);
    }

    public boolean isDirty() {
        return dirty;
    }


    public Project getSelectedProject() {
        return state.project;
    }

    public DataMap getSelectedDataMap() {
        return state.dataMap;
    }

    /**
     * Returns the DataMaps covered by the project tree selection: the selected DataMaps, and all DataMaps of a selected
     * project. Other selected nodes are ignored.
     */
    public List<DataMap> getSelectedDataMaps() {
        if (state.paths == null) {
            return switch (getSelectedObject()) {
                case DataMap dataMap -> List.of(dataMap);
                case Project selectedProject -> new ArrayList<>(selectedProject.getDataMaps());
                case null, default -> List.of();
            };
        }

        Set<DataMap> dataMaps = new LinkedHashSet<>();
        for (ProjectNode node : state.paths) {
            switch (node) {
                case DataMap dataMap -> dataMaps.add(dataMap);
                case Project selectedProject -> dataMaps.addAll(selectedProject.getDataMaps());
                default -> {
                }
            }
        }
        return new ArrayList<>(dataMaps);
    }

    public ObjEntity getSelectedObjEntity() {
        return state.objEntity;
    }

    public Embeddable getSelectedEmbeddable() {
        return state.embeddable;
    }

    public DbEntity getSelectedDbEntity() {
        return state.dbEntity;
    }

    public ObjAttribute[] getSelectedObjAttributes() {
        return state.objAttributes;
    }

    public DbAttribute[] getSelectedDbAttributes() {
        return state.dbAttributes;
    }

    public EmbeddableAttribute[] getSelectedEmbeddableAttributes() {
        return state.embeddableAttributes;
    }

    public ObjRelationship[] getSelectedObjRelationships() {
        return state.objRelationships;
    }

    public DbRelationship[] getSelectedDbRelationships() {
        return state.joins;
    }

    public NamedQuery getSelectedQuery() {
        return state.query;
    }

    public Procedure getSelectedProcedure() {
        return state.procedure;
    }

    public ProcedureParameter[] getSelectedProcedureParameters() {
        return state.procedureParameters;
    }

    public ProjectNode[] getSelectedPaths() {
        return state.paths;
    }

    public ProjectNode getSelectedParentPath() {
        return state.parentPath;
    }

    public void addProjectDisplayListener(ProjectDisplayListener listener) {
        listeners.add(ProjectDisplayListener.class, listener);
    }

    public void addProjectListener(ProjectListener listener) {
        listeners.add(ProjectListener.class, listener);
    }

    public void removeProjectListener(ProjectListener listener) {
        listeners.remove(ProjectListener.class, listener);
    }

    public void addEditorHighlightsListener(EditorHighlightsListener listener) {
        listeners.add(EditorHighlightsListener.class, listener);
    }

    public void removeEditorHighlightsListener(EditorHighlightsListener listener) {
        listeners.remove(EditorHighlightsListener.class, listener);
    }

    public void addInspectionDisplayListener(InspectionDisplayListener listener) {
        listeners.add(InspectionDisplayListener.class, listener);
    }

    public void removeInspectionDisplayListener(InspectionDisplayListener listener) {
        listeners.remove(InspectionDisplayListener.class, listener);
    }

    public void addDataMapDisplayListener(DataMapDisplayListener listener) {
        listeners.add(DataMapDisplayListener.class, listener);
    }

    public void addDataMapListener(DataMapListener listener) {
        listeners.add(DataMapListener.class, listener);
    }

    public void removeDataMapListener(DataMapListener listener) {
        listeners.remove(DataMapListener.class, listener);
    }

    public void addDbEntityListener(DbEntityListener listener) {
        listeners.add(DbEntityListener.class, listener);
    }

    public void removeDbEntityListener(DbEntityListener listener) {
        listeners.remove(DbEntityListener.class, listener);
    }

    public void addProjectSavedListener(ProjectAfterSaveListener listener) {
        listeners.add(ProjectAfterSaveListener.class, listener);
    }

    public void removeProjectSavedListener(ProjectAfterSaveListener listener) {
        listeners.remove(ProjectAfterSaveListener.class, listener);
    }

    public void addObjEntityListener(ObjEntityListener listener) {
        listeners.add(ObjEntityListener.class, listener);
    }

    public void removeObjEntityListener(ObjEntityListener listener) {
        listeners.remove(ObjEntityListener.class, listener);
    }

    public void addDbEntityDisplayListener(DbEntityDisplayListener listener) {
        listeners.add(DbEntityDisplayListener.class, listener);
    }

    public void addObjEntityDisplayListener(ObjEntityDisplayListener listener) {
        listeners.add(ObjEntityDisplayListener.class, listener);
    }

    public void addEmbeddableDisplayListener(EmbeddableDisplayListener listener) {
        listeners.add(EmbeddableDisplayListener.class, listener);
    }

    public void addEmbeddableAttributeDisplayListener(EmbeddableAttributeDisplayListener listener) {
        listeners.add(EmbeddableAttributeDisplayListener.class, listener);
    }

    public void addDbAttributeListener(DbAttributeListener listener) {
        listeners.add(DbAttributeListener.class, listener);
    }

    public void removeDbAttributeListener(DbAttributeListener listener) {
        listeners.remove(DbAttributeListener.class, listener);
    }

    public void addDbAttributeDisplayListener(DbAttributeDisplayListener listener) {
        listeners.add(DbAttributeDisplayListener.class, listener);
    }

    public void addObjAttributeListener(ObjAttributeListener listener) {
        listeners.add(ObjAttributeListener.class, listener);
    }

    public void removeObjAttributeListener(ObjAttributeListener listener) {
        listeners.remove(ObjAttributeListener.class, listener);
    }

    public void addObjAttributeDisplayListener(ObjAttributeDisplayListener listener) {
        listeners.add(ObjAttributeDisplayListener.class, listener);
    }

    public void addDbRelationshipListener(DbRelationshipListener listener) {
        listeners.add(DbRelationshipListener.class, listener);
    }

    public void removeDbRelationshipListener(DbRelationshipListener listener) {
        listeners.remove(DbRelationshipListener.class, listener);
    }

    public void addDbRelationshipDisplayListener(DbRelationshipDisplayListener listener) {
        listeners.add(DbRelationshipDisplayListener.class, listener);
    }

    public void addObjRelationshipListener(ObjRelationshipListener listener) {
        listeners.add(ObjRelationshipListener.class, listener);
    }

    public void removeObjRelationshipListener(ObjRelationshipListener listener) {
        listeners.remove(ObjRelationshipListener.class, listener);
    }

    public void addObjRelationshipDisplayListener(ObjRelationshipDisplayListener listener) {
        listeners.add(ObjRelationshipDisplayListener.class, listener);
    }

    public void addQueryDisplayListener(QueryDisplayListener listener) {
        listeners.add(QueryDisplayListener.class, listener);
    }

    public void addQueryListener(QueryListener listener) {
        listeners.add(QueryListener.class, listener);
    }

    public void addProcedureDisplayListener(ProcedureDisplayListener listener) {
        listeners.add(ProcedureDisplayListener.class, listener);
    }

    public void addProcedureListener(ProcedureListener listener) {
        listeners.add(ProcedureListener.class, listener);
    }

    public void removeProcedureListener(ProcedureListener listener) {
        listeners.remove(ProcedureListener.class, listener);
    }

    public void addProcedureParameterListener(ProcedureParameterListener listener) {
        listeners.add(ProcedureParameterListener.class, listener);
    }

    public void removeProcedureParameterListener(ProcedureParameterListener listener) {
        listeners.remove(ProcedureParameterListener.class, listener);
    }

    public void addProcedureParameterDisplayListener(ProcedureParameterDisplayListener listener) {
        listeners.add(ProcedureParameterDisplayListener.class, listener);
    }

    public void addMultipleObjectsDisplayListener(MultipleObjectsDisplayListener listener) {
        listeners.add(MultipleObjectsDisplayListener.class, listener);
    }

    public void displayProject(ProjectDisplayEvent e) {
        boolean changed = e.getProject() != state.project || (
                state.dataMap != null || state.dbEntity != null || state.objEntity != null || state.procedure != null || state.query != null || state.embeddable != null
        );

        if (changed) {
            state = new State();
            state.project = e.getProject();
            navigationHistory.recordEvent(e);

            for (ProjectDisplayListener listener : listeners.getListeners(ProjectDisplayListener.class)) {
                listener.projectSelected(e);
            }

            if (e.getProject() == null) {
                app.getActionManager().projectOpened();
            } else {
                app.getActionManager().projectSelected();
            }
        }
    }


    /**
     * Informs all listeners of the ProjectEvent. Does not send the event to its
     * originator.
     */
    public void fireProjectEvent(ProjectEvent e) {
        setDirty(true);

        if (e.getType() == ModelEvent.Type.REMOVE) {
            navigationHistory.forgetObject(e);
        }

        for (ProjectListener listener : listeners.getListeners(ProjectListener.class)) {
            if (Objects.requireNonNull(e.getType()) == ModelEvent.Type.CHANGE) {
                listener.projectChanged(e);
            } else {
                throw new IllegalArgumentException("Invalid ProjectEvent type: " + e.getType());
            }
        }
    }

    public void displayDataMap(DataMapDisplayEvent e) {
        boolean changed = e.getDataMap() != state.dataMap || (
                state.dbEntity != null || state.objEntity != null || state.procedure != null || state.query != null || state.embeddable != null
        );

        if (changed) {
            state = new State();
            state.project = e.getProject();
            state.dataMap = e.getDataMap();

            navigationHistory.recordEvent(e);
        }

        // Always deliver events that explicitly request main tab focus (e.g. "Create DataMap"),
        // even when selection is unchanged — otherwise the tab switch would be silently skipped.
        if (changed || e.isMainTabFocus() || e.isRevealing()) {
            for (DataMapDisplayListener listener : listeners.getListeners(DataMapDisplayListener.class)) {
                listener.dataMapSelected(e);
            }
        }
    }

    public void pauseFileChangeTracking() {
        fileChangeTracker.pauseTracking();
    }

    public void fireProjectAfterSaveEvent(ProjectAfterSaveEvent e) {
        fileChangeTracker.reset();
        app.getPrefsManager().commitProject(project);
        for (ProjectAfterSaveListener eventListener : listeners.getListeners(ProjectAfterSaveListener.class)) {
            eventListener.projectSaved(e);
        }
    }

    /**
     * Informs all listeners of the DataMapEvent. Does not send the event to its
     * originator.
     */
    public void fireDataMapEvent(DataMapEvent e) {
        setDirty(true);

        if (e.getType() == ModelEvent.Type.REMOVE) {
            navigationHistory.forgetObject(e);
        }

        for (DataMapListener eventListener : listeners.getListeners(DataMapListener.class)) {
            switch (e.getType()) {
                case ADD:
                    eventListener.dataMapAdded(e);
                    break;
                case CHANGE:
                    eventListener.dataMapChanged(e);
                    break;
                case REMOVE:
                    eventListener.dataMapRemoved(e);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid DataMapEvent type: " + e.getType());
            }
        }
    }

    public void fireObjEntityEvent(ObjEntityEvent e) {
        setDirty(true);

        if (e.getType() == ModelEvent.Type.REMOVE) {
            navigationHistory.forgetObject(e);
        }

        for (ObjEntityListener listener : listeners.getListeners(ObjEntityListener.class)) {
            switch (e.getType()) {
                case ADD:
                    listener.objEntityAdded(e);
                    break;
                case CHANGE:
                    listener.objEntityChanged(e);
                    break;
                case REMOVE:
                    listener.objEntityRemoved(e);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid ObjEntityEvent type: " + e.getType());
            }
        }
    }

    public void fireDbEntityEvent(DbEntityEvent e) {
        setDirty(true);

        if (e.getType() == ModelEvent.Type.REMOVE) {
            navigationHistory.forgetObject(e);
        }

        for (DbEntityListener listener : listeners.getListeners(DbEntityListener.class)) {
            switch (e.getType()) {
                case ADD:
                    listener.dbEntityAdded(e);
                    break;
                case CHANGE:
                    listener.dbEntityChanged(e);
                    break;
                case REMOVE:
                    listener.dbEntityRemoved(e);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid DbEntityEvent type: " + e.getType());
            }
        }
    }

    public void fireQueryEvent(QueryEvent e) {
        setDirty(true);

        if (e.getType() == ModelEvent.Type.REMOVE) {
            navigationHistory.forgetObject(e);
        }

        for (QueryListener eventListener : listeners.getListeners(QueryListener.class)) {
            switch (e.getType()) {
                case ADD:
                    eventListener.queryAdded(e);
                    break;
                case CHANGE:
                    eventListener.queryChanged(e);
                    break;
                case REMOVE:
                    eventListener.queryRemoved(e);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid ProcedureEvent type: " + e.getType());
            }
        }
    }

    public void fireProcedureEvent(ProcedureEvent e) {
        setDirty(true);

        if (e.getType() == ModelEvent.Type.REMOVE) {
            navigationHistory.forgetObject(e);
        }

        for (ProcedureListener eventListener : listeners.getListeners(ProcedureListener.class)) {
            switch (e.getType()) {
                case ADD:
                    eventListener.procedureAdded(e);
                    break;
                case CHANGE:
                    eventListener.procedureChanged(e);
                    break;
                case REMOVE:
                    eventListener.procedureRemoved(e);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid ProcedureEvent type: " + e.getType());
            }
        }
    }

    /**
     * Informs all listeners of the ProcedureEvent. Does not send the event to
     * its originator.
     */
    public void fireProcedureParameterEvent(ProcedureParameterEvent e) {
        setDirty(true);

        EventListener[] list = listeners.getListeners(ProcedureParameterListener.class);
        for (EventListener eventListener : list) {
            ProcedureParameterListener listener = (ProcedureParameterListener) eventListener;
            switch (e.getType()) {
                case ADD:
                    listener.procedureParameterAdded(e);
                    break;
                case CHANGE:
                    listener.procedureParameterChanged(e);
                    break;
                case REMOVE:
                    listener.procedureParameterRemoved(e);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid ProcedureParameterEvent type: " + e.getType());
            }
        }
    }


    public void rewindBackwards() {
        navigationHistory.replayLastEvent(this);
    }

    public void rewindForward() {
        navigationHistory.replayNextEvent(this);
    }

    public void displayObjEntity(ObjEntityDisplayEvent e) {
        boolean changed = e.getEntity() != state.objEntity;

        if (changed) {
            state = new State();
            state.project = e.getProject();
            state.dataMap = e.getDataMap();
            state.objEntity = e.getEntity();

            navigationHistory.recordEvent(e);
        }

        // Always deliver events that explicitly request main tab focus (e.g. "Create ObjEntity"),
        // even when selection is unchanged — otherwise the tab switch would be silently skipped.
        if (changed || e.isMainTabFocus() || e.isRevealing()) {
            for (ObjEntityDisplayListener l : listeners.getListeners(ObjEntityDisplayListener.class)) {
                l.objEntitySelected(e);
            }
        }
    }

    public void displayEmbeddable(EmbeddableDisplayEvent e) {
        boolean changed = e.getEmbeddable() != state.embeddable;

        if (changed) {
            state = new State();
            state.project = e.getProject();
            state.dataMap = e.getDataMap();
            state.embeddable = e.getEmbeddable();
            navigationHistory.recordEvent(e);
        }

        // Always deliver events that explicitly request main tab focus (e.g. "Create Embeddable"),
        // even when selection is unchanged — otherwise the tab switch would be silently skipped.
        if (changed || e.isMainTabFocus() || e.isRevealing()) {
            for (EmbeddableDisplayListener l : listeners.getListeners(EmbeddableDisplayListener.class)) {
                l.embeddableSelected(e);
            }
        }
    }

    public void displayQuery(QueryDisplayEvent e) {
        boolean changed = e.getQuery() != state.query;

        if (changed) {
            state = new State();
            state.project = e.getProject();
            state.dataMap = e.getDataMap();
            state.query = e.getQuery();
            navigationHistory.recordEvent(e);
        }

        if (changed || e.isRevealing()) {
            for (QueryDisplayListener l : listeners.getListeners(QueryDisplayListener.class)) {
                l.querySelected(e);
            }
        }
    }

    public void displayProcedure(ProcedureDisplayEvent e) {
        boolean changed = e.getProcedure() != state.procedure;

        if (changed) {
            state = new State();
            state.project = e.getProject();
            state.dataMap = e.getDataMap();
            state.procedure = e.getProcedure();
            navigationHistory.recordEvent(e);
        }

        // Always deliver events that explicitly request a tab reset (e.g. validator error click),
        // even when selection is unchanged — otherwise the tab switch would be silently skipped.
        if (changed || e.isTabReset() || e.isRevealing()) {
            for (ProcedureDisplayListener l : listeners.getListeners(ProcedureDisplayListener.class)) {
                l.procedureSelected(e);
            }
        }
    }

    public void displayProcedureParameter(ProcedureParameterDisplayEvent e) {
        boolean changed = !Arrays.equals(e.getProcedureParameters(), state.procedureParameters);

        if (changed) {
            if (state.procedure != e.getProcedure()) {
                state = new State();
                state.project = e.getProject();
                state.dataMap = e.getDataMap();
                state.procedure = e.getProcedure();
            }
            state.procedureParameters = e.getProcedureParameters();
        }

        if (changed || e.isRevealing()) {
            for (ProcedureParameterDisplayListener l : listeners.getListeners(ProcedureParameterDisplayListener.class)) {
                l.procedureParameterSelected(e);
            }
        }
    }

    public void displayDbEntity(DbEntityDisplayEvent e) {
        boolean changed = e.getEntity() != state.dbEntity;

        if (changed) {
            state = new State();
            state.project = e.getProject();
            state.dataMap = e.getDataMap();
            state.dbEntity = e.getEntity();
            navigationHistory.recordEvent(e);
        }

        // Always deliver events that explicitly request main tab focus (e.g. "Create DbEntity"),
        // even when selection is unchanged — otherwise the tab switch would be silently skipped.
        if (changed || e.isMainTabFocus() || e.isRevealing()) {
            for (DbEntityDisplayListener l : listeners.getListeners(DbEntityDisplayListener.class)) {
                l.dbEntitySelected(e);
            }
        }
    }

    /**
     * Notifies all listeners of the change(add, remove) and does the change.
     */
    public void fireDbAttributeEvent(DbAttributeEvent e) {
        setDirty(true);

        for (DbAttributeListener l : listeners.getListeners(DbAttributeListener.class)) {
            switch (e.getType()) {
                case ADD:
                    l.dbAttributeAdded(e);
                    break;
                case CHANGE:
                    l.dbAttributeChanged(e);
                    break;
                case REMOVE:
                    l.dbAttributeRemoved(e);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid DbAttributeEvent type: " + e.getType());
            }
        }
    }

    public void displayDbAttribute(DbAttributeDisplayEvent e) {
        boolean changed = !Arrays.equals(e.getAttributes(), state.dbAttributes);

        if (changed) {
            if (e.getEntity() != state.dbEntity) {
                state = new State();
                state.project = e.getProject();
                state.dataMap = e.getDataMap();
                state.dbEntity = e.getEntity();
            }
            state.dbAttributes = new DbAttribute[e.getAttributes().length];
            System.arraycopy(e.getAttributes(), 0, state.dbAttributes, 0, state.dbAttributes.length);
        }

        if (changed || e.isRevealing()) {
            for (DbAttributeDisplayListener l : listeners.getListeners(DbAttributeDisplayListener.class)) {
                l.dbAttributeSelected(e);
            }
        }
    }

    /**
     * Notifies all listeners of the change (add, remove) and does the change.
     */
    public void fireObjAttributeEvent(ObjAttributeEvent e) {
        setDirty(true);

        for (ObjAttributeListener listener : listeners.getListeners(ObjAttributeListener.class)) {
            switch (e.getType()) {
                case ADD:
                    listener.objAttributeAdded(e);
                    break;
                case CHANGE:
                    listener.objAttributeChanged(e);
                    break;
                case REMOVE:
                    listener.objAttributeRemoved(e);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid ObjAttributeEvent type: " + e.getType());
            }
        }
    }

    public void displayObjAttribute(ObjAttributeDisplayEvent e) {
        boolean changed = !Arrays.equals(e.getAttributes(), state.objAttributes);

        if (changed) {
            if (e.getEntity() != state.objEntity) {
                state = new State();
                state.project = e.getProject();
                state.dataMap = e.getDataMap();
                state.objEntity = e.getEntity();
            }
            state.objAttributes = new ObjAttribute[e.getAttributes().length];
            System.arraycopy(e.getAttributes(), 0, state.objAttributes, 0, state.objAttributes.length);
        }

        if (changed || e.isRevealing()) {
            for (ObjAttributeDisplayListener l : listeners.getListeners(ObjAttributeDisplayListener.class)) {
                l.objAttributeSelected(e);
            }
        }
    }

    public void displayEmbeddableAttribute(EmbeddableAttributeDisplayEvent ev) {
        boolean changed = !Arrays.equals(ev.getEmbeddableAttributes(), state.embeddableAttributes);

        if (changed) {
            if (ev.getEmbeddable() != state.embeddable) {
                state = new State();
                state.project = ev.getProject();
                state.dataMap = ev.getDataMap();
                state.embeddable = ev.getEmbeddable();
            }
            state.embeddableAttributes = new EmbeddableAttribute[ev.getEmbeddableAttributes().length];
            System.arraycopy(ev.getEmbeddableAttributes(), 0, state.embeddableAttributes, 0, state.embeddableAttributes.length);
        }

        if (changed || ev.isRevealing()) {
            for (EmbeddableAttributeDisplayListener l : listeners.getListeners(EmbeddableAttributeDisplayListener.class)) {
                l.embeddableAttributeSelected(ev);
            }
        }
    }

    /**
     * Notifies all listeners of the change(add, remove) and does the change.
     */
    public void fireDbRelationshipEvent(DbRelationshipEvent e) {
        setDirty(true);

        for (DbRelationshipListener listener : listeners.getListeners(DbRelationshipListener.class)) {
            switch (e.getType()) {
                case ADD:
                    listener.dbRelationshipAdded(e);
                    break;
                case CHANGE:
                    listener.dbRelationshipChanged(e);
                    break;
                case REMOVE:
                    listener.dbRelationshipRemoved(e);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid DbRelationshipEvent type: " + e.getType());
            }
        }
    }

    public void displayDbRelationship(DbRelationshipDisplayEvent e) {
        boolean changed = !Arrays.equals(e.getRelationships(), state.joins);

        if (changed) {
            if (e.getEntity() != state.dbEntity) {
                state = new State();
                state.project = e.getProject();
                state.dataMap = e.getDataMap();
                state.dbEntity = e.getEntity();
            }
            state.joins = new DbRelationship[e.getRelationships().length];
            System.arraycopy(e.getRelationships(), 0, state.joins, 0, state.joins.length);
        }

        if (changed || e.isRevealing()) {
            for (DbRelationshipDisplayListener listener : listeners.getListeners(DbRelationshipDisplayListener.class)) {
                listener.dbRelationshipSelected(e);
            }
        }
    }

    /**
     * Notifies all listeners of the change(add, remove) and does the change.
     */
    public void fireObjRelationshipEvent(ObjRelationshipEvent e) {
        setDirty(true);

        for (ObjRelationshipListener listener : listeners.getListeners(ObjRelationshipListener.class)) {
            switch (e.getType()) {
                case ADD:
                    listener.objRelationshipAdded(e);
                    break;
                case CHANGE:
                    listener.objRelationshipChanged(e);
                    break;
                case REMOVE:
                    listener.objRelationshipRemoved(e);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid ObjRelationshipEvent type: " + e.getType());
            }
        }
    }

    public void displayMultipleObjects(MultipleObjectsDisplayEvent e) {
        state = new State();
        state.paths = e.getNodes();
        state.parentPath = e.getParentNode();

        for (MultipleObjectsDisplayListener l : listeners.getListeners(MultipleObjectsDisplayListener.class)) {
            l.multipleObjectsSelected(e);
        }
    }

    public void displayObjRelationship(ObjRelationshipDisplayEvent e) {
        boolean changed = !Arrays.equals(e.getRelationships(), state.objRelationships);

        if (changed) {
            if (e.getEntity() != state.objEntity) {
                state = new State();
                state.project = e.getProject();
                state.dataMap = e.getDataMap();
                state.objEntity = e.getEntity();
            }
            state.objRelationships = new ObjRelationship[e.getRelationships().length];
            System.arraycopy(e.getRelationships(), 0, state.objRelationships, 0, state.objRelationships.length);
        }

        if (changed || e.isRevealing()) {
            for (ObjRelationshipDisplayListener l : listeners.getListeners(ObjRelationshipDisplayListener.class)) {
                l.currentObjRelationshipChanged(e);
            }
        }
    }

    /**
     * Changes what is highlighted in the editor of the open object, with no navigation. The highlights that come with a
     * navigation are in the display event.
     */
    public void displayHighlights(EditorHighlights highlights) {
        for (EditorHighlightsListener l : listeners.getListeners(EditorHighlightsListener.class)) {
            l.highlightsChanged(highlights);
        }
    }

    public void displayInspection(InspectionDisplayEvent event) {
        for (InspectionDisplayListener l : listeners.getListeners(InspectionDisplayListener.class)) {
            l.inspectionSelected(event);
        }
    }

    public void setDirty(boolean dirty) {
        if (this.dirty != dirty) {
            boolean wasDirty = this.dirty;
            this.dirty = dirty;

            for (ProjectDirtyListener listener : dirtyListeners) {
                listener.onDirtyChanged(wasDirty, dirty);
            }
        }
    }

    public void addDirtyListener(ProjectDirtyListener listener) {
        dirtyListeners.add(listener);
    }

    public void removeDirtyListener(ProjectDirtyListener listener) {
        dirtyListeners.remove(listener);
    }

    public void addEmbeddableAttributeListener(EmbeddableAttributeListener listener) {
        listeners.add(EmbeddableAttributeListener.class, listener);
    }

    public void addEmbeddableListener(EmbeddableListener listener) {
        listeners.add(EmbeddableListener.class, listener);
    }

    public void fireEmbeddableEvent(EmbeddableEvent e, DataMap map) {
        setDirty(true);
        for (EmbeddableListener listener : listeners.getListeners(EmbeddableListener.class)) {

            switch (e.getType()) {
                case ADD:
                    listener.embeddableAdded(e, map);
                    break;
                case CHANGE:
                    listener.embeddableChanged(e, map);
                    break;
                case REMOVE:
                    listener.embeddableRemoved(e, map);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid RelationshipEvent type: " + e.getType());
            }
        }
    }

    public void fireEmbeddableAttributeEvent(EmbeddableAttributeEvent e) {
        setDirty(true);
        for (EmbeddableAttributeListener listener : listeners.getListeners(EmbeddableAttributeListener.class)) {

            switch (e.getType()) {
                case ADD:
                    listener.embeddableAttributeAdded(e);
                    break;
                case CHANGE:
                    listener.embeddableAttributeChanged(e);
                    break;
                case REMOVE:
                    listener.embeddableAttributeRemoved(e);
                    break;
                default:
                    throw new IllegalArgumentException("Invalid RelationshipEvent type: " + e.getType());
            }
        }
    }

    public void fireProjectBeforeSaveEvent(ProjectBeforeSaveEvent e) {
        for (ProjectBeforeSaveListener listener : listeners.getListeners(ProjectBeforeSaveListener.class)) {
            listener.projectWillBeSaved(e);
        }
    }

    static class State {

        Project project;
        DataMap dataMap;
        ObjEntity objEntity;
        DbEntity dbEntity;
        Embeddable embeddable;

        EmbeddableAttribute[] embeddableAttributes;

        ObjAttribute[] objAttributes;
        DbAttribute[] dbAttributes;
        ObjRelationship[] objRelationships;
        DbRelationship[] joins;

        Procedure procedure;
        ProcedureParameter[] procedureParameters;
        NamedQuery query;
        ProjectNode[] paths;
        ProjectNode parentPath;

        State() {
            // life is much easier if these guys are never null
            embeddableAttributes = new EmbeddableAttribute[0];
            dbAttributes = new DbAttribute[0];
            joins = new DbRelationship[0];
            procedureParameters = new ProcedureParameter[0];
            objAttributes = new ObjAttribute[0];
            objRelationships = new ObjRelationship[0];
        }
    }
}
