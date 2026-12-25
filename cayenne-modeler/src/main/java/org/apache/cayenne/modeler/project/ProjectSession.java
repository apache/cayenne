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
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Per-project state and event hub. Tracks selection, dispatches model/display events,
 * manages dirty flag, navigation history, entity resolver, and project file change tracking.
 *
 * <p>Lives between project-open and project-close. Components that need to react to project
 * changes (selection, model edits) subscribe to events on this class. Components that need
 * to react to dirty-flag transitions register a {@link ProjectDirtyListener}.
 *
 * <p>The code that wants to display an object calls one of the {@code goTo..(..)} methods. The project tree and the
 * tables of the editors report what the user selected in them with {@code ..SelectionChanged(..)}.
 */
public class ProjectSession {

    protected final Application app;
    private final List<ProjectDirtyListener> dirtyListeners;

    private ProjectNavigationHistory navigationHistory;
    private EventListenerList listeners;
    private boolean dirty;
    private Project project;
    private ProjectSelection selection;
    private EntityResolver entityResolver;
    private ProjectFileChangeTracker fileChangeTracker;
    private ValidationState validation;

    public ProjectSession(Application app) {
        this.app = app;
        this.dirtyListeners = new ArrayList<>();
    }

    public Application app() {
        return app;
    }

    public Project project() {
        return project;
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
        if (selection.object != null) {
            return selection.object;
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
        this.selection = new ProjectSelection();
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

        addProjectDisplayListener(e -> globalActions.projectSelected());
        addDataMapDisplayListener(e -> globalActions.dataMapSelected());
        addObjEntityDisplayListener(e -> globalActions.objEntitySelected());
        addDbEntityDisplayListener(e -> globalActions.dbEntitySelected());
        addQueryDisplayListener(e -> globalActions.querySelected());
        addProcedureDisplayListener(e -> globalActions.procedureSelected());
        addMultipleObjectsDisplayListener(e -> globalActions.objectsSelected(e.nodes()));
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

        this.selection = null;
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
        return selection.project;
    }

    public DataMap getSelectedDataMap() {
        return selection.dataMap;
    }

    /**
     * Returns the DataMaps covered by the project tree selection: the selected DataMaps, and all DataMaps of a selected
     * project. Other selected nodes are ignored.
     */
    public List<DataMap> getSelectedDataMaps() {
        if (selection.nodes == null) {
            return switch (getSelectedObject()) {
                case DataMap dataMap -> List.of(dataMap);
                case Project selectedProject -> new ArrayList<>(selectedProject.getDataMaps());
                case null, default -> List.of();
            };
        }

        Set<DataMap> dataMaps = new LinkedHashSet<>();
        for (ProjectNode node : selection.nodes) {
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
        return selection.object(ObjEntity.class);
    }

    public Embeddable getSelectedEmbeddable() {
        return selection.object(Embeddable.class);
    }

    public DbEntity getSelectedDbEntity() {
        return selection.object(DbEntity.class);
    }

    public ObjAttribute[] getSelectedObjAttributes() {
        return selection.objAttributes;
    }

    public DbAttribute[] getSelectedDbAttributes() {
        return selection.dbAttributes;
    }

    public EmbeddableAttribute[] getSelectedEmbeddableAttributes() {
        return selection.embeddableAttributes;
    }

    public ObjRelationship[] getSelectedObjRelationships() {
        return selection.objRelationships;
    }

    public DbRelationship[] getSelectedDbRelationships() {
        return selection.dbRelationships;
    }

    public NamedQuery getSelectedQuery() {
        return selection.object(NamedQuery.class);
    }

    public Procedure getSelectedProcedure() {
        return selection.object(Procedure.class);
    }

    public ProcedureParameter[] getSelectedProcedureParameters() {
        return selection.procedureParameters;
    }

    public ProjectNode[] getSelectedPaths() {
        return selection.nodes;
    }

    public ProjectNode getSelectedParentPath() {
        return selection.parent;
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

    /**
     * Goes to a project object. Does nothing if the object is null, or is no longer in the project.
     */
    public void goTo(Object object) {
        goTo(object, null, EditorHighlights.NONE);
    }

    /**
     * Goes to a part of the editor of a project object: a tab, a table cell or a field. Does nothing if the object is
     * null, or is no longer in the project.
     *
     * @param editorPart the part to go to, or null to go to the object itself
     * @param highlights what to highlight in the editor of the object, or of its owner if the object is a member
     */
    public void goTo(Object object, EditorPart editorPart, EditorHighlights highlights) {
        Object target = ProjectObjects.current(project(), object);
        Object owner = ProjectObjects.ownerOf(target);

        if (owner == target) {
            displayObject(target, false, false, true, editorPart, highlights);
        } else {
            // the editor of the owner is opened first, and then goes to the member
            displayObject(owner, false, false, true, null, highlights);
            goToMembers(owner, List.of(target), editorPart, highlights);
        }
    }

    /**
     * Goes to an object that was just created: to the first tab of its editor, no matter what tab was open before.
     */
    public void goToNew(Object object) {
        displayObject(ProjectObjects.current(project(), object), true, false, true, null, EditorHighlights.NONE);
    }

    /**
     * Goes to several objects at once and selects them. The objects that are no longer in the project are ignored, and
     * if there are none left, goes to their parent.
     *
     * @param parent the project or the DataMap the objects are in, or the owner of the members, such as attributes
     */
    public void goToAll(Object parent, List<?> objects) {
        List<Object> present = objects.stream()
                .map(o -> ProjectObjects.current(project(), o))
                .filter(Objects::nonNull)
                .toList();

        if (present.isEmpty()) {
            goTo(parent);
        } else if (present.size() == 1) {
            goTo(present.getFirst());
        } else if (parent instanceof Project || parent instanceof DataMap) {
            display(new MultipleObjectsDisplayEvent(
                    (ProjectNode) parent, present.toArray(ProjectNode[]::new)));
        } else {
            displayObject(parent, false, false, true, null, EditorHighlights.NONE);
            goToMembers(parent, present, null, EditorHighlights.NONE);
        }
    }

    // the members may be of different types, e.g. both attributes and relationships of an entity
    private void goToMembers(Object owner, List<?> members, EditorPart part, EditorHighlights highlights) {
        Stream.<ProjectNode[]>of(
                        members.stream().filter(ObjAttribute.class::isInstance).toArray(ObjAttribute[]::new),
                        members.stream().filter(DbAttribute.class::isInstance).toArray(DbAttribute[]::new),
                        members.stream().filter(ObjRelationship.class::isInstance).toArray(ObjRelationship[]::new),
                        members.stream().filter(DbRelationship.class::isInstance).toArray(DbRelationship[]::new),
                        members.stream().filter(EmbeddableAttribute.class::isInstance)
                                .toArray(EmbeddableAttribute[]::new),
                        members.stream().filter(ProcedureParameter.class::isInstance)
                                .toArray(ProcedureParameter[]::new))
                .filter(m -> m.length > 0)
                .forEach(m -> displayMembers(owner, m, true, part, highlights));
    }

    /**
     * Goes to the neighbor of an object that was just removed, if that object, or something in it, is still open.
     *
     * @param parent  the project or the DataMap the object was in
     * @param removed the removed object
     */
    public void leaveRemoved(ProjectNode parent, ProjectNode removed) {
        if (getSelectedObject() == removed || getSelectedDataMap() == removed) {
            goTo(ProjectObjects.neighborOf(parent, removed));
        }
    }

    /**
     * Called by the project tree when the user selects an object in it. Everything else should use
     * {@link #goTo(Object)}.
     */
    public void treeSelectionChanged(ProjectNode object) {
        displayObject(object, false, true, false, null, EditorHighlights.NONE);
    }

    /**
     * Called by the project tree when the user selects several objects in it.
     *
     * @param parent the parent of the objects, or null if they have different parents
     */
    public void treeSelectionChanged(ProjectNode parent, ProjectNode[] objects) {
        display(new MultipleObjectsDisplayEvent(parent, objects));
    }

    /**
     * Called by the tables of the editors when the user selects attributes, relationships or parameters in them.
     *
     * @param members the selected members, an empty array if there are none
     */
    public void memberSelectionChanged(ProjectNode owner, ProjectNode[] members) {
        displayMembers(owner, members, false, null, EditorHighlights.NONE);
    }

    private void displayObject(
            Object object,
            boolean firstTab,
            boolean unselectMembers,
            boolean revealing,
            EditorPart part,
            EditorHighlights highlights) {

        Project project = project();

        DisplayEvent event = switch (object) {
            case ObjEntity e -> new ObjEntityDisplayEvent(
                    project, e.getDataMap(), e, firstTab, unselectMembers, revealing, part, highlights);
            case DbEntity e -> new DbEntityDisplayEvent(
                    project, e.getDataMap(), e, firstTab, unselectMembers, revealing, part, highlights);
            case Embeddable e -> new EmbeddableDisplayEvent(
                    project, e.getDataMap(), e, firstTab, revealing, part, highlights);
            case Procedure p -> new ProcedureDisplayEvent(
                    project, p.getDataMap(), p, firstTab, revealing, part, highlights);
            case NamedQuery q -> new QueryDisplayEvent(
                    project, q.getDataMap(), q, revealing, part, highlights);
            case DataMap m -> new DataMapDisplayEvent(
                    project, m, firstTab, revealing, part, highlights);
            case Project p -> new ProjectDisplayEvent(p, revealing, part, highlights);
            // removed from the project, or not a displayed object
            case null, default -> null;
        };

        if (event != null) {
            display(event);
        }
    }

    private void displayMembers(
            Object owner,
            ProjectNode[] members,
            boolean revealing,
            EditorPart part,
            EditorHighlights highlights) {

        Project project = project();
        DataMap map = ProjectObjects.dataMapOf(owner);

        display(switch (members) {
            case ObjAttribute[] a -> new ObjAttributeDisplayEvent(
                    project, map, (ObjEntity) owner, revealing, part, highlights, a);
            case DbAttribute[] a -> new DbAttributeDisplayEvent(
                    project, map, (DbEntity) owner, revealing, part, highlights, a);
            case ObjRelationship[] r -> new ObjRelationshipDisplayEvent(
                    project, map, (ObjEntity) owner, revealing, part, highlights, r);
            case DbRelationship[] r -> new DbRelationshipDisplayEvent(
                    project, map, (DbEntity) owner, revealing, part, highlights, r);
            case EmbeddableAttribute[] a -> new EmbeddableAttributeDisplayEvent(
                    project, map, (Embeddable) owner, revealing, part, highlights, a);
            case ProcedureParameter[] p -> new ProcedureParameterDisplayEvent(
                    project, map, (Procedure) owner, revealing, part, highlights, p);
            default -> throw new IllegalArgumentException("Unexpected members: " + members.getClass().getName());
        });
    }

    /**
     * The single place where the selection changes and the display listeners are notified of it.
     */
    void display(DisplayEvent event) {
        boolean changed = selection.change(event);

        if (changed) {
            navigationHistory.recordEvent(event);
        }

        // the editor has something to do even if the object is open already
        if (changed || event.mainTabFocus() || event.revealing()) {
            notifyDisplayListeners(event);
        }
    }

    private void notifyDisplayListeners(DisplayEvent event) {
        switch (event) {
            case ProjectDisplayEvent e -> notifyListeners(ProjectDisplayListener.class, l -> l.projectSelected(e));
            case DataMapDisplayEvent e -> notifyListeners(DataMapDisplayListener.class, l -> l.dataMapSelected(e));
            case ObjEntityDisplayEvent e ->
                    notifyListeners(ObjEntityDisplayListener.class, l -> l.objEntitySelected(e));
            case DbEntityDisplayEvent e -> notifyListeners(DbEntityDisplayListener.class, l -> l.dbEntitySelected(e));
            case EmbeddableDisplayEvent e ->
                    notifyListeners(EmbeddableDisplayListener.class, l -> l.embeddableSelected(e));
            case ProcedureDisplayEvent e ->
                    notifyListeners(ProcedureDisplayListener.class, l -> l.procedureSelected(e));
            case QueryDisplayEvent e -> notifyListeners(QueryDisplayListener.class, l -> l.querySelected(e));
            case ObjAttributeDisplayEvent e ->
                    notifyListeners(ObjAttributeDisplayListener.class, l -> l.objAttributeSelected(e));
            case DbAttributeDisplayEvent e ->
                    notifyListeners(DbAttributeDisplayListener.class, l -> l.dbAttributeSelected(e));
            case ObjRelationshipDisplayEvent e ->
                    notifyListeners(ObjRelationshipDisplayListener.class, l -> l.currentObjRelationshipChanged(e));
            case DbRelationshipDisplayEvent e ->
                    notifyListeners(DbRelationshipDisplayListener.class, l -> l.dbRelationshipSelected(e));
            case EmbeddableAttributeDisplayEvent e ->
                    notifyListeners(EmbeddableAttributeDisplayListener.class, l -> l.embeddableAttributeSelected(e));
            case ProcedureParameterDisplayEvent e ->
                    notifyListeners(ProcedureParameterDisplayListener.class, l -> l.procedureParameterSelected(e));
            case MultipleObjectsDisplayEvent e ->
                    notifyListeners(MultipleObjectsDisplayListener.class, l -> l.multipleObjectsSelected(e));
        }
    }

    private <T extends EventListener> void notifyListeners(Class<T> type, Consumer<T> notifier) {
        for (T listener : listeners.getListeners(type)) {
            notifier.accept(listener);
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

    /**
     * Changes what is highlighted in the editor of the open object, with no navigation. The highlights that come with a
     * navigation are in the display event.
     */
    public void displayHighlights(EditorHighlights highlights) {
        for (EditorHighlightsListener l : listeners.getListeners(EditorHighlightsListener.class)) {
            l.highlightsChanged(highlights);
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
}
