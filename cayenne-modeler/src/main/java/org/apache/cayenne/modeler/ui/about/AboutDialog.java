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
package org.apache.cayenne.modeler.ui.about;

import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.toolkit.AppDialog;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.toolkit.url.UrlOpener;
import org.apache.cayenne.util.LocalizedStringsHandler;
import org.apache.cayenne.util.Util;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BaseMultiResolutionImage;
import java.time.LocalDate;

/**
 * Displays the Cayenne license and build information.
 */
public class AboutDialog extends AppDialog {

    private static final int ICON_SIZE = 96;
    private static final int NAMES_WIDTH = 80;

    public AboutDialog(Application app) {
        super(app, app.getFrame(), "About Cayenne Modeler", ModalityType.APPLICATION_MODAL);
        initLayout();
    }

    private void initLayout() {
        setResizable(false);

        JLabel copyright = secondaryLabel("© 2001–" + LocalDate.now().getYear()
                + " Apache Software Foundation and individual authors");
        copyright.setFont(copyright.getFont().deriveFont(copyright.getFont().getSize2D() - 1));

        JPanel content = new JPanel(new BorderLayout(0, 24));
        content.setBackground(UIManager.getColor("List.background"));
        content.setBorder(BorderFactory.createEmptyBorder(24, 32, 20, 48));
        content.add(createHeader(), BorderLayout.NORTH);
        content.add(createDetails(), BorderLayout.CENTER);
        content.add(copyright, BorderLayout.SOUTH);
        setContentPane(content);
    }

    private JComponent createHeader() {
        JLabel title = new JLabel("Cayenne Modeler");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18));

        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 1));
        titles.setOpaque(false);
        titles.add(title);
        titles.add(secondaryLabel("Version " + LocalizedStringsHandler.getString("cayenne.version")));

        JPanel header = new JPanel(new GridBagLayout());
        header.setOpaque(false);

        // the label is smaller than the icon to cut the empty space around the picture, so that the picture is aligned
        // with the details
        JLabel icon = new JLabel(createIcon(), SwingConstants.RIGHT);
        icon.setPreferredSize(new Dimension(NAMES_WIDTH, NAMES_WIDTH));

        GridBagConstraints c = new GridBagConstraints();
        header.add(icon, c);

        c.weightx = 1;
        c.anchor = GridBagConstraints.LINE_START;
        header.add(titles, c);
        return header;
    }

    private JComponent createDetails() {
        JPanel details = new JPanel(new GridBagLayout());
        details.setOpaque(false);

        String buildDate = LocalizedStringsHandler.getString("cayenne.build.date");
        if (!Util.isEmptyString(buildDate)) {
            addDetail(details, "Built", new JLabel(buildDate));
        }

        addDetail(details, "Java", new JLabel(
                System.getProperty("java.vm.name") + " " + System.getProperty("java.version")));
        addDetail(details, "Memory", new JLabel(memory()));
        addDetail(details, "Website", createLink("cayenne.apache.org", "https://cayenne.apache.org/"));
        addDetail(details, "License", createLink(
                "Apache License 2.0",
                "https://www.apache.org/licenses/LICENSE-2.0"));
        return details;
    }

    private static void addDetail(JPanel details, String name, JComponent value) {
        int row = details.getComponentCount() / 2;

        // the names column is as wide as the icon label, so that the values are aligned with the title
        JLabel label = secondaryLabel(name);
        label.setPreferredSize(new Dimension(NAMES_WIDTH, label.getPreferredSize().height));

        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.anchor = GridBagConstraints.LINE_START;
        c.insets = new Insets(row > 0 ? 8 : 0, 0, 0, 0);
        details.add(label, c);

        c.weightx = 1;
        details.add(value, c);
    }

    private static JButton createLink(String text, String url) {
        JButton link = new JButton(text);
        link.setBorder(BorderFactory.createEmptyBorder());
        link.setContentAreaFilled(false);
        link.setForeground(UIManager.getColor("Component.linkColor"));
        link.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        link.setToolTipText(url);
        link.addActionListener(e -> UrlOpener.displayURL(url));
        return link;
    }

    // the icon with a double-size variant for the HiDPI screens
    private static Icon createIcon() {
        Image image = IconFactory.buildIcon("CayenneModeler-256.png").getImage();
        return new ImageIcon(new BaseMultiResolutionImage(scale(image, ICON_SIZE), scale(image, 2 * ICON_SIZE)));
    }

    private static Image scale(Image image, int size) {
        // the scaling is asynchronous, and ImageIcon waits for it to finish
        return new ImageIcon(image.getScaledInstance(size, size, Image.SCALE_SMOOTH)).getImage();
    }

    private static String memory() {
        Runtime runtime = Runtime.getRuntime();
        long mb = 1024 * 1024;
        return "%,d MB used of %,d MB".formatted(
                (runtime.totalMemory() - runtime.freeMemory()) / mb,
                runtime.maxMemory() / mb);
    }

    private static JLabel secondaryLabel(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(UIManager.getColor("Label.disabledForeground"));
        return label;
    }
}
