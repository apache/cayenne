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
package org.apache.cayenne.modeler.ui.project.editor.project.main;

import org.apache.cayenne.modeler.event.display.ProjectDisplayEvent;
import org.apache.cayenne.modeler.event.display.ProjectDisplayListener;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.util.Util;

import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.File;
import java.net.URL;

/**
 * The main tab of the project editor. The project has no settings of its own, so the tab only shows where the project
 * is stored: its file path, trimmed to fit the tab, or a note that the project was never saved.
 */
public class ProjectMainView extends ProjectPanel implements ProjectDisplayListener {

    private static final String ELLIPSIS = "…";

    private final JLabel location;

    // the untrimmed text of the location label
    private String fullText;

    public ProjectMainView(ProjectSession session) {
        super(session);

        this.location = new JLabel("", SwingConstants.CENTER);
        location.setForeground(UIManager.getColor("Label.disabledForeground"));

        // the text is trimmed to the width of the tab, so the path length must not widen the tab
        location.setMinimumSize(new Dimension(0, 0));

        setLayout(new BorderLayout());
        add(location, BorderLayout.CENTER);

        session.addProjectDisplayListener(this);
        session.addProjectSavedListener(e -> showLocation(session.project()));
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                fitText();
            }
        });
    }

    @Override
    public void projectSelected(ProjectDisplayEvent e) {
        showLocation(e.getProject());
    }

    private void showLocation(Project project) {
        if (project == null) {
            return;
        }

        URL url = project.getLocation();
        fullText = url != null ? displayPath(Util.toFile(url)) : "New unsaved project";
        location.setToolTipText(url != null ? Util.toFile(url).getPath() : null);
        fitText();
    }

    // the absolute path, with the user home replaced by "~"
    private static String displayPath(File file) {
        String path = file.getAbsolutePath();
        String home = System.getProperty("user.home");
        return home != null && !home.isEmpty() && path.startsWith(home + File.separator)
                ? "~" + path.substring(home.length())
                : path;
    }

    // drops the leading path elements that don't fit the width of the tab, keeping the file name and as many of its
    // parent directories as possible
    private void fitText() {
        if (fullText == null) {
            return;
        }

        Insets insets = getInsets();
        int width = getWidth() - insets.left - insets.right - 20;
        FontMetrics metrics = location.getFontMetrics(location.getFont());

        String text = fullText;
        if (width > 0 && metrics.stringWidth(text) > width) {
            String tail = text;
            int separator;
            do {
                separator = tail.indexOf(File.separatorChar, 1);
                if (separator < 0) {
                    break;
                }
                tail = tail.substring(separator);
                text = ELLIPSIS + tail;
            } while (metrics.stringWidth(text) > width);
        }

        location.setText(text);
    }
}
