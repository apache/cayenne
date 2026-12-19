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

package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport;

import org.apache.cayenne.modeler.pref.dbconnector.DBConnector;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.action.DbImportActions;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JToolBar;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;

/**
 * The DB schema toolbar: the schema loading and import buttons, and a link to the DataMap DB connection on the right.
 */
class DbSchemaToolbar extends JPanel {

    private final AppAction.CayenneToolbarButton loadDbSchemaButton;
    private final AppAction.CayenneToolbarButton reverseEngineeringButton;
    private final JButton connectionLink;
    private String linkText;

    DbSchemaToolbar(DbImportActions actions) {
        this.loadDbSchemaButton = (AppAction.CayenneToolbarButton) actions.getLoadDbSchemaAction().buildButton(0);
        loadDbSchemaButton.setShowingText(false);
        loadDbSchemaButton.setText("Refresh DB Schema");

        this.reverseEngineeringButton =
                (AppAction.CayenneToolbarButton) actions.getReverseEngineeringAction().buildButton(0);
        reverseEngineeringButton.setShowingText(true);
        reverseEngineeringButton.setText("Run Import");

        this.connectionLink = new JButton(IconFactory.buildIcon("icon-dbi-config.png"));
        connectionLink.setFont(reverseEngineeringButton.getFont());
        connectionLink.setIconTextGap(4);
        connectionLink.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 10));
        connectionLink.setContentAreaFilled(false);
        connectionLink.setFocusPainted(false);
        connectionLink.setFocusable(false);
        connectionLink.setRolloverEnabled(true);
        connectionLink.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        Color linkColor = UIManager.getColor("Component.linkColor");
        if (linkColor != null) {
            connectionLink.setForeground(linkColor);
        }
        connectionLink.addActionListener(e -> actions.getGetDbConnectionAction().actionPerformed(e));

        // underlined on hover only, like a link
        connectionLink.getModel().addChangeListener(e -> updateLinkText());

        JToolBar buttons = new JToolBar();
        buttons.setFloatable(false);
        buttons.add(loadDbSchemaButton);
        buttons.add(reverseEngineeringButton);

        setLayout(new BorderLayout());
        add(buttons, BorderLayout.CENTER);
        add(connectionLink, BorderLayout.EAST);
    }

    JButton getLoadDbSchemaButton() {
        return loadDbSchemaButton;
    }

    /**
     * Shows the DataMap DB connection, enabling the buttons that need it, if there's one.
     */
    void showConnector(DBConnector connector) {
        boolean connected = connector != null;

        if (connected) {
            linkText = dbLabel(connector.getUrl());
            connectionLink.setToolTipText(connector.getUserName() != null
                    ? connector.getUserName() + " @ " + connector.getUrl()
                    : connector.getUrl());
        } else {
            linkText = "Select DB";
            connectionLink.setToolTipText("Select the database to load the schema from and import");
        }

        updateLinkText();
        loadDbSchemaButton.setEnabled(connected);
        reverseEngineeringButton.setEnabled(connected);
    }

    private void updateLinkText() {
        if (linkText == null) {
            return;
        }

        String text = connectionLink.getModel().isRollover()
                ? "<html><u>" + linkText.replace("&", "&amp;").replace("<", "&lt;") + "</u></html>"
                : linkText;

        if (!text.equals(connectionLink.getText())) {
            connectionLink.setText(text);
        }
    }

    // "host[:port]" of a JDBC URL, e.g. "jdbc:postgresql://localhost:5432/db", or Oracle
    // "jdbc:oracle:thin:@host:1521:SID". For a URL with no host, e.g. of an embedded DB, the JDBC subprotocol,
    // e.g. "h2" for "jdbc:h2:mem:db". "..." if there's neither.
    static String dbLabel(String url) {
        if (url == null) {
            return "...";
        }

        int start;
        int slashes = url.indexOf("//");
        if (slashes >= 0) {
            start = slashes + 2;
        } else {
            int at = url.indexOf('@');
            if (at < 0) {
                return subprotocol(url);
            }
            start = at + 1;
        }

        // the authority ends at a path or parameters
        String authority = url.substring(start).split("[/;?]", 2)[0];

        // user info, as in "jdbc:mysql://user@host/db"
        authority = authority.substring(authority.lastIndexOf('@') + 1);

        // the Oracle "host:port:SID" form has the DB name after the second colon
        String[] parts = authority.split(":", 3);
        String hostPort = parts.length > 1 ? parts[0] + ":" + parts[1] : parts[0];
        return hostPort.isEmpty() ? subprotocol(url) : hostPort;
    }

    private static String subprotocol(String url) {
        String[] parts = url.split(":", 3);
        return parts.length > 2 && "jdbc".equalsIgnoreCase(parts[0]) && !parts[1].isEmpty() ? parts[1] : "...";
    }
}
