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

package org.apache.cayenne.modeler;

import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.dbsync.DbSyncModule;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.modeler.pref.dbconnector.DBConnectors;
import org.apache.cayenne.modeler.log.ModelerLogFactory;
import org.apache.cayenne.modeler.platform.UIInitializer;
import org.apache.cayenne.modeler.toolkit.filechooser.CMFileChooser;
import org.apache.cayenne.modeler.toolkit.filechooser.CMFileChooserFactory;
import org.apache.cayenne.modeler.pref.adapters.ClasspathPrefs;
import org.apache.cayenne.modeler.pref.adapters.DBConnectorsPrefs;
import org.apache.cayenne.modeler.pref.adapters.GeneralPrefs;
import org.apache.cayenne.modeler.pref.PrefsLocator;
import org.apache.cayenne.modeler.pref.PrefsManager;
import org.apache.cayenne.modeler.pref.adapters.RecentProjectsPrefs;
import org.apache.cayenne.modeler.service.action.GlobalActions;
import org.apache.cayenne.modeler.service.classloader.ModelerClassLoader;
import org.apache.cayenne.modeler.service.validator.ConfigurableProjectValidator;
import org.apache.cayenne.modeler.ui.MainFrame;
import org.apache.cayenne.modeler.ui.action.OpenProjectAction;
import org.apache.cayenne.modeler.ui.action.ShowLogConsoleAction;
import org.apache.cayenne.modeler.ui.logconsole.LogConsole;
import org.apache.cayenne.modeler.undo.CayenneUndoManager;
import org.apache.cayenne.projecttools.ProjectNodeParentGetter;
import org.apache.cayenne.projecttools.ProjectToolsModule;
import org.apache.cayenne.projecttools.ProjectSaver;
import org.apache.cayenne.projecttools.upgrade.ProjectUpgrader;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.di.spi.ModuleLoader;
import org.apache.cayenne.tools.CayenneToolsModuleProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.io.File;
import java.util.List;
import java.util.stream.Collectors;
import java.util.ArrayList;

/**
 * A main modeler application class that manages the main app frame and everything below it.
 */
public class Application {

    private static final Logger LOGGER = LoggerFactory.getLogger(Application.class);

    public static void launch(String[] args, UIInitializer platformInit) {

        platformInit.beforeSwingLaunch();

        CliArgs cli = CliArgs.parse(args);

        LOGGER.info("Starting Cayenne Modeler.");
        LOGGER.info("JRE v.{} at {}", System.getProperty("java.version"), System.getProperty("java.home"));

        Injector injector = DIBootstrap.createInjector(
                new ProjectToolsModule(),
                new DbSyncModule(),
                new ToolsModule(LOGGER));

        SwingUtilities.invokeLater(() ->
                new Application(injector, platformInit, cli).launch(cli.initialProject()));
    }

    private final Injector injector;
    private final UIInitializer platformInit;
    private final CMFileChooserFactory fileChooserFactory;
    private final ModelerClassLoader classLoader;
    private final PrefsLocator prefsLocator;
    private final PrefsManager prefsManager;
    private final ConfigurableProjectValidator projectValidator;
    private final CliArgs cli;
    private GlobalActions actionManager;
    private LogConsole logConsole;
    private MainFrame frame;
    private CayenneUndoManager undoManager;
    private DBConnectors dbConnectors;

    public Application(Injector injector, UIInitializer platformInit, CliArgs cli) {
        this.injector = injector;
        this.platformInit = platformInit;
        this.fileChooserFactory = platformInit.fileChooserFactory();
        this.cli = cli;

        this.classLoader = new ModelerClassLoader();
        this.prefsLocator = new PrefsLocator();
        this.prefsManager = new PrefsManager(prefsLocator);
        this.projectValidator = new ConfigurableProjectValidator(this);
    }


    public ModelerClassLoader getClassLoader() {
        return classLoader;
    }

    public GlobalActions getActionManager() {
        return actionManager;
    }

    public ConfigurableProjectValidator getProjectValidator() {
        return projectValidator;
    }

    public ProjectSaver getProjectSaver() {
        return injector.getInstance(ProjectSaver.class);
    }

    public ProjectLoader getProjectLoader() {
        return injector.getInstance(ProjectLoader.class);
    }

    public ProjectUpgrader getUpgradeService() {
        return injector.getInstance(ProjectUpgrader.class);
    }

    public CMFileChooser getFileChooser(Component parent, String title) {
        return fileChooserFactory.create(parent, title);
    }

    public ProjectNodeParentGetter getProjectNodeParentGetter() {
        return injector.getInstance(ProjectNodeParentGetter.class);
    }

    /**
     * Creates an injector for a tools operation (DB import, DB generation, class generation, etc.), with the tools
     * extensions auto-loaded from the current Modeler classpath, plus the additional modules, that may override the
     * standard services. A new injector should be created per operation, as the classpath may change in between.
     */
    public Injector createToolsInjector(Module... additionalModules) {
        List<Module> modules = new ArrayList<>(
                new ModuleLoader().load(CayenneToolsModuleProvider.class, getClassLoader().getClassLoader()));
        modules.add(new ProjectToolsModule());
        modules.add(new DbSyncModule());
        modules.add(new ToolsModule(LOGGER));
        modules.addAll(List.of(additionalModules));
        return DIBootstrap.createInjector(modules);
    }

    public CayenneUndoManager getUndoManager() {
        return undoManager;
    }

    public MainFrame getFrame() {
        return frame;
    }

    public LogConsole getLogConsole() {
        return logConsole;
    }

    public CliArgs getCli() {
        return cli;
    }

    public void launch(File initialProject) {

        this.actionManager = new GlobalActions(
                this,
                injector.getInstance(ProjectNodeParentGetter.class));

        this.logConsole = new LogConsole(this);
        ModelerLogFactory.setAppender(logConsole);

        getPrefsManager().runMigrations();

        this.dbConnectors = new DBConnectorsPrefs(prefsLocator.appNode(DBConnectorsPrefs.NODE)).getConnectors();

        refreshClassLoader();

        this.undoManager = new CayenneUndoManager(this);
        this.frame = new MainFrame(this);
        this.platformInit.afterFrameCreated(this);

        // open up
        frame.onStartup();

        // the dock opens the tools saved in the prefs when a project opens
        frame.getDock().register(logConsole);
        frame.getDock().register(frame.getProblemsPanel());
        frame.getDock().register(frame.getDbImportChangesPanel());
        actionManager.getAction(ShowLogConsoleAction.class).bind(frame.getDock());
        getFrame().setVisible(true);

        if (initialProject == null) {
            initialProject = initialProjectFromPreferences();
        }

        if (initialProject != null) {
            getActionManager().getAction(OpenProjectAction.class)
                    .openProject(initialProject, cli.mcpHandshakeNonce());
        }
    }

    public DBConnectors getDbConnectors() {
        return dbConnectors;
    }

    public PrefsManager getPrefsManager() {
        return prefsManager;
    }

    public PrefsLocator getPrefsLocator() {
        return prefsLocator;
    }

    /**
     * Reinitializes ModelerClassLoader from preferences.
     */
    public void refreshClassLoader() {
        List<String> values = new ClasspathPrefs(prefsLocator.appNode(ClasspathPrefs.NODE)).getEntries();
        getClassLoader().setFiles(values.stream().map(File::new).collect(Collectors.toList()));

        // TODO: get rid of thread-bound classloaders everywhere. For now, keep the EDT context ClassLoader (inherited
        //  by the background threads started from the UI) in sync with the current classpath
        ClassLoader classLoader = getClassLoader().getClassLoader();
        if (SwingUtilities.isEventDispatchThread()) {
            Thread.currentThread().setContextClassLoader(classLoader);
        } else {
            SwingUtilities.invokeLater(() -> Thread.currentThread().setContextClassLoader(classLoader));
        }
    }

    private File initialProjectFromPreferences() {

        if (new GeneralPrefs(prefsLocator.appNode(GeneralPrefs.NODE)).isAutoLoadProject()) {
            List<File> files = new RecentProjectsPrefs(prefsLocator.appNode(RecentProjectsPrefs.NODE)).getFiles();
            if (!files.isEmpty()) {
                return files.getFirst();
            }
        }

        return null;
    }
}
