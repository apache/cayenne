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

import com.formdev.flatlaf.FlatLightLaf;
import org.apache.cayenne.modeler.EventDispatchThreadExtension;
import org.apache.cayenne.modeler.pref.InMemoryPreferences;
import org.apache.cayenne.modeler.pref.adapters.DockPrefs;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JTabbedPane;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import java.awt.Component;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(EventDispatchThreadExtension.class)
public class DockTest {

    private static LookAndFeel originalLookAndFeel;

    private DockPrefs prefs;
    private Component mounted;
    private boolean restoring = true;
    private Dock dock;

    // the tab dragging depends on how the L&F handles the mouse, so use the one of the Modeler
    @BeforeAll
    public static void installLookAndFeel() throws UnsupportedLookAndFeelException {
        originalLookAndFeel = UIManager.getLookAndFeel();
        UIManager.setLookAndFeel(new FlatLightLaf());
    }

    @AfterAll
    public static void restoreLookAndFeel() throws UnsupportedLookAndFeelException {
        UIManager.setLookAndFeel(originalLookAndFeel);
    }

    @BeforeEach
    public void before() {
        prefs = new DockPrefs(new InMemoryPreferences());
        dock = createDock();
    }

    private Dock createDock() {
        Dock dock = new Dock(prefs, c -> mounted = c);
        for (String id : List.of("problems", "log", "a tool with a long title")) {
            dock.register(id, () -> new TestTool(id), () -> restoring);
        }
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

    @Test
    public void restoreNothingToShow() {
        dock.show("log");

        restoring = false;
        mounted = null;
        Dock restored = createDock();
        restored.restore();

        assertNull(mounted);
        assertNull(restored.getOpen("log"));
    }

    @Test
    public void toolLifecycle() {
        assertNull(dock.getOpen("log"));

        TestTool log = (TestTool) dock.show("log");
        assertSame(log, dock.show("log"));
        assertSame(log, dock.getOpen("log"));
        assertFalse(log.closed);

        dock.close("log");
        assertTrue(log.closed);
        assertNull(dock.getOpen("log"));

        // not known to be open, so ignored
        dock.titleChanged("log");

        TestTool reopened = (TestTool) dock.show("log");
        assertNotSame(log, reopened);

        // hidden with the project, but not forgotten
        dock.hideAll();
        assertTrue(reopened.closed);
        assertNull(dock.getOpen("log"));
        assertEquals(List.of("log"), prefs.getOpen());
    }

    @Test
    public void move() {
        String wide = "a tool with a long title";
        dock.show("log");
        dock.show("problems");
        dock.show(wide);

        // the selected tool
        dock.move(wide, 0);
        assertEquals(List.of(wide, "log", "problems"), prefs.getOpen());
        assertEquals(wide, prefs.getSelected());
        assertTrue(dock.isToolVisible(wide));

        // not the selected tool, moved over the selected one
        dock.move("problems", 0);
        assertEquals(List.of("problems", wide, "log"), prefs.getOpen());
        assertEquals(wide, prefs.getSelected());

        dock.move("problems", 2);
        assertEquals(List.of(wide, "log", "problems"), prefs.getOpen());
        assertEquals(wide, prefs.getSelected());

        // the order is restored
        createDock().restore();
        assertEquals(List.of(wide, "log", "problems"), prefs.getOpen());
        assertEquals(wide, prefs.getSelected());
    }

    @Test
    public void moveNotOpen() {
        dock.show("log");
        dock.move("problems", 0);
        assertEquals(List.of("log"), prefs.getOpen());
    }

    @Test
    public void drag() {
        String wide = "a tool with a long title";
        dock.show("log");
        dock.show(wide);
        dock.show("problems");

        JTabbedPane tabs = layOutTabs();
        int y = tabs.getBoundsAt(0).y + 5;

        // over a wider tab: not swapped until the mouse ends up over the dragged tab
        int x = tabs.getBoundsAt(0).x + 5;
        mouse(tabs, MouseEvent.MOUSE_PRESSED, x, y);
        assertEquals("log", prefs.getSelected());

        Rectangle wideBounds = tabs.getBoundsAt(1);
        mouse(tabs, MouseEvent.MOUSE_DRAGGED, wideBounds.x + 2, y);
        assertEquals(List.of("log", wide, "problems"), prefs.getOpen());

        x = wideBounds.x + wideBounds.width - 2;
        mouse(tabs, MouseEvent.MOUSE_DRAGGED, x, y);
        assertEquals(List.of(wide, "log", "problems"), prefs.getOpen());

        // the same position: stays
        mouse(tabs, MouseEvent.MOUSE_DRAGGED, x, y);
        assertEquals(List.of(wide, "log", "problems"), prefs.getOpen());

        // past the last tab
        mouse(tabs, MouseEvent.MOUSE_DRAGGED, 990, y);
        assertEquals(List.of(wide, "problems", "log"), prefs.getOpen());

        // past the first tab, over two tabs at once
        mouse(tabs, MouseEvent.MOUSE_DRAGGED, -10, y);
        assertEquals(List.of("log", wide, "problems"), prefs.getOpen());
        assertEquals("log", prefs.getSelected());

        // released
        mouse(tabs, MouseEvent.MOUSE_RELEASED, -10, y);
        mouse(tabs, MouseEvent.MOUSE_DRAGGED, 990, y);
        assertEquals(List.of("log", wide, "problems"), prefs.getOpen());
    }

    @Test
    public void dragCloseButton() {
        dock.show("problems");
        dock.show("log");

        JTabbedPane tabs = layOutTabs();
        Rectangle first = tabs.getBoundsAt(0);

        mouse(tabs, MouseEvent.MOUSE_PRESSED, first.x + first.width - 10, first.y + 5);
        mouse(tabs, MouseEvent.MOUSE_DRAGGED, 990, first.y + 5);
        assertEquals(List.of("problems", "log"), prefs.getOpen());

        // still closes the tab when released over the button
        mouse(tabs, MouseEvent.MOUSE_DRAGGED, first.x + first.width - 10, first.y + 5);
        mouse(tabs, MouseEvent.MOUSE_RELEASED, first.x + first.width - 10, first.y + 5);
        assertEquals(List.of("log"), prefs.getOpen());
    }

    @Test
    public void dragFloatingTab() {
        dock.show("problems");
        dock.show("log");

        JRootPane root = new JRootPane();
        root.getContentPane().add(dock);
        JTabbedPane tabs = layOutTabs();
        Rectangle first = tabs.getBoundsAt(0);
        JLayeredPane layers = root.getLayeredPane();

        mouse(tabs, MouseEvent.MOUSE_PRESSED, first.x + 5, first.y + 5);
        mouse(tabs, MouseEvent.MOUSE_DRAGGED, first.x + 6, first.y + 5);
        assertEquals(0, layers.getComponentCountInLayer(JLayeredPane.DRAG_LAYER));

        mouse(tabs, MouseEvent.MOUSE_DRAGGED, first.x + 25, first.y + 5);
        assertEquals(1, layers.getComponentCountInLayer(JLayeredPane.DRAG_LAYER));
        JLabel floating = (JLabel) layers.getComponentsInLayer(JLayeredPane.DRAG_LAYER)[0];
        assertEquals("problems", floating.getText());
        assertEquals(new Rectangle(first.x + 20, first.y, first.width, first.height), floating.getBounds());

        mouse(tabs, MouseEvent.MOUSE_RELEASED, first.x + 25, first.y + 5);
        assertEquals(0, layers.getComponentCountInLayer(JLayeredPane.DRAG_LAYER));

        // the dock is closed during the drag
        mouse(tabs, MouseEvent.MOUSE_PRESSED, first.x + 5, first.y + 5);
        mouse(tabs, MouseEvent.MOUSE_DRAGGED, first.x + 25, first.y + 5);
        assertEquals(1, layers.getComponentCountInLayer(JLayeredPane.DRAG_LAYER));
        dock.hideAll();
        assertEquals(0, layers.getComponentCountInLayer(JLayeredPane.DRAG_LAYER));
    }

    private JTabbedPane layOutTabs() {
        JTabbedPane tabs = (JTabbedPane) dock.getComponent(0);
        dock.setSize(1000, 200);
        dock.doLayout();
        tabs.doLayout();
        return tabs;
    }

    private static void mouse(Component c, int type, int x, int y) {
        c.dispatchEvent(new MouseEvent(c, type, 0, InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1));
    }

    private static class TestTool implements DockTool {

        private final String id;
        private final JPanel component;
        private boolean closed;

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

        @Override
        public void closed() {
            closed = true;
        }
    }
}
