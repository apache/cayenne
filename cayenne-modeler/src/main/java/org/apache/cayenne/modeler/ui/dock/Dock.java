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

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;
import org.apache.cayenne.modeler.pref.adapters.DockPrefs;
import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JTabbedPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.dnd.DragSource;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The bottom dock of the main frame. Shows the open {@link DockTool}s as tabs, one at a time. The dock is mounted in
 * the frame only while it has open tools. The tabs can be reordered by dragging. The open tools, their order and the
 * selected tool are saved in the preferences. They are restored when a project opens, and closed, but not forgotten,
 * when it closes. A tool exists only while it is open.
 */
public class Dock extends JPanel {

    private final DockPrefs prefs;
    private final Consumer<Component> mount;
    private final JTabbedPane tabs;
    private final JPanel header;
    private final JPanel toolbarSlot;
    private final JButton closeAllButton;
    private final Map<String, Registration> registrations;

    // the open tools
    private final Map<String, DockTool> tools;
    private final TabDragHandler dragHandler;

    // the last focused component outside the dock, where Esc returns the focus
    private Component editorFocus;

    // set while the tools are closed without saving that in the preferences
    private boolean keepPrefs;

    // set while the tabs are being rearranged and their state is inconsistent
    private boolean moving;

    /**
     * @param mount called with the dock to place it in the frame, and with null to remove it
     */
    public Dock(DockPrefs prefs, Consumer<Component> mount) {
        this.prefs = prefs;
        this.mount = mount;
        this.tabs = new JTabbedPane(JTabbedPane.TOP, JTabbedPane.SCROLL_TAB_LAYOUT);
        this.header = new JPanel();
        this.toolbarSlot = new JPanel(new BorderLayout());
        this.closeAllButton = GlyphButtons.glyph("\u2212", 22);
        this.registrations = new HashMap<>();
        this.tools = new HashMap<>();
        this.dragHandler = new TabDragHandler();

        initLayout();
        initBindings();
    }

    private void initLayout() {
        setLayout(new BorderLayout());

        // the header fills the tab strip after the tabs. The actions of the selected tool are aligned right, so that
        // they stay in place regardless of the number and the titles of the tabs, followed by the dock's own button
        toolbarSlot.setOpaque(false);
        closeAllButton.setToolTipText("Close all tools");

        JPanel east = new JPanel();
        east.setOpaque(false);
        east.setLayout(new BoxLayout(east, BoxLayout.X_AXIS));
        east.add(toolbarSlot);
        east.add(Box.createHorizontalStrut(8));
        east.add(closeAllButton);

        header.setOpaque(false);
        header.setLayout(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 4));
        header.add(east, BorderLayout.EAST);

        tabs.putClientProperty(FlatClientProperties.TABBED_PANE_TAB_HEIGHT, 28);
        tabs.putClientProperty(FlatClientProperties.TABBED_PANE_TAB_CLOSABLE, true);
        tabs.putClientProperty(FlatClientProperties.TABBED_PANE_TRAILING_COMPONENT, header);
        add(tabs, BorderLayout.CENTER);
    }

    private void initBindings() {
        tabs.putClientProperty(
                FlatClientProperties.TABBED_PANE_TAB_CLOSE_CALLBACK,
                (BiConsumer<JTabbedPane, Integer>) (pane, i) -> close(idAt(i)));
        tabs.addChangeListener(e -> sync());

        tabs.addMouseListener(dragHandler);
        tabs.addMouseMotionListener(dragHandler);

        closeAllButton.addActionListener(e -> {
            closeAll();
            focusEditor();
        });

        getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "focusEditor");
        getActionMap().put("focusEditor", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                focusEditor();
            }
        });

        KeyboardFocusManager.getCurrentKeyboardFocusManager().addPropertyChangeListener("permanentFocusOwner", e -> {
            if (e.getNewValue() instanceof Component c && !SwingUtilities.isDescendingFrom(c, this)) {
                editorFocus = c;
            }
        });
    }

    /**
     * Makes a tool known to the dock. The tool is not created until it is opened.
     *
     * @param factory   creates the tool each time it is opened
     * @param restoring checked when a project opens, tells whether to open the tool if it was open the last time
     */
    public void register(String id, Supplier<DockTool> factory, BooleanSupplier restoring) {
        registrations.put(id, new Registration(factory, restoring));
    }

    /**
     * Opens the tools saved in the preferences, except for those that have nothing to show. Called when a project
     * opens.
     */
    public void restore() {
        for (String id : prefs.getOpen()) {
            Registration registration = registrations.get(id);
            if (registration != null && registration.restoring().getAsBoolean()) {
                open(id);
            }
        }

        String selected = prefs.getSelected();
        if (selected != null && indexOf(selected) >= 0) {
            tabs.setSelectedIndex(indexOf(selected));
        }

        sync();
    }

    /**
     * Opens the tool if needed and selects it.
     */
    public DockTool show(String id) {
        DockTool tool = open(id);
        tabs.setSelectedIndex(indexOf(id));
        sync();
        return tool;
    }

    private DockTool open(String id) {
        DockTool open = tools.get(id);
        if (open != null) {
            return open;
        }

        Registration registration = registrations.get(id);
        if (registration == null) {
            throw new IllegalArgumentException("Unknown dock tool: " + id);
        }

        DockTool tool = registration.factory().get();
        tools.put(id, tool);
        insertTab(tool, tabs.getTabCount());
        return tool;
    }

    /**
     * Returns the tool, or null if it is not open.
     */
    public DockTool getOpen(String id) {
        return tools.get(id);
    }

    /**
     * Moves the tab of an open tool to the given position. The selected tool does not change.
     */
    public void move(String id, int index) {
        int from = indexOf(id);
        if (from < 0 || from == index) {
            return;
        }

        Component selected = tabs.getSelectedComponent();

        moving = true;
        try {
            // move the tabs around the tool instead of the tool itself. The dragged tool is the selected one, so it
            // stays in place and doesn't lose the focus
            int step = from < index ? 1 : -1;
            for (int i = from; i != index; i += step) {
                DockTool neighbor = tools.get(idAt(i + step));
                tabs.removeTabAt(i + step);
                insertTab(neighbor, i);
            }
            tabs.setSelectedComponent(selected);
        } finally {
            moving = false;
        }

        sync();
    }

    /**
     * Closes the tool if it is the selected tab, otherwise shows it.
     */
    public void toggle(String id) {
        if (isToolVisible(id)) {
            close(id);
        } else {
            show(id);
        }
    }

    /**
     * Removes the tool tab. The dock disappears when the last tool is closed.
     */
    public void close(String id) {
        int i = indexOf(id);
        if (i >= 0) {
            tabs.removeTabAt(i);
            sync();
            tools.remove(id).closed();
        }
    }

    /**
     * Removes all tool tabs, so the dock disappears.
     */
    public void closeAll() {
        if (tabs.getTabCount() > 0) {
            tabs.removeAll();
            sync();

            List<DockTool> closed = new ArrayList<>(tools.values());
            tools.clear();
            closed.forEach(DockTool::closed);
        }
    }

    /**
     * Closes all tools, keeping them in the preferences, so that {@link #restore()} opens them again. Called when the
     * project closes.
     */
    public void hideAll() {
        keepPrefs = true;
        try {
            closeAll();
        } finally {
            keepPrefs = false;
        }
    }

    /**
     * Updates the tool tab from {@link DockTool#title()} and {@link DockTool#icon()}, if the tool is open.
     */
    public void titleChanged(String id) {
        DockTool tool = tools.get(id);
        int i = indexOf(id);
        if (i >= 0) {
            tabs.setTitleAt(i, tool.title());
            tabs.setIconAt(i, tool.icon());
        }
    }

    /**
     * Adds a listener notified after any change of the open tools or the selected tool.
     */
    public void addChangeListener(ChangeListener listener) {
        listenerList.add(ChangeListener.class, listener);
    }

    /**
     * Returns whether the tool is the selected tab.
     */
    public boolean isToolVisible(String id) {
        int i = indexOf(id);
        return i >= 0 && tabs.getSelectedIndex() == i;
    }

    private void focusEditor() {
        if (editorFocus != null && editorFocus.isShowing()) {
            editorFocus.requestFocusInWindow();
        }
    }

    // applies the state to the frame and the header, saves it and notifies the listeners
    private void sync() {
        if (moving) {
            return;
        }

        // the tools may be closed in the middle of a drag, and a removed dock would not get the mouse release
        if (tabs.getTabCount() == 0) {
            dragHandler.stop();
        }

        mount.accept(tabs.getTabCount() > 0 ? this : null);

        int selected = tabs.getSelectedIndex();
        JComponent toolbar = selected >= 0 ? tools.get(idAt(selected)).toolbar() : null;
        if (toolbarSlot.getComponentCount() == 0 || toolbarSlot.getComponent(0) != toolbar) {
            toolbarSlot.removeAll();
            if (toolbar != null) {
                toolbarSlot.add(toolbar, BorderLayout.CENTER);
            }
            header.revalidate();
            header.repaint();
        }

        List<String> open = new ArrayList<>(tabs.getTabCount());
        for (int i = 0; i < tabs.getTabCount(); i++) {
            open.add(idAt(i));
        }

        if (!keepPrefs) {
            prefs.setOpen(open);
            prefs.setSelected(tabs.getSelectedIndex() >= 0 ? idAt(tabs.getSelectedIndex()) : null);
        }

        ChangeEvent event = new ChangeEvent(this);
        for (ChangeListener l : listenerList.getListeners(ChangeListener.class)) {
            l.stateChanged(event);
        }
    }

    private void insertTab(DockTool tool, int index) {
        tabs.insertTab(tool.title(), tool.icon(), tool.component(), null, index);
    }

    private int indexOf(String id) {
        DockTool tool = tools.get(id);
        return tool != null ? tabs.indexOfComponent(tool.component()) : -1;
    }

    private String idAt(int index) {
        Component c = tabs.getComponentAt(index);
        for (DockTool tool : tools.values()) {
            if (tool.component() == c) {
                return tool.id();
            }
        }
        throw new IllegalStateException("No dock tool at tab " + index);
    }

    private record Registration(Supplier<DockTool> factory, BooleanSupplier restoring) {
    }

    // reorders the tabs while one of them is being dragged
    private class TabDragHandler extends MouseAdapter {

        private String pressedId;
        private int pressedX;

        // the mouse position within the pressed tab
        private int offsetX;

        // the copy of the dragged tab that follows the mouse, present only during the drag
        private JLabel floatingTab;

        @Override
        public void mousePressed(MouseEvent e) {
            stop();

            int i = SwingUtilities.isLeftMouseButton(e) ? tabs.indexAtLocation(e.getX(), e.getY()) : -1;
            if (i >= 0) {
                Rectangle bounds = tabs.getBoundsAt(i);
                if (!isCloseButton(bounds, e.getX())) {
                    pressedId = idAt(i);
                    pressedX = e.getX();
                    offsetX = e.getX() - bounds.x;
                }
            }
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            stop();
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            if (pressedId == null) {
                return;
            }

            // the tool may get closed in the middle of the drag
            int from = indexOf(pressedId);
            if (from < 0) {
                stop();
                return;
            }

            if (floatingTab == null) {
                if (Math.abs(e.getX() - pressedX) < DragSource.getDragThreshold()) {
                    return;
                }
                floatingTab = createFloatingTab(from);
            }

            move(pressedId, dropIndex(from, e.getX()));
            moveFloatingTab(e.getX());
        }

        void stop() {
            pressedId = null;

            if (floatingTab != null) {
                Container parent = floatingTab.getParent();
                if (parent != null) {
                    parent.remove(floatingTab);
                    parent.repaint();
                }
                floatingTab = null;
            }
        }

        private JLabel createFloatingTab(int index) {
            JLabel label = new JLabel(tabs.getTitleAt(index), tabs.getIconAt(index), JLabel.LEADING);
            label.setFont(tabs.getFont());
            label.setOpaque(true);
            label.setBackground(tabs.getBackground());
            label.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(UIManager.getColor("Component.borderColor")),
                    BorderFactory.createEmptyBorder(0, UIScale.scale(11), 0, 0)));
            label.setSize(tabs.getBoundsAt(index).getSize());

            JRootPane root = SwingUtilities.getRootPane(tabs);
            if (root != null) {
                root.getLayeredPane().add(label, JLayeredPane.DRAG_LAYER);
            }
            return label;
        }

        // slides the floating tab along the tab strip
        private void moveFloatingTab(int mouseX) {
            if (floatingTab.getParent() != null) {
                int x = Math.max(0, Math.min(mouseX - offsetX, tabs.getWidth() - floatingTab.getWidth()));
                Point location = new Point(x, tabs.getBoundsAt(indexOf(pressedId)).y);
                floatingTab.setLocation(SwingUtilities.convertPoint(tabs, location, floatingTab.getParent()));
            }
        }

        // a neighbor is passed when the mouse is over it, and would be over the dragged tab after they are swapped.
        // Otherwise, tabs of different widths would be swapped back and forth on every mouse move
        private int dropIndex(int from, int x) {
            int width = tabs.getBoundsAt(from).width;

            int to = from;
            while (to + 1 < tabs.getTabCount()) {
                Rectangle next = tabs.getBoundsAt(to + 1);
                if (x < Math.max(next.x, next.x + next.width - width)) {
                    break;
                }
                to++;
            }

            while (to > 0 && to <= from) {
                Rectangle previous = tabs.getBoundsAt(to - 1);
                if (x >= previous.x + Math.min(previous.width, width)) {
                    break;
                }
                to--;
            }

            return to;
        }

        // FlatLaf paints the close button within the tab and gives no access to its bounds, so approximate it with the
        // width of the icon and the right tab inset
        private boolean isCloseButton(Rectangle tab, int x) {
            return x >= tab.x + tab.width - UIScale.scale(28);
        }
    }
}
