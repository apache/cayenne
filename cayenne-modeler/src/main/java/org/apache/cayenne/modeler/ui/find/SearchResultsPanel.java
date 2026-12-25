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

package org.apache.cayenne.modeler.ui.find;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

import com.formdev.flatlaf.icons.FlatSearchIcon;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.project.ProjectObjects;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.AppPanel;
import org.apache.cayenne.modeler.toolkit.Renderers;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.toolkit.rows.ObjectRow;
import org.apache.cayenne.modeler.toolkit.rows.ObjectRowList;
import org.apache.cayenne.modeler.ui.dock.DockTool;

/**
 * The dock tool that shows the results of the last search, by DataMap and then by entity, embeddable,
 * procedure or query, with the found members under them. A click on an object, or Enter, goes to it. The results stay
 * until the next search.
 */
public class SearchResultsPanel extends AppPanel implements DockTool {

    public static final String ID = "search";

    private static final String LIST_CARD = "list";
    private static final String EMPTY_CARD = "empty";

    private final ProjectSession session;
    private final JLabel statusLabel;
    private final JLabel emptyLabel;
    private final ObjectRowList list;
    private final CardLayout cards;

    private List<Object> found;
    private final Set<Object> collapsed;

    public SearchResultsPanel(Application app, ProjectSession session) {
        super(app);
        this.session = session;
        this.statusLabel = new JLabel();
        this.emptyLabel = new JLabel("", SwingConstants.CENTER);
        this.list = new ObjectRowList();
        this.cards = new CardLayout();
        this.found = List.of();
        this.collapsed = new HashSet<>();

        initLayout();
    }

    private void initLayout() {
        setLayout(cards);

        statusLabel.setForeground(UIManager.getColor("Label.disabledForeground"));
        statusLabel.putClientProperty("html.disable", true);

        JScrollPane scrollPane = new JScrollPane(list);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());

        emptyLabel.setForeground(UIManager.getColor("Label.disabledForeground"));
        emptyLabel.putClientProperty("html.disable", true);
        JPanel emptyPanel = new JPanel(new BorderLayout());
        emptyPanel.setBackground(UIManager.getColor("List.background"));
        emptyPanel.add(emptyLabel, BorderLayout.CENTER);

        add(scrollPane, LIST_CARD);
        add(emptyPanel, EMPTY_CARD);
    }

    void navigateTo(Object object) {
        session.navigateTo(object);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Search";
    }

    @Override
    public Icon icon() {
        return new FlatSearchIcon();
    }

    @Override
    public JComponent component() {
        return this;
    }

    @Override
    public JComponent toolbar() {
        return statusLabel;
    }

    /**
     * Shows the results of a search, replacing the previous ones.
     *
     * @param found the found objects, in the order of {@link ProjectSearch#find}
     */
    public void showResults(String text, List<Object> found) {
        this.found = found;
        collapsed.clear();
        rebuildRows();

        int count = found.size();
        statusLabel.setText(count == 0 ? "" : (count == 1 ? "1 result" : count + " results") + " for “" + text + "”");
        emptyLabel.setText("Nothing found for “" + text + "”");
        cards.show(this, count == 0 ? EMPTY_CARD : LIST_CARD);
    }

    private void rebuildRows() {

        // the DataMaps, and the owners of the found members, are shown even if they are not found themselves
        Map<DataMap, Map<Object, List<Object>>> groups = new LinkedHashMap<>();
        for (Object object : found) {
            Object owner = ProjectObjects.ownerOf(object);
            groups.computeIfAbsent(ProjectObjects.dataMapOf(owner), m -> new LinkedHashMap<>())
                    .computeIfAbsent(owner, o -> new ArrayList<>())
                    .add(object);
        }

        List<ObjectRow> rows = new ArrayList<>();
        groups.forEach((map, owners) -> {
            rows.add(groupRow(0, map, owners.values().stream().mapToInt(List::size).sum()));
            if (!collapsed.contains(map)) {
                owners.forEach((owner, objects) -> addOwnerRows(rows, owner, objects));
            }
        });
        list.setRows(rows);
    }

    private void addOwnerRows(List<ObjectRow> rows, Object owner, List<Object> objects) {

        // an owner goes before its members
        boolean ownerFound = objects.getFirst() == owner;
        List<Object> members = ownerFound ? objects.subList(1, objects.size()) : objects;

        ObjectRow ownerRow = members.isEmpty() ? row(1, owner) : groupRow(1, owner, objects.size());
        rows.add(ownerFound ? ownerRow.text(SearchResultDetails.of(owner)) : ownerRow);

        if (!collapsed.contains(owner)) {
            members.forEach(m -> rows.add(row(2, m).text(SearchResultDetails.of(m))));
        }
    }

    private ObjectRow row(int level, Object object) {
        return new ObjectRow(level, object, IconFactory.iconForObject(object), Renderers.objectName(object),
                () -> navigateTo(object));
    }

    private ObjectRow groupRow(int level, Object object, int count) {
        return row(level, object).count(count).collapsible(collapsed.contains(object), () -> toggle(object));
    }

    private void toggle(Object object) {
        if (!collapsed.remove(object)) {
            collapsed.add(object);
        }
        rebuildRows();
    }

    /**
     * Moves the focus to the first found object, so that the results can be walked with the arrow keys.
     */
    public void focusResults() {
        list.getRows().stream().filter(r -> r.text() != null).findFirst().ifPresent(list::select);
    }

    ObjectRowList rowList() {
        return list;
    }

    String status() {
        return statusLabel.getText();
    }
}
