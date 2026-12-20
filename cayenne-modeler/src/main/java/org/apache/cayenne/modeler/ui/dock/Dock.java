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
import org.apache.cayenne.modeler.pref.adapters.DockPrefs;
import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The bottom dock of the main frame. Shows the open {@link DockTool}s as tabs, one at a time. The dock is mounted in
 * the frame only while it has open tools. The open tools and the selected tool are saved in the preferences. They are
 * restored when a project opens, and closed, but not forgotten, when it closes.
 */
public class Dock extends JPanel {

    private final DockPrefs prefs;
    private final Consumer<Component> mount;
    private final JTabbedPane tabs;
    private final JPanel header;
    private final JPanel toolbarSlot;
    private final JButton closeAllButton;
    private final Map<String, DockTool> tools;

    // the last focused component outside the dock, where Esc returns the focus
    private Component editorFocus;

    // set while the tools are closed without saving that in the preferences
    private boolean keepPrefs;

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
        this.tools = new LinkedHashMap<>();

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
     * Makes the tool known to the dock. The tool is not opened.
     */
    public void register(DockTool tool) {
        tools.put(tool.id(), tool);
    }

    /**
     * Opens the tools saved in the preferences. Called when a project opens.
     */
    public void restore() {
        for (String id : prefs.getOpen()) {
            DockTool tool = tools.get(id);
            if (tool != null && indexOf(id) < 0) {
                tabs.addTab(tool.title(), tool.icon(), tool.component());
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
    public void show(String id) {
        DockTool tool = tool(id);
        if (indexOf(id) < 0) {
            tabs.addTab(tool.title(), tool.icon(), tool.component());
        }

        tabs.setSelectedIndex(indexOf(id));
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
        }
    }

    /**
     * Removes all tool tabs, so the dock disappears.
     */
    public void closeAll() {
        if (tabs.getTabCount() > 0) {
            tabs.removeAll();
            sync();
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
     * Updates the tool tab from {@link DockTool#title()} and {@link DockTool#icon()}.
     */
    public void titleChanged(String id) {
        DockTool tool = tool(id);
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

    private DockTool tool(String id) {
        DockTool tool = tools.get(id);
        if (tool == null) {
            throw new IllegalArgumentException("Unknown dock tool: " + id);
        }
        return tool;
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
}
