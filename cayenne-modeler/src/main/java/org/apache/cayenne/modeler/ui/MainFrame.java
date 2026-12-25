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

package org.apache.cayenne.modeler.ui;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.mcp.McpHandshakeWriter;
import org.apache.cayenne.modeler.pref.adapters.RecentProjectsPrefs;
import org.apache.cayenne.modeler.service.action.GlobalActions;
import org.apache.cayenne.modeler.service.os.OperatingSystem;
import org.apache.cayenne.modeler.toolkit.AppFrame;
import org.apache.cayenne.modeler.toolkit.border.TopBorder;
import org.apache.cayenne.modeler.pref.adapters.ComponentGeometryPrefs;
import org.apache.cayenne.modeler.pref.adapters.DockPrefs;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.pref.adapters.SplitPanePrefs;
import org.apache.cayenne.modeler.ui.action.ExitAction;
import org.apache.cayenne.modeler.ui.action.OpenProjectAction;
import org.apache.cayenne.modeler.ui.action.RevertAction;
import org.apache.cayenne.modeler.ui.action.SaveAction;
import org.apache.cayenne.modeler.ui.action.SaveAsAction;
import org.apache.cayenne.modeler.ui.action.ValidateAction;
import org.apache.cayenne.modeler.ui.dock.Dock;
import org.apache.cayenne.modeler.ui.logconsole.LogConsole;
import org.apache.cayenne.modeler.ui.project.validator.ProblemsPanel;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.ui.project.ProjectView;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.changes.DbImportChangesPanel;
import org.apache.cayenne.modeler.ui.welcome.WelcomeScreen;
import org.apache.cayenne.modeler.toolkit.filechooser.FileFilters;
import org.apache.cayenne.project.Project;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.WindowConstants;
import javax.swing.filechooser.FileFilter;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.net.URISyntaxException;
import java.util.List;

/**
 * Main frame of CayenneModeler GUI. Owns the {@link ProjectSession} for the lifetime of
 * the modeler, mounts the {@link ProjectView} on project-open, and orchestrates project
 * lifecycle (open / save / close).
 */
public class MainFrame extends AppFrame {

    private static final int DEFAULT_BUTTON_WIDTH = 30;
    private static final int DEFAULT_DIVIDER_LOCATION = 400;

    private final GlobalActions globalActions;
    private final ProjectSession session;

    private final JSplitPane splitPane;
    private final SplitPanePrefs splitPanePrefs;
    private final JLabel status;
    private final WelcomeScreen welcomePanel;
    private final MainMenuBar menuBar;
    private final MainToolBar toolBar;
    private final Dock dock;

    private ProjectView projectView;
    private Component dockComponent;

    public MainFrame(Application app) {
        super(app);
        this.globalActions = this.app.getActionManager();

        setIconImages(IconFactory.appIcons());
        getContentPane().setLayout(new BorderLayout());
        this.menuBar = new MainMenuBar(app);
        setJMenuBar(menuBar);
        this.toolBar = createToolBar();
        getContentPane().add(toolBar, BorderLayout.NORTH);

        status = new JLabel();
        status.setFont(status.getFont().deriveFont(Font.PLAIN, 10));

        splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        splitPane.setBorder(TopBorder.create());
        splitPane.getInsets().left = 5;
        splitPane.getInsets().right = 5;
        splitPane.setResizeWeight(0.7);

        this.splitPanePrefs = new SplitPanePrefs(app.getPrefsManager().uiNode("frame/splitPane"));
        this.dock = new Dock(new DockPrefs(app.getPrefsManager().uiNode("frame/dock")), this::setDockComponent);

        JPanel statusBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 1));
        statusBar.setBorder(TopBorder.create());
        // add placeholder
        statusBar.add(Box.createVerticalStrut(16));
        statusBar.add(status);

        if (getContentPane() instanceof JPanel) {
            ((JPanel) getContentPane()).setBorder(BorderFactory.createEmptyBorder());
        }
        getContentPane().add(splitPane, BorderLayout.CENTER);
        getContentPane().add(statusBar, BorderLayout.SOUTH);

        this.welcomePanel = new WelcomeScreen(this.app);
        this.menuBar.addRecentFileListener(welcomePanel);

        fireRecentFileListChanged(); // start filling list in welcome screen and in menu

        setProjectView(null);

        this.session = new ProjectSession(this.app);
        this.session.addDirtyListener((wasDirty, isDirty) -> {
            if (isDirty) {
                onProjectModified();
            }

            globalActions.getAction(SaveAction.class).setEnabled(isDirty);
            globalActions.getAction(SaveAsAction.class).setEnabled(isDirty);
            globalActions.getAction(RevertAction.class).setEnabled(isDirty);
        });

        // the tools are created when they are opened. The Problems panel is only restored if there are problems, and
        // the changes of a DB import are gone when the project closes
        dock.register(LogConsole.ID, () -> new LogConsole(app), () -> true);
        dock.register(ProblemsPanel.ID, () -> new ProblemsPanel(app, session),
                () -> !session.validation().getFullResult().isEmpty());
        dock.register(DbImportChangesPanel.ID, () -> new DbImportChangesPanel(app, session), () -> false);
    }

    public ProjectSession getProjectSession() {
        return session;
    }

    public JLabel getStatus() {
        return status;
    }

    public ProjectView getProjectView() {
        return projectView;
    }

    public Dock getDock() {
        return dock;
    }

    private void setProjectView(ProjectView projectView) {
        int oldLocation = splitPane.getDividerLocation();

        this.projectView = projectView;

        if (projectView != null) {
            splitPane.setTopComponent(projectView);
        } else {
            splitPane.setTopComponent(welcomePanel);
        }

        // the welcome screen has its own buttons, and the rest of the toolbar only makes sense for an open project
        toolBar.setVisible(projectView != null);

        validate();
        splitPane.setDividerLocation(oldLocation);
    }

    // plugs the dock in the frame between the main area and the status bar, or removes it when null
    private void setDockComponent(Component c) {
        if (this.dockComponent != c) {

            if (c != null) {
                // re-bind: re-applies the saved divider location so the dock
                // component lands at the user's last position, then resumes tracking
                splitPanePrefs.bind(splitPane, DEFAULT_DIVIDER_LOCATION);
            } else {

                // unbind divider prefs around the swap: while one side of the split pane
                // is missing, Swing's layout shifts the divider to maxLocation, and we
                // don't want that transient value persisted or applied on the way back

                splitPanePrefs.unbind(splitPane);
            }

            this.dockComponent = c;
            splitPane.setBottomComponent(c);
            splitPane.validate();
        }
    }

    /**
     * Notifies all listeners that recent file list has changed.
     */
    public void fireRecentFileListChanged() {
        menuBar.fireRecentFileListChanged();
    }

    public void onStartup() {
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                session.saveSelectionToPrefs();
                app.getActionManager().getAction(ExitAction.class).exit();
            }
        });

        // Register a hook to save the window position when quit via the app menu. This is in macOS only.
        if (OperatingSystem.os == OperatingSystem.MAC_OS) {
            Runnable runner = session::saveSelectionToPrefs;
            Runtime.getRuntime().addShutdownHook(new Thread(runner, "Window Prefs Hook"));
        }

        new DropTarget(this, new DropTargetAdapter() {
            @Override
            public void drop(DropTargetDropEvent dtde) {
                dtde.acceptDrop(dtde.getDropAction());
                Transferable transferable = dtde.getTransferable();
                dtde.dropComplete(processDropAction(transferable));
            }
        });

        new ComponentGeometryPrefs(app.getPrefsManager().uiNode("frame/geometry")).bind(this, 1200, 720);

        setVisible(true);
    }

    public void onProjectModified() {
        setTitle("* - " + getProjectLocationString());
    }

    public void onProjectSaved() {
        session.setDirty(false);
        updateStatus("Project saved...");
        setTitle(getProjectLocationString());
    }

    public void onProjectClosed() {
        session.saveSelectionToPrefs();

        setProjectView(null);
        this.projectView = null;

        // repaint is needed, since sometimes there is a
        // trace from menu left on the screen
        repaint();
        setTitle("");

        dock.hideAll();
        session.projectClosed();
        app.getActionManager().projectClosed();

        updateStatus("Project Closed...");
    }

    /**
     * Handles project opening control. Updates main frame, then delegates control to
     * child controllers. If {@code mcpHandshakeNonce} is non-null, also writes an MCP
     * handshake entry once the project is loaded - signals to an MCP server that
     * launched the Modeler with {@code --mcp-handshake} that the project is ready.
     * Callers not in the MCP launch path pass {@code null}.
     */
    public void onProjectOpened(Project project, String mcpHandshakeNonce) {

        session.projectOpened(project);
        this.projectView = new ProjectView(session);
        setTitle(getProjectLocationString());
        setProjectView(projectView);

        app.getActionManager().projectOpened();
        session.restoreSelectionFromPrefs();

        // otherwise the focus lands on the first focusable component in the window, which is the toolbar search field
        projectView.getProjectTreeView().requestFocusInWindow();

        // do status update AFTER the project is actually opened...
        if (project.getLocation() == null) {
            updateStatus("New project created...");
        } else {
            updateStatus("Project opened...");
            fireRecentFileListChanged();
        }

        // the dock opens the tools that were open before, except for a new project, and the Problems panel if there are
        // problems
        ValidateAction.validate(app);
        if (project.getLocation() != null) {
            dock.restore();
        }
        ValidateAction.showProblems(app);

        if (mcpHandshakeNonce != null) {
            McpHandshakeWriter.write(
                    app.getPrefsLocator(),
                    mcpHandshakeNonce,
                    app.getCli().rawArgs(),
                    getProjectLocationString());
        }
    }

    /**
     * Adds path to the list of last opened projects in preferences.
     */
    public void addToLastProjListAction(File file) {
        new RecentProjectsPrefs(app.getPrefsLocator().appNode(RecentProjectsPrefs.NODE)).addFile(file);
    }

    public void changePathInLastProjListAction(File oldFile, File newFile) {
        RecentProjectsPrefs prefs = new RecentProjectsPrefs(app.getPrefsLocator().appNode(RecentProjectsPrefs.NODE));
        prefs.removeFile(oldFile);
        prefs.addFile(newFile);

        fireRecentFileListChanged();
    }

    /**
     * Performs status bar update with a message. Message will disappear in 6 seconds.
     */
    public void updateStatus(String message) {
        status.setText(message);

        // start message cleanup thread that would remove the message after X seconds
        if (message != null && !message.trim().isEmpty()) {
            new Thread(() -> {
                try {
                    Thread.sleep(6 * 10000);
                } catch (InterruptedException ignore) {
                }
                if (message.equals(status.getText())) {
                    updateStatus(null);
                }
            }).start();
        }
    }

    private boolean processDropAction(Transferable transferable) {
        List<File> fileList;
        try {
            fileList = (List<File>) transferable.getTransferData(DataFlavor.javaFileListFlavor);
        } catch (Exception e) {
            return false;
        }

        File transferFile = fileList.getFirst();
        if (transferFile.isFile()) {
            FileFilter filter = FileFilters.getApplicationFilter();
            if (filter.accept(transferFile)) {
                app.getActionManager().getAction(OpenProjectAction.class).openProject(transferFile, null);
                return true;
            }
        }

        return false;
    }

    private String getProjectLocationString() {
        if (session.project().getLocation() == null) {
            return "[New Project]";
        }
        try {
            File projectFile = new File(session.project().getLocation().toURI());
            return projectFile.toString();
        } catch (URISyntaxException e) {
            throw new CayenneRuntimeException("Invalid project source URL", e);
        }
    }

    private MainToolBar createToolBar() {

        MainToolBar toolBar = new MainToolBar(app);

        // Hide some buttons when frame is too small
        addComponentListener(new ComponentAdapter() {
            private final int[] empty = {};
            private final int[] all = {6, 7, 8, 9, 10, 11, 12, 13, 14};
            private final int[] remove = {6, 7};
            private final int[] removeAndCopy = {6, 7, 8, 9, 10, 11};
            private final int[] undo = {12, 13, 14};
            private final int[] undoAndCopy = {8, 9, 10, 11, 12, 13, 14};

            @Override
            public void componentResized(ComponentEvent e) {
                int[] hidden, shown;
                if (getSize().width < (13 * DEFAULT_BUTTON_WIDTH + 300)) {
                    hidden = all;
                    shown = empty;
                } else if (getSize().width < (16 * DEFAULT_BUTTON_WIDTH + 300)) {
                    hidden = removeAndCopy;
                    shown = undo;
                } else if (getSize().width < (18 * DEFAULT_BUTTON_WIDTH + 300)) {
                    hidden = remove;
                    shown = undoAndCopy;
                } else {
                    hidden = empty;
                    shown = all;
                }

                for (int i : hidden) {
                    toolBar.getComponentAtIndex(i).setVisible(false);
                }
                for (int i : shown) {
                    toolBar.getComponentAtIndex(i).setVisible(true);
                }
            }
        });

        return toolBar;
    }
}
