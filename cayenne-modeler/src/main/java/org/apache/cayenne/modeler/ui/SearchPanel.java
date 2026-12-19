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

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.icons.FlatSearchIcon;
import com.formdev.flatlaf.util.ColorFunctions;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.toolkit.AppPanel;
import org.apache.cayenne.modeler.ui.action.FindAction;
import org.apache.cayenne.modeler.ui.project.ProjectView;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;

public class SearchPanel extends AppPanel {

    private final JTextField findField;
    private final Icon searchIcon;

    public SearchPanel(Application app) {
        super(app);

        this.findField = new JTextField();
        this.searchIcon = new PlaceholderSearchIcon();

        initLayout();
        initBindings();
    }

    private void initLayout() {
        setLayout(new BorderLayout());
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));

        findField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Search");
        findField.putClientProperty(FlatClientProperties.TEXT_FIELD_TRAILING_ICON, searchIcon);
        findField.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);

        // borderless and rounded: the outline only appears on focus (or on "not found"), so it doesn't add another line
        // next to the toolbar edges
        findField.putClientProperty(FlatClientProperties.STYLE, """
                arc: 12; focusWidth: 0;
                borderColor: $TextField.background; disabledBorderColor: $TextField.background;
                placeholderForeground: fade($TextField.placeholderForeground, 60%)""");
        findField.setPreferredSize(new Dimension(200, 24));
        add(findField, BorderLayout.CENTER);
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    private void initBindings() {

        // clear the "not found" outline set by FindAction as soon as the search text changes
        findField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) {
                onTextChanged();
            }

            public void removeUpdate(DocumentEvent e) {
                onTextChanged();
            }

            public void changedUpdate(DocumentEvent e) {
            }
        });
        findField.setAction(app.getActionManager().getAction(FindAction.class));

        // drop the "Find" tooltip that comes with the action: when it is showing, ToolTipManager consumes the first
        // ESC to hide it, so clearing the field would take two presses
        findField.setToolTipText(null);

        KeyStroke esc = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0);
        findField.getInputMap(JComponent.WHEN_FOCUSED).put(esc, "escape");
        findField.getActionMap().put("escape", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                onEscape();
            }
        });

        Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
            if (event instanceof KeyEvent) {
                if (((KeyEvent) event).getModifiersEx() == Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()
                        && ((KeyEvent) event).getKeyCode() == KeyEvent.VK_F) {
                    findField.requestFocus();
                }
            }
        }, AWTEvent.KEY_EVENT_MASK);
    }

    // the first ESC clears the text, the second one leaves the field
    private void onEscape() {
        if (findField.getDocument().getLength() > 0) {
            findField.setText("");
            return;
        }

        ProjectView projectView = app.getFrame().getProjectView();
        if (projectView != null) {
            projectView.getProjectTreeView().requestFocusInWindow();
        } else {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().clearFocusOwner();
        }
    }

    private void onTextChanged() {
        findField.putClientProperty(FlatClientProperties.OUTLINE, null);

        // the magnifier gives way to the clear button once there is text, so that the clear button doesn't push it
        Icon icon = findField.getDocument().getLength() == 0 ? searchIcon : null;
        findField.putClientProperty(FlatClientProperties.TEXT_FIELD_TRAILING_ICON, icon);
    }

    // a magnifier drawn in the placeholder text color (keep in sync with "placeholderForeground" in the field style);
    // the color is read on every paint to follow theme changes
    private static class PlaceholderSearchIcon extends FlatSearchIcon {

        PlaceholderSearchIcon() {
            super(true);
        }

        @Override
        protected void paintIcon(Component c, Graphics2D g) {
            searchIconColor = ColorFunctions.fade(UIManager.getColor("TextField.placeholderForeground"), 0.6f);
            super.paintIcon(c, g);
        }
    }
}
