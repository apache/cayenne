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

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.prefs.BackingStoreException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class PrefsManagerTest {

    private PrefsManager prefsManager;

    @BeforeEach
    public void createPrefsManager() {
        prefsManager = new PrefsManager(new PrefsLocator(new InMemoryPreferences()));
    }

    @Test
    public void unsavedProjectPref_StableUntilReset() {
        Project p = new Project();
        prefsManager.projectPref(p, null).put("k", "v");

        assertEquals("v", prefsManager.projectPref(p, null).get("k", null));

        prefsManager.resetTransientState(p);
        assertNull(prefsManager.projectPref(p, null).get("k", null));
    }

    @Test
    public void resetTransientState_DoesNotAffectOtherUnsavedProjects() {
        Project p1 = new Project();
        DataMap m1 = dataMap(p1, "m1");

        Project p2 = new Project();
        DataMap m2 = dataMap(p2, "m2");

        prefsManager.projectPref(p1, null).put("k", "p1");
        prefsManager.dataMapPref(m1, null).put("k", "m1");
        prefsManager.projectPref(p2, null).put("k", "p2");
        prefsManager.dataMapPref(m2, null).put("k", "m2");

        prefsManager.resetTransientState(p1);

        assertNull(prefsManager.projectPref(p1, null).get("k", null));
        assertNull(prefsManager.dataMapPref(m1, null).get("k", null));
        assertEquals("p2", prefsManager.projectPref(p2, null).get("k", null));
        assertEquals("m2", prefsManager.dataMapPref(m2, null).get("k", null));
    }

    @Test
    public void resetTransientState_DoesNotAffectOtherProjectStaging() throws MalformedURLException {
        File dir1 = new File("/tmp/prefs-manager-test/p1");
        File dir2 = new File("/tmp/prefs-manager-test/p2");
        File dir2Moved = new File("/tmp/prefs-manager-test/p2-moved");

        Project p1 = savedProject(dir1);
        Project p2 = savedProject(dir2);

        prefsManager.projectPref(p2, null).put("k", "p2");
        String oldId = prefsManager.projectPref(p2, null).absolutePath();

        // "Save As" of p2 is staged, then another project is closed before p2 is committed
        prefsManager.stageProjectMove(p2, dir2Moved);
        prefsManager.resetTransientState(p1);

        p2.setLocation(new File(dir2Moved, "cayenne-project.xml").toURI().toURL());
        prefsManager.commitProject(p2);

        assertNotEquals(oldId, prefsManager.projectPref(p2, null).absolutePath());
        assertEquals("p2", prefsManager.projectPref(p2, null).get("k", null));
    }

    @Test
    public void dataMapPrefsFollowProjectMove() throws MalformedURLException {
        Project p = savedProject(new File("/tmp/prefs-manager-test/p"));
        DataMap m = dataMap(p, "m");
        prefsManager.dataMapPref(m, null).put("k", "m");

        prefsManager.stageProjectMove(p, new File("/tmp/prefs-manager-test/p-moved"));
        p.setLocation(projectFile(new File("/tmp/prefs-manager-test/p-moved")));
        prefsManager.commitProject(p);

        assertEquals("m", prefsManager.dataMapPref(m, null).get("k", null));
    }

    @Test
    public void dataMapPrefsFollowRename() throws MalformedURLException {
        Project p = savedProject(new File("/tmp/prefs-manager-test/p"));
        DataMap m = dataMap(p, "m");
        prefsManager.dataMapPref(m, null).put("k", "m");

        // renamed twice before the save
        prefsManager.stageDataMapRename(p, m, "m1");
        m.setName("m1");
        prefsManager.stageDataMapRename(p, m, "m2");
        m.setName("m2");
        prefsManager.commitProject(p);

        assertEquals("m", prefsManager.dataMapPref(m, null).get("k", null));
    }

    @Test
    public void dataMapPrefsOfRenamedDataMapBeforeSave() throws MalformedURLException {
        Project p = savedProject(new File("/tmp/prefs-manager-test/p"));
        DataMap m = dataMap(p, "m");
        prefsManager.dataMapPref(m, null).put("k", "m");

        prefsManager.stageDataMapRename(p, m, "m1");
        m.setName("m1");

        assertEquals("m", prefsManager.dataMapPref(m, null).get("k", null));
    }

    @Test
    public void dataMapPrefsOfRenamedDataMapOfUnsavedProject() throws MalformedURLException {
        Project p = new Project();
        DataMap m = dataMap(p, "m");
        prefsManager.dataMapPref(m, null).put("k", "m");

        prefsManager.stageDataMapRename(p, m, "m1");
        m.setName("m1");
        p.setLocation(projectFile(new File("/tmp/prefs-manager-test/new")));
        prefsManager.commitProject(p);

        assertEquals("m", prefsManager.dataMapPref(m, null).get("k", null));
    }

    @Test
    public void clearDataMapPrefs() throws MalformedURLException, BackingStoreException {
        Project p = savedProject(new File("/tmp/prefs-manager-test/p"));
        DataMap deleted = dataMap(p, "m");
        prefsManager.dataMapPref(deleted, null).put("k", "m");
        prefsManager.dataMapPref(deleted, "child").put("k", "m");

        DataMap m = dataMap(p, "m");
        prefsManager.clearDataMapPrefs(m);

        assertNull(prefsManager.dataMapPref(m, null).get("k", null));
        assertEquals(0, prefsManager.dataMapPref(m, null).childrenNames().length);
    }

    @Test
    public void clearDataMapPrefsAfterRename() throws MalformedURLException {
        Project p = savedProject(new File("/tmp/prefs-manager-test/p"));
        DataMap deleted = dataMap(p, "m");
        prefsManager.dataMapPref(deleted, null).put("k", "m");

        // renamed and deleted before the save, and a new DataMap given its name
        prefsManager.stageDataMapRename(p, deleted, "m1");
        deleted.setName("m1");
        p.getDataMaps().remove(deleted);

        DataMap m = dataMap(p, "m1");
        prefsManager.clearDataMapPrefs(m);
        assertNull(prefsManager.dataMapPref(m, null).get("k", null));

        prefsManager.commitProject(p);
        assertNull(prefsManager.dataMapPref(m, null).get("k", null));
    }

    @Test
    public void dataMapPrefsUnderProjectPrefs() throws MalformedURLException {
        Project p = savedProject(new File("/tmp/prefs-manager-test/p"));
        DataMap m = dataMap(p, "m");

        assertEquals(prefsManager.projectPref(p, "dataMaps/" + PreferenceNodeIds.idForName("m")).absolutePath(),
                prefsManager.dataMapPref(m, null).absolutePath());
    }

    @Test
    public void dataMapPrefsOfUnsavedProjectKeptOnSave() throws MalformedURLException {
        Project p = new Project();
        DataMap m = dataMap(p, "m");
        prefsManager.dataMapPref(m, null).put("k", "m");

        p.setLocation(projectFile(new File("/tmp/prefs-manager-test/new")));
        prefsManager.commitProject(p);

        assertEquals("m", prefsManager.dataMapPref(m, null).get("k", null));
    }

    @Test
    public void dataMapPrefsOfProjectsInOneDirectory() throws MalformedURLException {
        File dir = new File("/tmp/prefs-manager-test/shared");
        Project p1 = savedProject(dir);
        Project p2 = new Project();
        p2.setLocation(new File(dir, "cayenne-other.xml").toURI().toURL());

        prefsManager.dataMapPref(dataMap(p1, "m"), null).put("k", "p1");
        prefsManager.dataMapPref(dataMap(p2, "m"), null).put("k", "p2");

        assertEquals("p1", prefsManager.dataMapPref(p1.getDataMap("m"), null).get("k", null));
        assertEquals("p2", prefsManager.dataMapPref(p2.getDataMap("m"), null).get("k", null));
    }

    private static DataMap dataMap(Project project, String name) {
        DataMap map = new DataMap(name);
        map.setProject(project);
        project.getDataMaps().add(map);
        return map;
    }

    private static URL projectFile(File dir) throws MalformedURLException {
        return new File(dir, "cayenne-project.xml").toURI().toURL();
    }

    private static Project savedProject(File dir) throws MalformedURLException {
        Project p = new Project();
        p.setLocation(new File(dir, "cayenne-project.xml").toURI().toURL());
        return p;
    }
}
