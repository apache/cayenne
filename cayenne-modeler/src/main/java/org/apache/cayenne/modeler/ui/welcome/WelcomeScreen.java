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
package org.apache.cayenne.modeler.ui.welcome;

import com.formdev.flatlaf.FlatClientProperties;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.event.model.RecentFileListener;
import org.apache.cayenne.modeler.pref.adapters.RecentProjectsPrefs;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.toolkit.AppPanel;
import org.apache.cayenne.modeler.ui.action.NewProjectAction;
import org.apache.cayenne.modeler.ui.action.OpenProjectAction;
import org.apache.cayenne.util.LocalizedStringsHandler;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.HierarchyEvent;
import java.io.File;
import java.util.List;

/**
 * A panel shown when no project is open. User can quickly create new project or open an existing one.
 */
public class WelcomeScreen extends AppPanel implements RecentFileListener {

    static final Color SECONDARY_TEXT = new Color(0x5E6673);

    private static final int CONTENT_WIDTH = 640;

    // the rows of the list stick out of the content on both sides, so that their tiles line up with the headers
    private static final int ROW_OVERHANG = 10;

    private final RecentProjectList projectList;
    private final JScrollPane projectScroll;
    private final JLabel projectCount;
    private final JComponent noProjects;

    private int contentY;
    private int centeredInHeight = -1;

    public WelcomeScreen(Application application) {
        super(application);

        this.projectList = new RecentProjectList(this::openProject, this::removeProject);
        this.projectScroll = new JScrollPane(
                projectList,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        this.projectCount = secondaryLabel("");
        this.noProjects = createNoProjects();

        initLayout();
        initBindings();
    }

    private void initLayout() {
        projectScroll.setBorder(BorderFactory.createEmptyBorder());
        projectScroll.setMinimumSize(new Dimension(0, projectList.getFixedCellHeight()));
        projectScroll.setAlignmentX(LEFT_ALIGNMENT);

        JPanel content = new JPanel();
        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.add(createHeader());
        content.add(Box.createVerticalStrut(36));
        content.add(createListHeader());
        content.add(Box.createVerticalStrut(12));
        content.add(projectScroll);
        content.add(noProjects);

        setBackground(UIManager.getColor("List.background"));
        setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        setLayout(new BorderLayout());

        JPanel center = new JPanel(null) {
            @Override
            public void doLayout() {
                layoutContent(this, content);
            }
        };
        center.setOpaque(false);
        center.add(content);
        add(center, BorderLayout.CENTER);
    }

    // places the content in the middle, shrinking it when there is not enough space
    private void layoutContent(JPanel parent, JPanel content) {

        // the vertical position only follows the parent height (e.g., when the dock opens) and not the list, so that
        // the rows don't move from under the mouse when they are removed one after another
        if (parent.getHeight() != centeredInHeight) {
            centeredInHeight = parent.getHeight();
            int freeHeight = Math.max(0, parent.getHeight() - content.getPreferredSize().height);

            // a bit above the exact middle, as that is where the content looks centered
            contentY = freeHeight * 2 / 5;
        }

        int width = Math.min(parent.getWidth(), CONTENT_WIDTH + 2 * ROW_OVERHANG);
        content.setBounds((parent.getWidth() - width) / 2, contentY, width, parent.getHeight() - contentY);
    }

    private JComponent createHeader() {
        JLabel title = new JLabel("Cayenne Modeler");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18));

        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 1));
        titles.setOpaque(false);
        titles.add(title);
        titles.add(secondaryLabel("Version " + LocalizedStringsHandler.getString("cayenne.version")));

        JPanel header = row();
        header.add(titles);
        header.add(Box.createHorizontalGlue());
        header.add(createButton("New Project", NewProjectAction.class));
        header.add(Box.createHorizontalStrut(14));
        header.add(createButton("Open…", OpenProjectAction.class));
        return header;
    }

    private JComponent createListHeader() {
        JLabel title = new JLabel("Recent Projects");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 15));

        JPanel header = row();
        header.add(title);
        header.add(Box.createHorizontalStrut(8));
        header.add(projectCount);
        header.add(Box.createHorizontalGlue());
        return header;
    }

    private static JComponent createNoProjects() {
        JLabel label = secondaryLabel("No recent projects");
        label.setBorder(BorderFactory.createEmptyBorder(32, 0, 32, 0));

        JPanel row = row();
        row.add(Box.createHorizontalGlue());
        row.add(label);
        row.add(Box.createHorizontalGlue());
        return row;
    }

    // not bound to the action via "setAction", as that would bring in the icon and the text of the toolbar buttons
    private JButton createButton(String text, Class<? extends AppAction> actionClass) {
        JButton button = new JButton(text);
        button.putClientProperty(FlatClientProperties.STYLE, "arc: 14; margin: 7,14,7,14");
        button.addActionListener(app.getActionManager().getAction(actionClass));
        return button;
    }

    private void initBindings() {
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                // some projects may have been moved or deleted since the last time
                recentFileListChanged();
                centeredInHeight = -1;

                // let the user pick a project from the keyboard right away. Done later, as the focus is still being
                // moved away from the project that was closed
                SwingUtilities.invokeLater(projectList::requestFocusInWindow);
            }
        });
    }

    @Override
    public void recentFileListChanged() {
        List<RecentProject> projects = prefs().getAllFiles().stream().map(RecentProject::of).toList();

        projectList.setProjects(projects);
        projectCount.setText(projects.isEmpty() ? "" : String.valueOf(projects.size()));
        projectScroll.setVisible(!projects.isEmpty());
        noProjects.setVisible(projects.isEmpty());

        revalidate();
        repaint();
    }

    private void openProject(File file) {
        app.getActionManager().getAction(OpenProjectAction.class).performAction(new ActionEvent(file, 0, null));
    }

    private void removeProject(File file) {
        prefs().removeFile(file);
        app.getFrame().fireRecentFileListChanged();
    }

    private RecentProjectsPrefs prefs() {
        return new RecentProjectsPrefs(app.getPrefsLocator().appNode(RecentProjectsPrefs.NODE));
    }

    private static JLabel secondaryLabel(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(SECONDARY_TEXT);
        return label;
    }

    // a row of the content that takes all its width, but no extra height
    private static JPanel row() {
        JPanel row = new JPanel() {
            @Override
            public Dimension getMaximumSize() {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }

            @Override
            public Dimension getMinimumSize() {
                return new Dimension(0, getPreferredSize().height);
            }
        };
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setBorder(BorderFactory.createEmptyBorder(0, ROW_OVERHANG, 0, ROW_OVERHANG));
        row.setOpaque(false);
        row.setAlignmentX(LEFT_ALIGNMENT);
        return row;
    }
}
