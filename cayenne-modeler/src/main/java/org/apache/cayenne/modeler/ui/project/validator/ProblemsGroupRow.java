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
package org.apache.cayenne.modeler.ui.project.validator;

import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;

import org.apache.cayenne.modeler.toolkit.Fonts;
import org.apache.cayenne.validation.ValidationFailure;

/**
 * A group header of the Problems panel: a DataMap, or an entity, embeddable, procedure or query in it, with the
 * number of its problems. It collapses and expands. A single problem of the object itself is shown on the header.
 */
class ProblemsGroupRow extends ProblemsRow {

    static final int TOGGLE_WIDTH = 14;

    private final String key;
    private final Object object;
    private final boolean collapsed;
    private final ValidationFailure failure;
    private final String name;
    private final JPanel head;

    /**
     * @param object  the object of the group, a DataMap, an entity, etc., that a click on the row goes to
     * @param failure the single problem of the object itself, shown on the header, or null
     */
    ProblemsGroupRow(ProblemsPanel panel, int level, String key, Object object, Icon icon, String name, int count,
                     boolean collapsed, ValidationFailure failure) {
        super(panel, level);
        this.key = key;
        this.object = object;
        this.collapsed = collapsed;
        this.failure = failure;
        this.name = name;
        this.head = new JPanel();

        // only the arrow collapses the group, the rest of the row goes to the object. The arrow has a listener of its
        // own, so its clicks don't reach the row. The arrows are those of the trees. A group with nothing under its
        // header, as its only problem is on the header, has an empty space in place of the arrow
        JLabel toggle = new JLabel();
        fixSize(toggle, TOGGLE_WIDTH);
        if (count > (failure != null ? 1 : 0)) {
            toggle.setIcon(UIManager.getIcon(collapsed ? "Tree.collapsedIcon" : "Tree.expandedIcon"));
            toggle.setToolTipText(collapsed ? "Expand" : "Collapse");
            toggle.addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    panel.highlight(ProblemsGroupRow.this);
                    panel.toggle(key);
                }
            });
        }

        JLabel nameLabel = new JLabel(name, icon, JLabel.LEFT);
        nameLabel.setFont(Fonts.monospacedBeside(nameLabel, Font.PLAIN));
        // the name is cut at the end when the head is narrower than the head's content
        nameLabel.setMinimumSize(new Dimension(0, HEIGHT));

        JLabel countLabel = new JLabel(String.valueOf(count));
        countLabel.setForeground(UIManager.getColor("Label.disabledForeground"));

        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.X_AXIS));
        head.add(toggle);
        head.add(nameLabel);
        head.add(Box.createHorizontalStrut(8));
        head.add(countLabel);
        head.add(Box.createHorizontalGlue());

        add(head);
        if (failure != null) {
            addMessage(failure);
        }
    }

    @Override
    Object key() {
        return key;
    }

    @Override
    void activate() {
        if (failure != null) {
            panel().goTo(failure);
        } else {
            panel().goToObject(object);
        }
    }

    // only a header with a message lines up with the problems. One without takes the whole width
    @Override
    JComponent memberCell() {
        return failure != null ? head : null;
    }

    @Override
    String memberName() {
        return name;
    }

    boolean isCollapsed() {
        return collapsed;
    }
}
