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
package org.apache.cayenne.modeler.ui.dock;

import org.apache.cayenne.modeler.pref.InMemoryPreferences;
import org.apache.cayenne.modeler.pref.adapters.DockPrefs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DockTest {

    private DockPrefs prefs;
    private Component mounted;
    private Dock dock;

    @BeforeEach
    public void before() {
        prefs = new DockPrefs(new InMemoryPreferences());
        dock = createDock();
    }

    private Dock createDock() {
        Dock dock = new Dock(prefs, c -> mounted = c);
        dock.register(new TestTool("problems"));
        dock.register(new TestTool("log"));
        return dock;
    }

    @Test
    public void show() {
        dock.show("log");

        assertSame(dock, mounted);
        assertTrue(dock.isToolVisible("log"));
        assertEquals(List.of("log"), prefs.getOpen());
        assertEquals("log", prefs.getSelected());

        dock.show("problems");
        assertTrue(dock.isToolVisible("problems"));
        assertFalse(dock.isToolVisible("log"));
        assertEquals(List.of("log", "problems"), prefs.getOpen());
        assertEquals("problems", prefs.getSelected());
    }

    @Test
    public void toggle() {
        dock.toggle("log");
        assertTrue(dock.isToolVisible("log"));

        dock.toggle("problems");
        assertTrue(dock.isToolVisible("problems"));
        assertFalse(dock.isToolVisible("log"));

        // not the selected tab: selects it
        dock.toggle("log");
        assertTrue(dock.isToolVisible("log"));
        assertEquals(List.of("log", "problems"), prefs.getOpen());

        // the selected tab: closes it
        dock.toggle("log");
        assertSame(dock, mounted);
        assertTrue(dock.isToolVisible("problems"));
        assertEquals(List.of("problems"), prefs.getOpen());

        dock.toggle("problems");
        assertNull(mounted);
        assertEquals(List.of(), prefs.getOpen());
    }

    @Test
    public void closeAll() {
        dock.show("log");
        dock.show("problems");

        dock.closeAll();
        assertNull(mounted);
        assertFalse(dock.isToolVisible("log"));
        assertFalse(dock.isToolVisible("problems"));
        assertEquals(List.of(), prefs.getOpen());
        assertNull(prefs.getSelected());

        // the tools can be opened again
        dock.show("log");
        assertSame(dock, mounted);
        assertTrue(dock.isToolVisible("log"));
    }

    @Test
    public void close() {
        dock.show("log");
        dock.show("problems");

        dock.close("problems");
        assertSame(dock, mounted);
        assertTrue(dock.isToolVisible("log"));
        assertEquals(List.of("log"), prefs.getOpen());

        dock.close("log");
        assertNull(mounted);
        assertEquals(List.of(), prefs.getOpen());
        assertNull(prefs.getSelected());
    }

    @Test
    public void changeListener() {
        List<Boolean> logVisible = new ArrayList<>();
        dock.addChangeListener(e -> logVisible.add(dock.isToolVisible("log")));

        dock.toggle("log");
        assertEquals(Boolean.TRUE, logVisible.getLast());

        dock.toggle("log");
        assertEquals(Boolean.FALSE, logVisible.getLast());
    }

    @Test
    public void restore() {
        dock.show("problems");
        dock.show("log");
        dock.show("problems");

        mounted = null;
        Dock restored = createDock();
        restored.restore();

        assertSame(restored, mounted);
        assertTrue(restored.isToolVisible("problems"));
        assertEquals(List.of("problems", "log"), prefs.getOpen());
        assertEquals("problems", prefs.getSelected());
    }

    @Test
    public void restoreUnknownTool() {
        prefs.setOpen(List.of("find", "log"));
        prefs.setSelected("find");

        dock.restore();

        assertSame(dock, mounted);
        assertTrue(dock.isToolVisible("log"));
        assertEquals(List.of("log"), prefs.getOpen());
    }

    private static class TestTool implements DockTool {

        private final String id;
        private final JPanel component;

        TestTool(String id) {
            this.id = id;
            this.component = new JPanel();
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public String title() {
            return id;
        }

        @Override
        public JComponent component() {
            return component;
        }
    }
}
