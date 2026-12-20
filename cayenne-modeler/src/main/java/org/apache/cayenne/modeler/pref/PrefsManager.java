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
package org.apache.cayenne.modeler.pref;

import org.apache.cayenne.project.Project;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.pref.migration.toV5._1_DbConnectorsMigration;
import org.apache.cayenne.modeler.pref.migration.toV5._2_ClasspathMigration;
import org.apache.cayenne.modeler.pref.migration.toV5._3_GeneralPrefsMigration;
import org.apache.cayenne.modeler.pref.migration.toV5._4_RecentProjectsMigration;
import org.apache.cayenne.modeler.pref.migration.toV5._5_FrameGeometryMigration;
import org.apache.cayenne.modeler.pref.migration.toV5._6_ProjectSplitPaneMigration;
import org.apache.cayenne.modeler.pref.migration.toV5._7_EntityTablePrefsMigration;
import org.apache.cayenne.modeler.pref.migration.toV5._8_RemoveRedundantPathIndexMigration;
import org.apache.cayenne.modeler.pref.migration.toV5._9_RemoveSuperclassPackageMigration;
import org.apache.cayenne.modeler.pref.migration.toV6._10_LogConsoleDockMigration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.net.URL;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;
import java.util.stream.Stream;


/**
 * A stateful preferences manager for the Application. Handles preference versioning, DataMap and project renaming,
 * locating preference nodes under the common root, etc.
 */
public class PrefsManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(PrefsManager.class);

    private static final String UNSAVED_PREFIX = "unsaved-";

    private static final String UI_NODE = "ui";
    private static final String META_NODE = "_meta";

    private static final String MIGRATIONS_VERSION_KEY = "migrationsAppliedVersion";

    private final List<PreferenceMigration> migrations;

    private final PrefsLocator locator;

    // Unsaved ids are keyed by identity and can't clash between projects. They are removed per project on reset
    private final Map<Project, String> newProjectIds;

    // Staging records are keyed by the new path id, and are kept per project, so that with several projects open at
    // once, resetting the state of one of them (on save, open or close) doesn't affect the others
    private final Map<Project, Staging> staging;

    private static List<PreferenceMigration> migrations() {
        return Stream.of(
                        new _1_DbConnectorsMigration(),
                        new _2_ClasspathMigration(),
                        new _3_GeneralPrefsMigration(),
                        new _4_RecentProjectsMigration(),
                        new _5_FrameGeometryMigration(),
                        new _6_ProjectSplitPaneMigration(),
                        new _7_EntityTablePrefsMigration(),
                        new _8_RemoveRedundantPathIndexMigration(),
                        new _9_RemoveSuperclassPackageMigration(),
                        new _10_LogConsoleDockMigration())

                // just in case, sort to prevent any ordering issues with manual insertion
                .sorted(Comparator.comparingInt(PreferenceMigration::version))
                .collect(Collectors.toList());
    }

    public PrefsManager(PrefsLocator locator) {
        this.locator = locator;
        this.migrations = migrations();
        this.newProjectIds = new IdentityHashMap<>();
        this.staging = new IdentityHashMap<>();
    }

    /**
     * Returns the preferences node for the given {@link Project}, optionally descending into a subtree within it.
     */
    public Preferences projectPref(Project project, String relativePath) {
        Preferences node = locator.projectNode(projectId(project));
        return relativePath == null || relativePath.isEmpty() ? node : node.node(relativePath);
    }

    /**
     * Returns a node under {@code v5/app/ui}, optionally descending into a subtree.
     * Pass {@code null} or empty for the {@code ui} node itself. This is the conventional
     * home for UI-state preferences (frame geometry, split-pane positions, table columns,
     * file-chooser last-dirs) — anything not tied to a specific project or DataMap.
     */
    public Preferences uiNode(String relativePath) {
        Preferences uiRoot = locator.appNode(UI_NODE);
        return relativePath == null || relativePath.isEmpty() ? uiRoot : uiRoot.node(relativePath);
    }

    /**
     * Returns the preferences node for the given {@link DataMap}, optionally descending into a subtree within it. The
     * DataMap preferences are stored under the preferences of its project.
     */
    public Preferences dataMapPref(DataMap map, String relativePath) {
        Project project = map.getProject();
        String projectId = projectId(project);

        // until the project is saved, a renamed DataMap keeps its preferences under the saved name
        Staging projectStaging = staging.get(project);
        String name = projectStaging != null
                ? projectStaging.dataMapRenames.getOrDefault(map.getName(), map.getName())
                : map.getName();

        String projectPath = projectPath(project);
        if (projectPath != null) {
            locator.copyV5DataMapNodeIfNeeded(projectId, projectPath, name);
        }

        Preferences node = locator.dataMapNode(projectId, name);
        return relativePath == null || relativePath.isEmpty() ? node : node.node(relativePath);
    }

    /**
     * Clears the preferences of a new DataMap, that may be left from a deleted DataMap with the same name. The node
     * stays in place, empty, so that the Modeler 5.0 preferences of a DataMap with this name are not imported either.
     */
    public void clearDataMapPrefs(DataMap map) {
        Preferences node = dataMapPref(map, null);

        // a pending rename to this name was of a deleted DataMap
        Staging projectStaging = staging.get(map.getProject());
        if (projectStaging != null) {
            projectStaging.dataMapRenames.remove(map.getName());
        }

        try {
            node.clear();
            for (String child : node.childrenNames()) {
                node.node(child).removeNode();
            }
        } catch (BackingStoreException e) {
            LOGGER.warn("Failed to clear the preferences of DataMap '{}'", map.getName(), e);
        }
    }

    /**
     * Reconciles preferences after a project save.
     */
    public void commitProject(Project project) {
        if (project == null) {
            return;
        }
        reconcileProject(project);
        reconcileDataMapRenames(project);
        resetTransientState(project);
    }

    /**
     * Records a pending DataMap rename so that {@link #commitProject(Project)} can migrate
     * the DataMap's preferences subtree from the old node to the new one.
     */
    public void stageDataMapRename(Project project, DataMap map, String newName) {
        // a DataMap renamed more than once since the last save keeps the name of the saved one
        Map<String, String> renames = staging(project).dataMapRenames;
        String savedName = renames.remove(map.getName());
        renames.put(newName, savedName != null ? savedName : map.getName());
    }

    /**
     * Records a pending project move (Save As) so that the preferences of the project (including its DataMaps) are
     * carried to the new location. Must be called before the save writes updated paths.
     */
    public void stageProjectMove(Project project, File newProjectFile) {
        stageProjectMove(project);
    }

    // records the saved location of the project, unless the project was moved since the last save already
    private void stageProjectMove(Project project) {
        String oldPath = projectPath(project);
        Staging projectStaging = staging(project);
        if (oldPath != null && projectStaging.oldProjectPath == null) {
            projectStaging.oldProjectPath = oldPath;
        }
    }

    /**
     * Resets transient state of a single project: in-memory unsaved-id bookkeeping and staging records. Call on both
     * project open and project close. The state of other open projects is not affected.
     */
    public void resetTransientState(Project project) {
        if (project == null) {
            return;
        }

        newProjectIds.remove(project);
        staging.remove(project);
    }

    /**
     * Removes every child node of the repository root, wiping all Modeler
     * preferences. Also clears in-memory unsaved-id bookkeeping so subsequent
     * {@link #projectPref}/{@link #dataMapPref} lookups don't reference deleted
     * subtrees.
     *
     * <p>If {@code importLegacyPreferences} is {@code true}, the wipe includes
     * {@code app/_meta/migrationsAppliedVersion}, so {@link #runMigrations()}
     * will re-run every registered migration on next startup and import
     * preferences from earlier Cayenne versions.
     *
     * <p>If {@code false}, after the wipe the repository writes the highest
     * registered migration version under
     * {@code app/_meta/migrationsAppliedVersion}, marking all migrations as
     * already applied so legacy preferences are not re-imported on next startup.
     */
    public void resetToDefaults(boolean importLegacyPreferences) {
        Preferences root = locator.modelerRoot();
        try {
            for (String childName : root.childrenNames()) {
                root.node(childName).removeNode();
            }
            root.flush();
        } catch (BackingStoreException e) {
            LOGGER.warn("Error deleting all preferences under '{}'", root.absolutePath(), e);
        }
        newProjectIds.clear();
        staging.clear();

        if (!importLegacyPreferences && !migrations.isEmpty()) {
            int highest = migrations.getLast().version();
            Preferences meta = locator.appNode(META_NODE);
            meta.putInt(MIGRATIONS_VERSION_KEY, highest);
            try {
                meta.flush();
            } catch (BackingStoreException e) {
                LOGGER.warn("Error flushing migration version under '{}'", meta.absolutePath(), e);
            }
        }
    }

    /**
     * Idempotent. Applies any registered {@link PreferenceMigration}s whose
     * version exceeds {@code app/_meta/migrationsAppliedVersion}.
     */
    public void runMigrations() {
        Preferences meta = locator.appNode(META_NODE);
        int applied = meta.getInt(MIGRATIONS_VERSION_KEY, 0);
        int max = applied;
        for (PreferenceMigration m : migrations) {
            if (m.version() > applied) {
                try {
                    m.apply(locator);
                } catch (RuntimeException e) {
                    LOGGER.warn("Migration v{} failed: {}", m.version(), e.getMessage(), e);
                }
                if (m.version() > max) {
                    max = m.version();
                }
            }
        }
        if (max > applied) {
            meta.putInt(MIGRATIONS_VERSION_KEY, max);
        }
    }

    private void reconcileProject(Project project) {
        String currentPath = projectPath(project);
        if (currentPath == null) {
            return;
        }
        String savedId = PreferenceNodeIds.idForPath(currentPath);

        Staging projectStaging = staging.get(project);
        String oldPath = projectStaging != null ? projectStaging.oldProjectPath : null;
        String oldId = oldPath != null ? PreferenceNodeIds.idForPath(oldPath) : newProjectIds.remove(project);
        if (oldId != null && !oldId.equals(savedId)) {
            relocate(locator::projectNode, oldId, savedId);
        }
    }

    // moves the preferences of the DataMaps renamed since the last save, within the (already relocated) project node
    private void reconcileDataMapRenames(Project project) {
        Staging projectStaging = staging.get(project);
        String currentPath = projectPath(project);
        if (projectStaging == null || currentPath == null) {
            return;
        }

        String projectId = PreferenceNodeIds.idForPath(currentPath);
        projectStaging.dataMapRenames.forEach((newName, savedName) -> {
            if (!newName.equals(savedName) && project.getDataMap(newName) != null) {
                PrefsCopier.move(locator.dataMapNode(projectId, savedName), locator.dataMapNode(projectId, newName));
            }
        });
    }

    private Staging staging(Project project) {
        return staging.computeIfAbsent(project, p -> new Staging());
    }

    private static void relocate(Function<String, Preferences> nodeForId, String oldId, String newId) {
        PrefsCopier.move(nodeForId.apply(oldId), nodeForId.apply(newId));
    }

    private String projectId(Project project) {
        String path = projectPath(project);
        return path != null
                ? PreferenceNodeIds.idForPath(path)
                : newProjectIds.computeIfAbsent(project, p -> newUnsavedId());
    }

    private static String projectPath(Project project) {
        if (project == null) {
            return null;
        }

        URL url = project.getLocation();
        return url == null ? null : url.getPath();
    }

    /**
     * Pending rename / move records of a single project: the saved project location, and the saved names of the
     * renamed DataMaps, keyed by their new names.
     */
    private static class Staging {
        String oldProjectPath;
        final Map<String, String> dataMapRenames = new HashMap<>();
    }

    private static String newUnsavedId() {
        return UNSAVED_PREFIX + System.currentTimeMillis() + "-" + System.nanoTime();
    }
}
