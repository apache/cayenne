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

package org.apache.cayenne.modeler.ui.project.editor.datamap.cgen;

import com.jgoodies.forms.builder.PanelBuilder;
import com.jgoodies.forms.layout.CellConstraints;
import com.jgoodies.forms.layout.FormLayout;
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.project.BaseProjectNodeVisitor;
import org.apache.cayenne.project.ProjectNode;
import org.apache.cayenne.project.ProjectNodeVisitor;
import org.apache.cayenne.gen.CgenConfigList;
import org.apache.cayenne.gen.CgenConfiguration;
import org.apache.cayenne.gen.ClassGenerationAction;
import org.apache.cayenne.gen.ClassGenerationActionFactory;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.Entity;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.modeler.event.model.DataMapEvent;
import org.apache.cayenne.modeler.event.model.DataMapListener;
import org.apache.cayenne.modeler.event.model.EmbeddableEvent;
import org.apache.cayenne.modeler.event.model.EmbeddableListener;
import org.apache.cayenne.modeler.event.model.ObjEntityEvent;
import org.apache.cayenne.modeler.event.model.ObjEntityListener;
import org.apache.cayenne.modeler.event.model.ProjectAfterSaveEvent;
import org.apache.cayenne.modeler.pref.adapters.SplitPanePrefs;
import org.apache.cayenne.modeler.project.CgenOps;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.ui.confirmremove.ConfirmRemoveDialog;
import org.apache.cayenne.validation.ValidationException;
import org.apache.cayenne.validation.ValidationFailure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.helpers.NOPLogger;

import javax.swing.*;
import java.awt.*;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Editor panel for code generation. Top bar holds a configuration picker + Generate button;
 * the body splits into the per-class artefact selector (left) and the cgen options form (right).
 * Subscribes to project events to keep its model snapshot in sync with mapping edits.
 */
public class CgenPanel extends ProjectPanel implements ObjEntityListener, EmbeddableListener, DataMapListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(CgenPanel.class);

    private final Set<ProjectNode> classes;
    private final SelectionModel selectionModel;
    private final CgenArtifactSelectorPanel classesSelector;
    private final CgenConfigPanel cgenConfigPanel;

    private final JButton generateButton;
    private final JButton configButton;

    private CgenConfigList cgenConfigList;
    // shown for a DataMap with no stored configuration, and stored in it once edited
    private CgenConfiguration defaultConfiguration;
    private Object currentClass;
    private CgenConfiguration configuration;

    private boolean initFromModel;

    public CgenPanel(ProjectSession session) {
        super(session);

        this.classes = new TreeSet<>(
                Comparator.comparing((ProjectNode o) -> o.acceptVisitor(TYPE_GETTER))
                        .thenComparing(o -> o.acceptVisitor(NAME_GETTER))
        );
        this.selectionModel = new SelectionModel();

        this.generateButton = new JButton("Generate");
        this.generateButton.setIcon(IconFactory.buildIcon("icon-gen_java.png"));
        this.generateButton.setEnabled(false);
        this.configButton = GlyphButtons.dropDown(new JButton());

        this.cgenConfigPanel = new CgenConfigPanel(session, this);
        this.classesSelector = new CgenArtifactSelectorPanel(this);

        initLayout();
        initBindings();
        initListeners();

        session.addDataMapDisplayListener(e -> {
            DataMap map = e.getDataMap();
            if (map != null) {
                initFromModel(map);
            }
        });
    }

    public CgenConfiguration getConfiguration() {
        return configuration;
    }

    public CgenConfigPanel getStandardModeController() {
        return cgenConfigPanel;
    }

    public Set<?> getClasses() {
        return classes;
    }

    public boolean isSelected() {
        return selectionModel.isSelected(currentClass);
    }

    public boolean isSelected(Object item) {
        return selectionModel.isSelected(item);
    }

    public void setSelected(boolean selectedFlag) {
        if (currentClass instanceof DataMap) {
            updateArtifactGenerationMode(selectedFlag);
        }
        selectionModel.setSelected(currentClass, selectedFlag);
    }

    public void setSelected(Object item, boolean selectedFlag) {
        if (item instanceof DataMap) {
            updateArtifactGenerationMode(selectedFlag);
        }
        selectionModel.setSelected(item, selectedFlag);
    }

    /**
     * Returns the code generation problem of a class with the given name, as shown in the class list, or null if the
     * class is valid.
     */
    public ValidationFailure getProblem(String name) {
        return classesSelector.getProblem(name);
    }

    public void setCurrentClass(Object currentClass) {
        this.currentClass = currentClass;
    }

    public int getSelectedEntitiesSize() {
        return selectionModel.getSelectedEntitiesCount();
    }

    public boolean isEntitiesSelected() {
        return selectionModel.getSelectedEntitiesCount() > 0;
    }

    public boolean isEmbeddableSelected() {
        return selectionModel.getSelecetedEmbeddablesCount() > 0;
    }

    public int getSelectedEmbeddablesSize() {
        return selectionModel.getSelecetedEmbeddablesCount();
    }

    public boolean isDataMapSelected() {
        return selectionModel.getSelectedDataMapsCount() > 0;
    }

    public boolean isInitFromModel() {
        return initFromModel;
    }

    public void setInitFromModel(boolean initFromModel) {
        this.initFromModel = initFromModel;
    }

    public boolean updateSelection(Predicate<ProjectNode> predicate) {
        boolean modified = selectionModel.updateSelection(predicate, classes);

        for (ProjectNode classObj : classes) {
            if (classObj instanceof DataMap) {
                boolean selected = predicate.test(classObj);
                updateArtifactGenerationMode(selected);
            }
        }
        return modified;
    }

    public void updateGenerateButton() {
        boolean isOutputPathValid = cgenConfigPanel.isDataValid();
        generateButton.setEnabled(!selectionModel.isModelEmpty() && isOutputPathValid);
    }

    public void updateSelectedEntities() {
        updateEntities();
        updateEmbeddables();
    }

    /**
     * Called when the configuration is edited, storing the default configuration in the DataMap.
     */
    public void checkCgenConfigDirty() {
        if (initFromModel || configuration == null) {
            return;
        }

        // the edited configuration belongs to the DataMap of the panel, that may not be the selected one
        if (cgenConfigList.isEmpty()) {
            cgenConfigList.add(configuration);
        }

        session.setDirty(true);
    }

    // the configuration follows a mapping change, that doesn't make the default configuration an edited one
    private void mappingChanged() {
        if (!initFromModel && configuration != null && !cgenConfigList.isEmpty()) {
            session.setDirty(true);
        }
    }

    // the configurations for an action that changes them, with the shown default configuration stored first
    private CgenConfigList editedConfigList() {
        checkCgenConfigDirty();
        return cgenConfigList;
    }

    public void initFromModel(DataMap map) {
        initFromModel = true;
        prepareClasses(map);
        initCgenConfigurations(map);
        setConfiguration(configNames().getFirst());
        cgenConfigPanel.initForm(configuration);
        classesSelector.validate(classes);
        classesSelector.startup();
        initFromModel = false;
    }

    /**
     * Builds a class generator for provided selections.
     */
    private void setConfiguration(String selectedConfig) {
        configuration = cgenConfigList.getByName(selectedConfig);
        updateConfigButton(selectedConfig);
        if (configuration != null) {
            // Refresh entityArtifacts from the DataMap so any entities added since the config
            // was last loaded (e.g. by a dbimport run) are treated as included by default.
            configuration.resolveExcludedEntities();
            configuration.resolveExcludedEmbeddables();
            addToSelectedEntities(configuration.getEntities());
            addToSelectedEmbeddables(configuration.getEmbeddables());
            return;
        }

        if (defaultConfiguration == null) {
            defaultConfiguration = CgenOps.createDefaultCgenConfiguration(session.getSelectedDataMap(), session);
        }
        configuration = defaultConfiguration;
        DataMap dataMap = configuration.getDataMap();
        addToSelectedEntities(dataMap.getObjEntities()
                .stream()
                .map(Entity::getName)
                .collect(Collectors.toList()));
        addToSelectedEmbeddables(dataMap.getEmbeddables()
                .stream()
                .map(Embeddable::getClassName)
                .collect(Collectors.toList()));
    }

    private void initLayout() {
        setLayout(new BorderLayout());

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        JScrollPane scrollPane = new JScrollPane(
                cgenConfigPanel,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setPreferredSize(new Dimension(150, 400));

        splitPane.setRightComponent(scrollPane);
        splitPane.setLeftComponent(classesSelector);
        new SplitPanePrefs(app.getPrefsManager().uiNode("cgen/splitPane")).bind(splitPane, -1);

        JPanel topPanel = new JPanel(new BorderLayout());
        topPanel.add(buildConfigurationsPanel(), BorderLayout.WEST);
        topPanel.add(buildGeneratePanel(), BorderLayout.EAST);
        topPanel.setBorder(CgenConfigPanel.CGEN_PANEL_BORDER);

        add(topPanel, BorderLayout.NORTH);
        add(splitPane, BorderLayout.CENTER);
    }

    private JPanel buildConfigurationsPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        panel.add(new JLabel("Cgen Configuration:"));
        panel.add(configButton);
        return panel;
    }

    private JPanel buildGeneratePanel() {
        FormLayout layout = new FormLayout("60dlu", "p");
        PanelBuilder builder = new PanelBuilder(layout);
        CellConstraints cc = new CellConstraints();
        builder.add(generateButton, cc.xy(1, 1));
        return builder.getPanel();
    }

    // the names to choose from, with the default configuration shown for a DataMap with none stored
    private List<String> configNames() {
        return cgenConfigList.isEmpty() ? List.of(defaultConfiguration.getName()) : cgenConfigList.getNames();
    }

    private void updateConfigButton(String name) {
        configButton.setText(name);
        configButton.setToolTipText("The class generation configuration of the DataMap");
    }

    private void showConfigMenu() {
        JPopupMenu menu = new JPopupMenu();

        List<String> names = configNames();
        for (String name : names) {
            JCheckBoxMenuItem item = new JCheckBoxMenuItem(name, name.equals(configuration.getName()));
            item.addActionListener(e -> selectConfiguration(name));
            menu.add(item);
        }

        menu.addSeparator();

        JMenuItem add = new JMenuItem("New Configuration");
        add.setToolTipText("Add a configuration with the default settings");
        add.addActionListener(e -> addConfiguration());
        menu.add(add);

        JMenuItem rename = new JMenuItem("Rename…");
        rename.addActionListener(e -> renameConfiguration());
        menu.add(rename);

        // the last configuration can't be removed
        JMenuItem remove = new JMenuItem("Remove…");
        remove.setEnabled(names.size() > 1);
        remove.addActionListener(e -> removeConfiguration());
        menu.add(remove);

        menu.show(configButton, 0, configButton.getHeight());
    }

    private void selectConfiguration(String name) {
        if (name.equals(configuration.getName())) {
            return;
        }

        // showing another configuration doesn't change it
        initFromModel = true;
        try {
            selectionModel.clearAll();
            setConfiguration(name);
            cgenConfigPanel.initForm(configuration);
            classesSelector.validate(classes);
            classesSelector.refresh();
        } finally {
            initFromModel = false;
        }
    }

    private void addConfiguration() {
        CgenConfigList configs = editedConfigList();
        CgenConfiguration added = CgenOps.createDefaultCgenConfiguration(configuration.getDataMap(), session);
        added.setName(CgenOps.createUniqueConfigName(configs));
        configs.add(added);
        selectConfiguration(added.getName());
    }

    private void renameConfiguration() {
        String name = (String) JOptionPane.showInputDialog(app.getFrame(), "New configuration name:",
                "Rename Cgen Configuration", JOptionPane.PLAIN_MESSAGE, null, null, configuration.getName());
        if (name == null || name.equals(configuration.getName())) {
            return;
        }

        if (name.isEmpty() || cgenConfigList.isExist(name)) {
            JOptionPane.showMessageDialog(app.getFrame(), "Can't rename the configuration, the name is empty or taken");
            return;
        }

        // stores the shown default configuration before renaming it
        editedConfigList();
        configuration.setName(name);
        updateConfigButton(name);
    }

    private void removeConfiguration() {
        if (new ConfirmRemoveDialog(app, true).shouldDelete("Cgen Configuration", configuration.getName())) {
            CgenConfigList configs = editedConfigList();
            configs.removeByName(configuration.getName());
            selectConfiguration(configs.getNames().getFirst());
        }
    }

    private void initCgenConfigurations(DataMap dataMap) {
        cgenConfigList = new CgenConfigList(dataMap);

        // not stored in the DataMap until edited, so that just showing it doesn't change the DataMap
        defaultConfiguration = cgenConfigList.isEmpty()
                ? CgenOps.createDefaultCgenConfiguration(dataMap, session)
                : null;
    }

    private void initListeners() {
        session.addObjEntityListener(this);
        session.addEmbeddableListener(this);
        session.addDataMapListener(this);
        session.addProjectSavedListener(this::onProjectSaved);
    }

    private void initBindings() {
        generateButton.addActionListener(e -> generateAction());
        configButton.addActionListener(e -> showConfigMenu());
        generatorSelectedAction();
    }

    private void generatorSelectedAction() {
        classesSelector.validate(classes);
        updateSelection(defaultPredicate);
        classesSelector.classSelectedAction();
    }

    private void generateAction() {
        ClassGenerationAction generator = session.app()
                .createToolsInjector()
                .getInstance(ClassGenerationActionFactory.class)
                .createAction(configuration, NOPLogger.NOP_LOGGER);
        CgenOps.applyPreferences(generator, session);

        try {
            generator.prepareArtifacts();
            generator.execute();
            app.getFrame().showSuccess("Classes generated", "“" + configuration.getDataMap().getName() + "”");
        } catch (CayenneRuntimeException e) {
            LOGGER.error("Error generating classes", e);
            JOptionPane.showMessageDialog(this, "Error generating classes - " + e.getUnlabeledMessage());
        } catch (Exception e) {
            LOGGER.error("Error generating classes", e);
            JOptionPane.showMessageDialog(this, "Error generating classes - " + e.getMessage());
        }
    }

    private void prepareClasses(DataMap dataMap) {
        classes.clear();
        classes.add(dataMap);
        classes.addAll(dataMap.getObjEntities());
        classes.addAll(dataMap.getEmbeddables());
        selectionModel.initCollectionsForSelection(dataMap);
    }

    private void updateArtifactGenerationMode(boolean selected) {
        configuration.setArtifactsGenerationMode(selected ? "all" : "entity");
        checkCgenConfigDirty();
    }

    private void updateEntities() {
        if (configuration != null) {
            configuration.getEntities().clear();
            for (ObjEntity entity : selectionModel.getSelectedEntities(classes)) {
                configuration.loadEntity(entity);
            }
            // Keep excludedEntityArtifacts in sync so XML serialization stays correct
            Collection<String> excluded = configuration.getExcludedEntityArtifacts();
            excluded.clear();
            DataMap dataMap = configuration.getDataMap();
            if (dataMap != null) {
                Set<String> selected = configuration.getEntities();
                dataMap.getObjEntities().stream()
                        .map(ObjEntity::getName)
                        .filter(name -> !selected.contains(name))
                        .forEach(excluded::add);
            }
        }
        checkCgenConfigDirty();
    }

    private void updateEmbeddables() {
        if (configuration != null) {
            configuration.getEmbeddables().clear();
            for (Embeddable embeddable : selectionModel.getSelectedEmbeddables(classes)) {
                configuration.loadEmbeddable(embeddable);
            }
            // Keep excludedEmbeddableArtifacts in sync so XML serialization stays correct
            Collection<String> excluded = configuration.getExcludedEmbeddableArtifacts();
            excluded.clear();
            DataMap dataMap = configuration.getDataMap();
            if (dataMap != null) {
                Set<String> selected = configuration.getEmbeddables();
                dataMap.getEmbeddables().stream()
                        .map(Embeddable::getClassName)
                        .filter(name -> !selected.contains(name))
                        .forEach(excluded::add);
            }
        }
        checkCgenConfigDirty();
    }

    private void addToSelectedEntities(Collection<String> entities) {
        selectionModel.addSelectedEntities(entities);
        updateEntities();
    }

    private void addEntity(DataMap dataMap, ObjEntity objEntity) {
        prepareClasses(dataMap);
        selectionModel.addSelectedEntity(objEntity.getName());
        if (configuration != null) {
            configuration.loadEntity(objEntity);
        }
        mappingChanged();
    }

    private void addToSelectedEmbeddables(Collection<String> embeddables) {
        selectionModel.addSelectedEmbeddables(embeddables);
        updateEmbeddables();
    }

    @Override
    public void objEntityChanged(ObjEntityEvent e) {
        String oldName = e.getOldName();
        ObjEntity entity = e.getEntity();
        String newName = entity.getName();
        if (oldName == null || oldName.equals(newName)) {
            return;
        }
        selectionModel.renameSelectedEntity(entity.getDataMap(), oldName, newName);
        if (configuration != null) {
            if (configuration.getEntities().remove(oldName)) {
                configuration.getEntities().add(newName);
            }
        }
        mappingChanged();
    }

    @Override
    public void objEntityAdded(ObjEntityEvent e) {
        addEntity(e.getEntity().getDataMap(), e.getEntity());
    }

    @Override
    public void objEntityRemoved(ObjEntityEvent e) {
        selectionModel.removeFromSelectedEntities(e.getEntity());
        if (configuration != null) {
            configuration.getEntities().remove(e.getEntity().getName());
        }
        mappingChanged();
    }

    @Override
    public void embeddableChanged(EmbeddableEvent e, DataMap map) {
        String oldClassName = e.getOldName();
        Embeddable embeddable = e.getEmbeddable();
        String newClassName = embeddable.getClassName();
        if (oldClassName == null || oldClassName.equals(newClassName)) {
            return;
        }
        selectionModel.renameSelectedEmbeddable(map, oldClassName, newClassName);
        if (configuration != null) {
            if (configuration.getEmbeddables().remove(oldClassName)) {
                configuration.getEmbeddables().add(newClassName);
            }
        }
        mappingChanged();
    }

    @Override
    public void embeddableAdded(EmbeddableEvent e, DataMap map) {
        prepareClasses(map);
        Embeddable embeddable = e.getEmbeddable();
        selectionModel.addSelectedEmbeddable(embeddable.getClassName());
        if (configuration != null) {
            configuration.loadEmbeddable(embeddable);
        }
        mappingChanged();
    }

    @Override
    public void embeddableRemoved(EmbeddableEvent e, DataMap map) {
        selectionModel.removeFromSelectedEmbeddables(e.getEmbeddable());
        if (configuration != null) {
            configuration.getEmbeddables().remove(e.getEmbeddable().getClassName());
        }
        mappingChanged();
    }

    @Override
    public void dataMapChanged(DataMapEvent e) {
    }

    @Override
    public void dataMapAdded(DataMapEvent e) {
        // DbImportProjectSaver fires a pair of REMOVE / ADD events after merging new entities into a DataMap.
        // Re-initialize the panel so newly imported entities appear as included.
        DataMap map = e.getDataMap();
        if (map != null && configuration != null && map == configuration.getDataMap()) {
            initFromModel(map);
        }
    }

    @Override
    public void dataMapRemoved(DataMapEvent e) {
    }

    /**
     * Update cgen path on project save when no path is already set manually.
     */
    private void onProjectSaved(ProjectAfterSaveEvent e) {
        if (cgenConfigPanel != null && configuration != null) {
            try {
                cgenConfigPanel.getOutputFolder()
                        .setText(configuration.outputDirectory().map(Path::toString).orElse(""));
            } catch (ValidationException ex) {
                // an invalid path is not changed by saving, and stays shown as is
            }
        }
    }

    private final Predicate<ProjectNode> defaultPredicate = o -> o.acceptVisitor(new BaseProjectNodeVisitor<Boolean>() {
        @Override
        public Boolean visitDataMap(DataMap dataMap) {
            return false;
        }

        @Override
        public Boolean visitObjEntity(ObjEntity entity) {
            return classesSelector.getProblem(entity.getName()) == null;
        }

        @Override
        public Boolean visitEmbeddable(Embeddable embeddable) {
            return classesSelector.getProblem(embeddable.getClassName()) == null;
        }
    });

    private static final ProjectNodeVisitor<Integer> TYPE_GETTER = new BaseProjectNodeVisitor<>() {
        @Override
        public Integer visitDataMap(DataMap dataMap) { return 10; }
        @Override
        public Integer visitObjEntity(ObjEntity entity) { return 20; }
        @Override
        public Integer visitEmbeddable(Embeddable embeddable) { return 30; }
    };

    private static final ProjectNodeVisitor<String> NAME_GETTER = new BaseProjectNodeVisitor<>() {
        @Override
        public String visitDataMap(DataMap dataMap) { return dataMap.getName(); }
        @Override
        public String visitEmbeddable(Embeddable embeddable) { return embeddable.getClassName(); }
        @Override
        public String visitObjEntity(ObjEntity entity) { return entity.getName(); }
    };
}
