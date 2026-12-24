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

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.HierarchyEvent;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.regex.PatternSyntaxException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JSplitPane;
import javax.swing.JMenuItem;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.dbsync.reverse.filters.FilterDecision;
import org.apache.cayenne.dbsync.reverse.filters.FiltersConfig;
import org.apache.cayenne.dbsync.reverse.filters.FiltersConfigBuilder;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.dbconnector.DBConnectorFactory;
import org.apache.cayenne.modeler.pref.adapters.DataMapPrefs;
import org.apache.cayenne.modeler.pref.adapters.SplitPanePrefs;
import org.apache.cayenne.modeler.pref.dbconnector.DBConnector;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.ui.datasource.DataSourceDialog;
import org.apache.cayenne.modeler.ui.preferences.PreferenceDialog;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbMetadata.MetaSchema;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbPreviewPanel.PreviewNode;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.action.ModelerDbImportAction;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.project.dbimport.PatternParam;
import org.apache.cayenne.util.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The "DB Import" tab of the DataMap editor. On the left, a preview of what the filters match in the selected DB.
 * On the right, the filter rules, that are the source of truth, and the other import options.
 */
public class DbImportTab extends ProjectPanel {

    private static final Logger LOGGER = LoggerFactory.getLogger(DbImportTab.class);

    private final JButton dbButton;
    private final JButton reloadButton;
    private final JButton runImportButton;
    private final DbPreviewPanel preview;
    private final ImportFiltersPanel filters;
    private final ImportOptionsPanel options;
    private final ModelerDbImportAction importAction;

    private DataMap dataMap;
    private DBConnector connector;
    private DbMetadataLoader loader;
    private DbMetadata metadata;
    private FiltersConfig config;
    private RuleCounts counts;

    // tells the result of the latest load from that of an earlier one, still running when the DB changed
    private int loadId;

    // set when the DB schema needs loading while the tab is not shown, so that it's loaded once the tab is selected
    private boolean loadPending;

    // a DB whose last load failed, with the error
    private record LoadFailure(DBConnector connector, String error) {
    }

    // the errors are shown again with no new attempt when a DataMap with a failed DB is shown. Loading it again takes
    // the reload button, or selecting the DB again
    private final List<LoadFailure> failures;

    public DbImportTab(ProjectSession session) {
        super(session);

        this.dbButton = GlyphButtons.dropDown(new JButton());
        this.reloadButton = new JButton(IconFactory.buildIcon("icon-dbi-refresh.png"));
        this.runImportButton = new JButton("Run Import", IconFactory.buildIcon("icon-dbi-runImport.png"));
        this.preview = new DbPreviewPanel(this);
        this.filters = new ImportFiltersPanel(this);
        this.options = new ImportOptionsPanel(session, this);
        this.importAction = new ModelerDbImportAction(app);
        this.failures = new ArrayList<>();

        initLayout();
        initBindings();
    }

    private void initLayout() {
        dbButton.setToolTipText("The database to preview the filters with and to import from");
        reloadButton.setToolTipText("Reload the database schema");

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        left.add(new JLabel("Database:"));
        left.add(dbButton);
        left.add(reloadButton);

        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        topBar.add(left, BorderLayout.WEST);
        topBar.add(runImportButton, BorderLayout.EAST);

        JScrollPane filtersScroll = new JScrollPane(filters);
        filtersScroll.setBorder(BorderFactory.createEmptyBorder());
        filtersScroll.getViewport().setBackground(UIManager.getColor("List.background"));

        // the rules take the space left by the options, and scroll in it
        JPanel filtersBox = new JPanel(new BorderLayout());
        filtersBox.setBorder(BorderFactory.createLineBorder(UIManager.getColor("Component.borderColor")));
        filtersBox.add(filtersScroll, BorderLayout.CENTER);

        JPanel filtersArea = new JPanel(new BorderLayout(0, 6));
        filtersArea.add(titleRow("Filters"), BorderLayout.NORTH);
        filtersArea.add(filtersBox, BorderLayout.CENTER);

        JPanel optionsArea = new JPanel(new BorderLayout(0, 6));
        optionsArea.add(titleRow("Import Options"), BorderLayout.NORTH);
        optionsArea.add(options, BorderLayout.CENTER);

        JPanel right = new JPanel(new BorderLayout(0, 12));
        right.setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));
        right.add(filtersArea, BorderLayout.CENTER);
        right.add(optionsArea, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, preview, right);
        split.setResizeWeight(0.45);
        new SplitPanePrefs(app.getPrefsManager().uiNode("dbImport/splitPane")).bind(split, -1);

        setLayout(new BorderLayout());
        add(topBar, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
    }

    // a title of the right side: bold, with a line to the right edge
    private static JComponent titleRow(String title) {
        JPanel row = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(0, 0, 0, 8);

        JLabel label = new JLabel(title);
        label.setFont(label.getFont().deriveFont(Font.BOLD));
        row.add(label, c);

        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 0, 0);
        row.add(new JSeparator(), c);
        return row;
    }

    private void initBindings() {
        dbButton.addActionListener(e -> showDatabaseMenu());
        reloadButton.addActionListener(e -> reload());
        runImportButton.addActionListener(importAction::actionPerformed);

        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing() && loadPending) {
                reload();
            }
        });

        session.addDataMapDisplayListener(e -> {
            if (e.getDataMap() != null) {
                showDataMap(e.getDataMap());
            }
        });
    }

    DbMetadata getMetadata() {
        return metadata;
    }

    DbImport getDbImport() {
        return dataMap.getDbImport();
    }

    /**
     * Shows the DB import config of a DataMap, creating a default one if it has none.
     */
    void showDataMap(DataMap dataMap) {
        this.dataMap = dataMap;

        DbImport dbImport = dataMap.getDbImport();
        if (dbImport == null) {
            dbImport = new DbImport();
            dataMap.setDbImport(dbImport);
        }

        if (dbImport.getTableTypes().length == 0) {
            dbImport.addTableType("TABLE");
            dbImport.addTableType("VIEW");
        }

        options.showDbImport(dbImport);
        filters.showRules(dbImport);
        connectorChanged();
    }

    private DataMapPrefs dataMapPrefs() {
        return new DataMapPrefs(app.getPrefsManager().dataMapPref(dataMap, null));
    }

    // shows the DataMap DB, reloading the DB schema if it's another DB than the one shown. With no DB, "reload()" shows
    // a message instead of the preview
    private void connectorChanged() {
        DBConnector newConnector = dataMapPrefs().getConnector();
        showConnector(newConnector);

        LoadFailure failure = newConnector != null ? failure(newConnector) : null;
        if (failure != null) {
            this.connector = newConnector;
            this.metadata = null;
            this.loader = null;
            loadId++;
            loadPending = false;
            preview.showError(failure.error());
            rulesChanged();
            return;
        }

        if (newConnector != null && metadata != null && sameDb(connector, newConnector)) {
            rulesChanged();
            return;
        }

        this.connector = newConnector;
        reload();
    }

    // the DB was selected anew, so it is loaded even if it failed to load before
    private void connectorSelected() {
        clearFailure(dataMapPrefs().getConnector());
        this.connector = null;
        connectorChanged();
    }

    private static boolean sameDb(DBConnector c1, DBConnector c2) {
        if (c1 == null || c2 == null) {
            return c1 == c2;
        }

        return Objects.equals(c1.getUrl(), c2.getUrl())
                && Objects.equals(c1.getUserName(), c2.getUserName())
                && Objects.equals(c1.getPassword(), c2.getPassword())
                && Objects.equals(c1.getJdbcDriver(), c2.getJdbcDriver())
                && Objects.equals(c1.getDialect(), c2.getDialect());
    }

    private void showConnector(DBConnector connector) {
        boolean connected = connector != null;
        dbButton.setText((connected ? dbLabel(connector.getUrl()) : "Select Database"));
        dbButton.setToolTipText(connected
                ? (connector.getUserName() != null ? connector.getUserName() + " @ " : "") + connector.getUrl()
                : "Select the database to preview the filters with and to import from");
        reloadButton.setEnabled(connected);
        runImportButton.setEnabled(connected);
    }

    private void showDatabaseMenu() {
        JPopupMenu menu = new JPopupMenu();

        // the DataMap has its own copy of the connection settings, with no link to a saved data source
        if (connector != null) {
            JCheckBoxMenuItem current = new JCheckBoxMenuItem(
                    menuText(dbLabel(connector.getUrl()), connector.getUserName()), true);
            current.setToolTipText(connector.getUrl());
            menu.add(current);
        }

        JMenuItem edit = new JMenuItem("Edit\u2026");
        edit.setToolTipText("Edit the DataMap connection");
        edit.addActionListener(e -> editConnection());
        menu.add(edit);

        if (connector != null) {
            JMenuItem disconnect = new JMenuItem("Disconnect");
            disconnect.setToolTipText("Remove the DataMap connection");
            disconnect.addActionListener(e -> removeConnection());
            menu.add(disconnect);
        }

        Map<String, DBConnector> saved = app.getDbConnectors().getAll();
        if (!saved.isEmpty()) {
            menu.addSeparator();

            String[] names = saved.keySet().toArray(new String[0]);
            Arrays.sort(names);
            for (String name : names) {
                DBConnector savedConnector = saved.get(name);
                JMenuItem item = new JMenuItem(menuText(name, dbLabel(savedConnector.getUrl())));
                item.setToolTipText("Copy the settings of " + savedConnector.getUrl() + " into the DataMap");
                item.addActionListener(e -> copyConnection(savedConnector));
                menu.add(item);
            }
        }

        menu.addSeparator();
        JMenuItem manage = new JMenuItem("Manage Data Sources\u2026");
        manage.addActionListener(e -> new PreferenceDialog(app, app.getFrame()).showDBConnectorEditorAction(null));
        menu.add(manage);

        menu.show(dbButton, 0, dbButton.getHeight());
    }

    // a name, with a detail in grey after it
    private static String menuText(String name, String detail) {
        return detail == null || detail.isEmpty()
                ? name
                : "<html>" + escape(name) + "&nbsp;&nbsp;<font color='gray'>" + escape(detail) + "</font></html>";
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // copies the settings of a saved data source into the DataMap, so editing the saved one later won't change it
    private void removeConnection() {
        dataMapPrefs().removeConnector();
        connectorChanged();
    }

    private void copyConnection(DBConnector saved) {
        DBConnector copy = new DBConnector();
        saved.copyTo(copy);
        dataMapPrefs().setConnector(copy);
        connectorSelected();
    }

    private void editConnection() {
        DataSourceDialog dialog = new DataSourceDialog(session, app.getFrame(), "DataMap Connection", dataMap, false);
        dialog.open();
        if (!dialog.isCanceled()) {
            dataMapPrefs().setConnector(dialog.getConnector());
            connectorSelected();
        }
    }

    /**
     * Reloads the DB schema shown in the preview.
     */
    void reload() {
        int id = ++loadId;
        this.metadata = null;
        this.loader = null;

        // an explicit reload of a DB that may have failed to load
        clearFailure(connector);

        if (connector == null || dataMap == null) {
            preview.showNoDatabase();
            filters.showRules(dataMap != null ? dataMap.getDbImport() : new DbImport());
            rulesChanged();
            return;
        }

        // DB access is deferred until the tab is shown
        if (!isShowing()) {
            loadPending = true;
            rulesChanged();
            return;
        }

        loadPending = false;
        preview.showLoading();
        DBConnector loadConnector = connector;
        String[] tableTypes = dataMap.getDbImport().getTableTypes();

        new SwingWorker<DbMetadataLoader, Void>() {

            private DbMetadata loaded;

            @Override
            protected DbMetadataLoader doInBackground() throws Exception {
                DBConnectorFactory factory = new DBConnectorFactory(app.getClassLoader());
                DatabaseFactories databaseFactories = app.createToolsInjector().getInstance(DatabaseFactories.class);

                LOGGER.info("Reading the database type and version");
                Database database = factory.makeDatabase(loadConnector, databaseFactories);
                DbMetadataLoader metadataLoader = new DbMetadataLoader(
                        database.getDataSource(),
                        database.getIntrospectionHints());
                loaded = metadataLoader.load(tableTypes);
                return metadataLoader;
            }

            @Override
            protected void done() {
                DbMetadataLoader result;
                try {
                    result = get();
                } catch (InterruptedException | ExecutionException e) {
                    loadFailed(id, loadConnector, e);
                    return;
                }

                clearFailure(loadConnector);

                if (id == loadId) {
                    loader = result;
                    metadata = loaded;
                    preview.showMetadata(metadata);
                    filters.showRules(dataMap.getDbImport());
                    rulesChanged();
                }
            }
        }.execute();
    }

    /**
     * Loads the columns of a schema, the first time one of its tables is expanded in the preview.
     */
    void loadColumns(MetaSchema schema) {
        DbMetadataLoader columnsLoader = this.loader;
        if (columnsLoader == null) {
            return;
        }

        int id = loadId;
        DBConnector loadConnector = connector;
        new SwingWorker<Void, Void>() {

            @Override
            protected Void doInBackground() throws SQLException {
                columnsLoader.loadColumns(schema);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException | ExecutionException e) {
                    loadFailed(id, loadConnector, e);
                    return;
                }

                if (id == loadId) {
                    preview.showColumns(schema);
                    rulesChanged();
                }
            }
        }.execute();
    }

    // remembers the failure even of a load that is no longer shown, so that the DB is not loaded again when shown
    private void loadFailed(int id, DBConnector failed, Exception e) {
        String error = errorMessage(e);
        clearFailure(failed);
        failures.add(new LoadFailure(failed, error));

        if (id == loadId) {
            metadata = null;
            loader = null;
            preview.showError(error);
            rulesChanged();
        }
    }

    private LoadFailure failure(DBConnector connector) {
        for (LoadFailure failure : failures) {
            if (sameDb(failure.connector(), connector)) {
                return failure;
            }
        }
        return null;
    }

    private void clearFailure(DBConnector connector) {
        failures.removeIf(f -> sameDb(f.connector(), connector));
    }

    private static String errorMessage(Exception e) {
        Throwable cause = e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e;
        Throwable root = Util.unwindException(cause);
        return root.getLocalizedMessage() != null ? root.getLocalizedMessage() : root.getClass().getName();
    }

    /**
     * Edits the filters, undoably, and updates the rules editor and the preview.
     */
    void edit(Consumer<DbImport> change) {
        edit(change, true);
    }

    /**
     * Edits the filters, undoably, and updates the preview. Rebuilds the rules editor, unless only a pattern changed.
     */
    void edit(Consumer<DbImport> change, boolean rebuildRules) {
        DbImport dbImport = dataMap.getDbImport();
        DbImport before = new DbImport(dbImport);
        change.accept(dbImport);

        app.getUndoManager().addEdit(new DbImportFiltersEdit(before, new DbImport(dbImport), dataMap, session, this));
        session.setDirty(true);

        if (rebuildRules) {
            filters.showRules(dbImport);
        }
        rulesChanged();
    }

    /**
     * Adds a rule for a DB object selected in the preview.
     *
     * @param columnOwner for a column, the include-table rule that took its table, if there's one
     */
    void addRuleFor(PreviewNode node, RuleKind kind, PatternParam columnOwner) {
        Object owner = columnOwner != null
                ? columnOwner
                : DbImportRules.narrowestContainer(dataMap.getDbImport(), node.catalog, node.schemaName());
        filters.addRule(owner, kind, literal(node.name));
    }

    // a pattern matching the name only
    static String literal(String name) {
        StringBuilder pattern = new StringBuilder();
        for (char c : name.toCharArray()) {
            if ("\\.[]{}()*+?^$|".indexOf(c) >= 0) {
                pattern.append('\\');
            }
            pattern.append(c);
        }
        return pattern.toString();
    }

    // rebuilds the filters from the rules, and shows what they decide
    private void rulesChanged() {
        try {
            config = new FiltersConfigBuilder(dataMap.getDbImport()).build();
        } catch (SQLException | PatternSyntaxException e) {
            // no SQL without a DataSource, and the rows let in only valid patterns, so this is unexpected
            throw new IllegalStateException("Can't build the DB import filters", e);
        }

        counts = metadata != null ? RuleCounts.count(metadata, config) : null;
        if (metadata != null) {
            preview.showDecisions(config, counts);
        }
        showCounts();
    }

    void showCounts() {
        filters.showCounts(counts);
    }

    void showFirstMatch(PatternParam rule) {
        preview.selectFirstMatch(rule);
    }

    void previewSelected(FilterDecision decision) {
        filters.highlight(decision);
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
