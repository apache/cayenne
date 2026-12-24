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

import org.apache.cayenne.modeler.pref.InMemoryPreferences;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RecentProjectsPrefsTest {

    @TempDir
    File dir;

    private RecentProjectsPrefs prefs;
    private File present;
    private File missing;

    @BeforeEach
    public void createPrefs() throws IOException {
        this.prefs = new RecentProjectsPrefs(new InMemoryPreferences());
        this.present = new File(dir, "present.xml");
        this.missing = new File(dir, "missing.xml");
        assertTrue(present.createNewFile());
    }

    @Test
    public void missingFiles() {
        prefs.addFile(present);
        prefs.addFile(missing);

        assertEquals(List.of(missing, present), prefs.getAllFiles());
        assertEquals(List.of(present), prefs.getFiles());
    }

    @Test
    public void addFile_KeepsMissing() {
        prefs.addFile(missing);
        prefs.addFile(present);

        assertEquals(List.of(present, missing), prefs.getAllFiles());
    }

    @Test
    public void addFile_Limit() {
        for (int i = 0; i < RecentProjectsPrefs.MAX_SIZE + 3; i++) {
            prefs.addFile(new File(dir, i + ".xml"));
        }

        List<File> files = prefs.getAllFiles();
        assertEquals(RecentProjectsPrefs.MAX_SIZE, files.size());
        assertEquals(new File(dir, (RecentProjectsPrefs.MAX_SIZE + 2) + ".xml"), files.getFirst());
    }

    @Test
    public void removeFile_Missing() {
        prefs.addFile(missing);
        prefs.addFile(present);
        prefs.removeFile(missing);

        assertEquals(List.of(present), prefs.getAllFiles());
    }
}
