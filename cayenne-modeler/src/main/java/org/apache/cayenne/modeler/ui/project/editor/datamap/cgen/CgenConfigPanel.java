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

import com.formdev.flatlaf.FlatClientProperties;
import com.jgoodies.forms.builder.PanelBuilder;
import com.jgoodies.forms.layout.CellConstraints;
import com.jgoodies.forms.layout.FormLayout;
import org.apache.cayenne.gen.CgenConfiguration;
import org.apache.cayenne.gen.CgenTemplate;
import org.apache.cayenne.gen.TemplateType;
import org.apache.cayenne.modeler.project.CgenOps;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.modeler.toolkit.checkbox.CMCheckBox;
import org.apache.cayenne.modeler.toolkit.combobox.CMUndoableComboBox;
import org.apache.cayenne.modeler.toolkit.text.CMUndoableTextField;
import org.apache.cayenne.modeler.ui.preferences.general.GeneralPrefsPanel;
import org.apache.cayenne.modeler.ui.project.editor.datamap.cgen.templateeditor.TemplateEditor;
import org.apache.cayenne.util.Util;
import org.apache.cayenne.validation.ValidationException;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;
import java.io.File;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Right-side options form of the cgen editor — output folder, advanced switches, and the
 * six template-edit buttons that launch a {@link TemplateEditor} on click.
 */
public class CgenConfigPanel extends ProjectPanel {

    static final Border CGEN_PANEL_BORDER = BorderFactory.createEmptyBorder(5, 13, 5, 13);

    private static final String INVALID_PATH_MSG =
            "An invalid path has been detected. It cannot be saved or used until it is corrected.";
    private static final String NEED_TO_SAVE_PROJECT_MSG =
            "You should save project to use relative path as an output directory.";

    private static final String DEFAULT_ENCODING = "Default";

    private final CgenPanel cgen;

    private final CMUndoableTextField outputFolder;
    private final JButton selectOutputFolder;
    private final JCheckBox pairs;
    private final JCheckBox overwrite;
    private final JCheckBox usePackagePath;
    private final JCheckBox createPropertyNames;
    private final JCheckBox pkProperties;
    private final CMUndoableTextField superPkg;
    private final CMUndoableTextField outputPattern;
    private final CMUndoableComboBox<String> encoding;
    private final JButton editSuperclassTemplateBtn;
    private final JButton editSubclassTemplateBtn;
    private final JButton editEmbeddableTemplateBtn;
    private final JButton editEmbeddableSuperTemplateBtn;
    private final JButton editDataMapTemplateBtn;
    private final JButton editDataMapSuperTemplateBtn;
    private final JLabel classTemplateTitle;
    private final JLabel superclassTemplateTitle;
    private final JLabel entityTemplateLbl;
    private final JLabel entitySuperTemplateLbl;
    private final JLabel embeddableTemplateLbl;
    private final JLabel embeddableSuperTemplateLbl;
    private final JLabel datamapTemplateLbl;
    private final JLabel datamapSuperTemplateLbl;

    private CgenConfiguration cgenConfiguration;
    private boolean isDataValid;
    private boolean isEditorOpen;

    public CgenConfigPanel(ProjectSession session, CgenPanel cgen) {
        super(session);
        this.cgen = cgen;

        this.selectOutputFolder = new JButton("…");
        this.pairs = new CMCheckBox(app.getUndoManager());
        this.overwrite = new CMCheckBox(app.getUndoManager());
        this.usePackagePath = new CMCheckBox(app.getUndoManager());
        this.createPropertyNames = new CMCheckBox(app.getUndoManager());
        this.pkProperties = new CMCheckBox(app.getUndoManager());
        this.pairs.setText("Make Pairs");
        this.overwrite.setText("Overwrite Subclasses");
        this.usePackagePath.setText("Use Package Path");
        this.createPropertyNames.setText("Create Property Names");
        this.pkProperties.setText("Create PK Properties");

        this.superPkg = new CMUndoableTextField(app.getUndoManager());
        this.outputPattern = new CMUndoableTextField(app.getUndoManager());
        this.encoding = new CMUndoableComboBox<>(app.getUndoManager());
        this.outputFolder = new CMUndoableTextField(app.getUndoManager()) {
            @Override
            public void setText(String text) {
                super.setText(text);
                boolean valid = true;
                try {
                    Paths.get(text == null ? "" : text);
                } catch (InvalidPathException e) {
                    valid = false;
                }
                updateGenerateButton(valid);
            }
        };

        this.editSubclassTemplateBtn = new JButton("Edit");
        this.editSuperclassTemplateBtn = new JButton("Edit");
        this.editEmbeddableTemplateBtn = new JButton("Edit");
        this.editEmbeddableSuperTemplateBtn = new JButton("Edit");
        this.editDataMapTemplateBtn = new JButton("Edit");
        this.editDataMapSuperTemplateBtn = new JButton("Edit");

        this.classTemplateTitle = new JLabel();
        this.superclassTemplateTitle = new JLabel("Superclass");
        this.entityTemplateLbl = new JLabel();
        this.entitySuperTemplateLbl = new JLabel();
        this.embeddableTemplateLbl = new JLabel();
        this.embeddableSuperTemplateLbl = new JLabel();
        this.datamapTemplateLbl = new JLabel();
        this.datamapSuperTemplateLbl = new JLabel();

        initLayout();
        initBindings();
    }

    public CgenPanel getCodeGeneratorController() {
        return cgen;
    }

    public void initForm(CgenConfiguration cgenConfiguration) {
        this.cgenConfiguration = cgenConfiguration;

        Path outputDir = null;
        boolean invalidOutputDir = false;
        try {
            outputDir = cgenConfiguration.outputDirectory().orElse(null);
        } catch (ValidationException e) {
            invalidOutputDir = true;
        }

        if (outputDir != null) {
            outputFolder.setText(outputDir.toString());
            applyOutputFolder(outputFolder.getText());
        } else if (invalidOutputDir) {
            // a path of another OS, shown as is for the user to fix it
            outputFolder.setText(cgenConfiguration.getDescriptor().getDestDir());
            updateGenerateButton(false);
        } else {
            // unsaved project: no project root to resolve the output path against, so there is nothing
            // to show. Leave the field empty rather than running validation on a stale value.
            outputFolder.setText("");
        }
        if (cgenConfiguration.getArtifactsGenerationMode().equalsIgnoreCase("all")) {
            cgen.setCurrentClass(cgenConfiguration.getDataMap());
            cgen.setSelected(true);
        }
        outputPattern.setText(cgenConfiguration.getOutputPattern());
        initEncoding(cgenConfiguration.getEncoding());
        pairs.setSelected(cgenConfiguration.isMakePairs());
        usePackagePath.setSelected(cgenConfiguration.isUsePkgPath());
        overwrite.setSelected(cgenConfiguration.isOverwrite());
        createPropertyNames.setSelected(cgenConfiguration.isCreatePropertyNames());
        pkProperties.setSelected(cgenConfiguration.isCreatePKProperties());
        superPkg.setText(cgenConfiguration.getSuperPkg());
        updateTemplatesLabels(cgenConfiguration);
    }

    // replaces the model, as opposed to changing the selection, to avoid firing the selection and undo events
    private void initEncoding(String selected) {
        DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
        model.addElement(DEFAULT_ENCODING);
        for (String standard : GeneralPrefsPanel.STANDARD_ENCODINGS) {
            model.addElement(standard);
        }

        boolean isDefault = selected == null || selected.isBlank();

        // keep a non-standard encoding found in the project
        if (!isDefault && model.getIndexOf(selected) < 0) {
            model.addElement(selected);
        }

        model.setSelectedItem(isDefault ? DEFAULT_ENCODING : selected);
        encoding.setModel(model);
    }

    public void updateTemplatesLabels(CgenConfiguration configuration) {
        boolean makePairs = configuration.isMakePairs();
        classTemplateTitle.setText(makePairs ? "Subclass" : "Single Class");
        superclassTemplateTitle.setEnabled(makePairs);

        updateTemplateLabel(entityTemplateLbl, configuration.getTemplate(), true);
        updateTemplateLabel(entitySuperTemplateLbl, configuration.getSuperTemplate(), makePairs);
        updateTemplateLabel(embeddableTemplateLbl, configuration.getEmbeddableTemplate(), true);
        updateTemplateLabel(embeddableSuperTemplateLbl, configuration.getEmbeddableSuperTemplate(), makePairs);
        updateTemplateLabel(datamapTemplateLbl, configuration.getDataMapTemplate(), true);
        updateTemplateLabel(datamapSuperTemplateLbl, configuration.getDataMapSuperTemplate(), makePairs);
    }

    private void updateTemplateLabel(JLabel label, CgenTemplate template, boolean used) {
        label.setText(!used ? "Not used" : TemplateType.isDefault(template.getData()) ? "Default" : "Custom");
        label.setEnabled(used);
    }

    /**
     * Locks or unlocks template-edit buttons depending on the state of the cgen panel
     * (entities/embeddables/datamap selection, MakePairs flag, and template editor window state).
     */
    public void updateTemplateEditorButtons() {
        boolean isMakePairs = pairs.isSelected();
        boolean isEntitiesSelected = cgen.isEntitiesSelected();
        boolean isEmbeddableSelected = cgen.isEmbeddableSelected();
        boolean isDataMapSelected = cgen.isDataMapSelected();

        editSubclassTemplateBtn.setEnabled(isEntitiesSelected && !isEditorOpen);
        editSuperclassTemplateBtn.setEnabled(isMakePairs && isEntitiesSelected && !isEditorOpen);

        editEmbeddableTemplateBtn.setEnabled(isEmbeddableSelected && !isEditorOpen);
        editEmbeddableSuperTemplateBtn.setEnabled(isMakePairs && isEmbeddableSelected && !isEditorOpen);

        editDataMapTemplateBtn.setEnabled(isDataMapSelected && !isEditorOpen);
        editDataMapSuperTemplateBtn.setEnabled(isMakePairs && isDataMapSelected && !isEditorOpen);

        setToolTipText(editSubclassTemplateBtn);
        setToolTipText(editSuperclassTemplateBtn);
        setToolTipText(editEmbeddableTemplateBtn);
        setToolTipText(editEmbeddableSuperTemplateBtn);
        setToolTipText(editDataMapTemplateBtn);
        setToolTipText(editDataMapSuperTemplateBtn);
    }

    public void setEditorOpen(boolean editorOpen) {
        isEditorOpen = editorOpen;
    }

    public boolean isDataValid() {
        return isDataValid;
    }

    public CMUndoableTextField getOutputFolder() {
        return outputFolder;
    }

    private void initLayout() {
        superPkg.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "<class package>.auto");
        encoding.setToolTipText("The encoding of the generated files");
        selectOutputFolder.setToolTipText("Select the output directory");

        JPanel sections = new JPanel();
        sections.setLayout(new BoxLayout(sections, BoxLayout.Y_AXIS));
        sections.setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));
        sections.add(section("Output", buildOutputForm()));
        sections.add(Box.createVerticalStrut(12));
        sections.add(section("Class Options", buildClassOptions()));
        sections.add(Box.createVerticalStrut(12));
        sections.add(section("Templates", buildTemplatesForm()));

        // keep the sections at the top instead of stretching them
        setLayout(new BorderLayout());
        add(sections, BorderLayout.NORTH);
    }

    private static JPanel section(String title, JPanel contents) {
        JPanel section = new JPanel(new BorderLayout(0, 6));
        section.add(sectionTitle(title), BorderLayout.NORTH);
        section.add(contents, BorderLayout.CENTER);
        return section;
    }

    // bold, with a line to the right edge
    private static JPanel sectionTitle(String title) {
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

    private JPanel buildOutputForm() {
        CellConstraints cc = new CellConstraints();
        PanelBuilder builder = new PanelBuilder(new FormLayout(
                "right:pref, $lcgap, fill:50dlu:grow, $ugap, right:pref, $lcgap, fill:50dlu:grow, $lcgap, pref",
                "p, $lgap, p, $lgap, p"));

        builder.addLabel("Directory:", cc.xy(1, 1));
        builder.add(outputFolder, cc.xyw(3, 1, 5));
        builder.add(selectOutputFolder, cc.xy(9, 1));

        builder.addLabel("File Pattern:", cc.xy(1, 3));
        builder.add(outputPattern, cc.xy(3, 3));
        builder.addLabel("Superclass Package:", cc.xy(5, 3));
        builder.add(superPkg, cc.xyw(7, 3, 3));

        builder.addLabel("Encoding:", cc.xy(1, 5));
        builder.add(encoding, cc.xy(3, 5));
        return builder.getPanel();
    }

    private JPanel buildClassOptions() {
        JPanel options = new JPanel(new GridLayout(0, 3, 8, 0));
        options.add(pairs);
        options.add(usePackagePath);
        options.add(createPropertyNames);
        options.add(overwrite);
        options.add(pkProperties);
        return options;
    }

    private JPanel buildTemplatesForm() {
        CellConstraints cc = new CellConstraints();
        PanelBuilder builder = new PanelBuilder(new FormLayout(
                "right:pref, $lcgap, 35dlu, $lcgap, pref, 20dlu:grow, 35dlu, $lcgap, pref, 0dlu:grow",
                "p, $lgap, p, $lgap, p, $lgap, p"));

        builder.add(classTemplateTitle, cc.xyw(3, 1, 3));
        builder.add(superclassTemplateTitle, cc.xyw(7, 1, 3));

        builder.addLabel("Entity:", cc.xy(1, 3));
        builder.add(entityTemplateLbl, cc.xy(3, 3));
        builder.add(editSubclassTemplateBtn, cc.xy(5, 3));
        builder.add(entitySuperTemplateLbl, cc.xy(7, 3));
        builder.add(editSuperclassTemplateBtn, cc.xy(9, 3));

        builder.addLabel("Embeddable:", cc.xy(1, 5));
        builder.add(embeddableTemplateLbl, cc.xy(3, 5));
        builder.add(editEmbeddableTemplateBtn, cc.xy(5, 5));
        builder.add(embeddableSuperTemplateLbl, cc.xy(7, 5));
        builder.add(editEmbeddableSuperTemplateBtn, cc.xy(9, 5));

        builder.addLabel("DataMap:", cc.xy(1, 7));
        builder.add(datamapTemplateLbl, cc.xy(3, 7));
        builder.add(editDataMapTemplateBtn, cc.xy(5, 7));
        builder.add(datamapSuperTemplateLbl, cc.xy(7, 7));
        builder.add(editDataMapSuperTemplateBtn, cc.xy(9, 7));
        return builder.getPanel();
    }

    private void initBindings() {
        superPkg.addCommitListener(text -> {
            cgenConfiguration.setSuperPkg(text);
            cgen.checkCgenConfigDirty();
        });

        outputPattern.addCommitListener(text -> {
            cgenConfiguration.setOutputPattern(text);
            cgen.checkCgenConfigDirty();
        });

        encoding.addActionListener(val -> {
            Object selected = encoding.getSelectedItem();
            cgenConfiguration.setEncoding(DEFAULT_ENCODING.equals(selected) ? null : (String) selected);
            cgen.checkCgenConfigDirty();
        });

        outputFolder.addCommitListener(this::applyOutputFolder);

        pairs.addActionListener(val -> {
            cgenConfiguration.setMakePairs(pairs.isSelected());
            if (!pairs.isSelected()) {
                setSingleclassForDefaults();
            } else {
                setSubclassForDefaults();
            }
            updateTemplateEditorButtons();
            initForm(cgenConfiguration);
            cgen.checkCgenConfigDirty();
        });

        overwrite.addActionListener(val -> {
            cgenConfiguration.setOverwrite(overwrite.isSelected());
            cgen.checkCgenConfigDirty();
        });

        createPropertyNames.addActionListener(val -> {
            cgenConfiguration.setCreatePropertyNames(createPropertyNames.isSelected());
            cgen.checkCgenConfigDirty();
        });

        usePackagePath.addActionListener(val -> {
            cgenConfiguration.setUsePkgPath(usePackagePath.isSelected());
            cgen.checkCgenConfigDirty();
        });

        pkProperties.addActionListener(val -> {
            cgenConfiguration.setCreatePKProperties(pkProperties.isSelected());
            cgen.checkCgenConfigDirty();
        });

        editSubclassTemplateBtn.addActionListener(val ->
                new TemplateEditor(app, this, TemplateType.ENTITY_SUBCLASS).open());

        editSuperclassTemplateBtn.addActionListener(val ->
                new TemplateEditor(app, this, TemplateType.ENTITY_SUPERCLASS).open());

        editEmbeddableTemplateBtn.addActionListener(val ->
                new TemplateEditor(app, this, TemplateType.EMBEDDABLE_SUBCLASS).open());

        editEmbeddableSuperTemplateBtn.addActionListener(val ->
                new TemplateEditor(app, this, TemplateType.EMBEDDABLE_SUPERCLASS).open());

        editDataMapTemplateBtn.addActionListener(val ->
                new TemplateEditor(app, this, TemplateType.DATAMAP_SUBCLASS).open());

        editDataMapSuperTemplateBtn.addActionListener(val ->
                new TemplateEditor(app, this, TemplateType.DATAMAP_SUPERCLASS).open());

        selectOutputFolder.addActionListener(e -> selectOutputFolderAction());
    }

    void applyOutputFolder(String text) {
        if (cgenConfiguration == null) {
            return;
        }
        Path path;
        try {
            path = Paths.get(text == null ? "" : text);
        } catch (InvalidPathException e) {
            updateGenerateButton(false);
            throw new ValidationException(INVALID_PATH_MSG);
        }
        if (cgenConfiguration.getRootPath() == null && !path.isAbsolute()) {
            updateGenerateButton(false);
            throw new ValidationException(NEED_TO_SAVE_PROJECT_MSG);
        }
        cgenConfiguration.setOutputDir(path);
        updateGenerateButton(true);
        cgen.checkCgenConfigDirty();
    }

    private void updateGenerateButton(boolean isDataValid) {
        this.isDataValid = isDataValid;
        cgen.updateGenerateButton();
    }

    private void setToolTipText(JButton button) {
        if (button.isEnabled()) {
            button.setToolTipText("Open template editor");
        } else {
            button.setToolTipText("At least one artefact of appropriate type must be selected." +
                    " The Make Pairs checkbox can also affect the blocking");
        }
    }

    private void setSubclassForDefaults() {
        if (TemplateType.isDefault(cgenConfiguration.getTemplate().getData())) {
            cgenConfiguration.setTemplate(TemplateType.ENTITY_SUBCLASS.defaultTemplate());
        }
        if (TemplateType.isDefault(cgenConfiguration.getEmbeddableTemplate().getData())) {
            cgenConfiguration.setEmbeddableTemplate(TemplateType.EMBEDDABLE_SUBCLASS.defaultTemplate());
        }
        if (TemplateType.isDefault(cgenConfiguration.getDataMapTemplate().getData())) {
            cgenConfiguration.setDataMapTemplate(TemplateType.DATAMAP_SUBCLASS.defaultTemplate());
        }
    }

    private void setSingleclassForDefaults() {
        if (TemplateType.isDefault(cgenConfiguration.getTemplate().getData())) {
            cgenConfiguration.setTemplate(TemplateType.ENTITY_SINGLE_CLASS.defaultTemplate());
        }
        if (TemplateType.isDefault(cgenConfiguration.getEmbeddableTemplate().getData())) {
            cgenConfiguration.setEmbeddableTemplate(TemplateType.EMBEDDABLE_SINGLE_CLASS.defaultTemplate());
        }
        if (TemplateType.isDefault(cgenConfiguration.getDataMapTemplate().getData())) {
            cgenConfiguration.setDataMapTemplate(TemplateType.DATAMAP_SINGLE_CLASS.defaultTemplate());
        }
    }

    private void selectOutputFolderAction() {
        String currentDir = outputFolder.getText();
        File initialDir = !Util.isEmptyString(currentDir)
                ? new File(currentDir)
                : CgenOps.baseDir(session).map(Path::toFile).orElse(null);

        File selected = app.getFileChooser(this, "Select Output Folder").openDir(initialDir);
        if (selected != null) {
            String path = selected.getAbsolutePath();
            outputFolder.setText(path);
            applyOutputFolder(path);
        }
    }
}
