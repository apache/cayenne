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
package org.apache.cayenne.modeler.ui.project.editor.objentity.properties;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.projecttools.validation.Inspection;
import org.apache.cayenne.modeler.ui.project.validator.TableProblems;
import org.apache.cayenne.modeler.event.display.ObjAttributeDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.ObjEntityDisplayListener;
import org.apache.cayenne.modeler.event.display.TablePopupHandler;
import org.apache.cayenne.modeler.event.model.ObjAttributeEvent;
import org.apache.cayenne.modeler.event.model.ObjAttributeListener;
import org.apache.cayenne.modeler.event.model.ObjEntityEvent;
import org.apache.cayenne.modeler.event.model.ObjEntityListener;
import org.apache.cayenne.modeler.event.model.ProjectBeforeSaveEvent;
import org.apache.cayenne.modeler.event.model.ProjectBeforeSaveListener;
import org.apache.cayenne.modeler.toolkit.table.BooleanTableCellRenderer;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.modeler.pref.adapters.CMTablePrefs;
import org.apache.cayenne.modeler.project.ObjEntityOps;
import org.apache.cayenne.modeler.service.action.GlobalActions;
import org.apache.cayenne.modeler.toolkit.combobox.AutoCompletion;
import org.apache.cayenne.modeler.toolkit.combobox.CMComboBox;
import org.apache.cayenne.modeler.toolkit.combobox.CMAutoCompleteComboBoxCellEditor;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.toolkit.table.CMTable;
import org.apache.cayenne.modeler.toolkit.table.CMTableModel;
import org.apache.cayenne.modeler.toolkit.table.CMTablePanel;
import org.apache.cayenne.modeler.ui.action.CopyAttributeRelationshipAction;
import org.apache.cayenne.modeler.ui.action.CutAttributeRelationshipAction;
import org.apache.cayenne.modeler.ui.action.ObjEntityToSuperEntityAction;
import org.apache.cayenne.modeler.ui.action.PasteAction;
import org.apache.cayenne.modeler.ui.action.RemoveAttributeRelationshipAction;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.ui.project.editor.objentity.attrinfo.ObjAttributeInfoDialog;
import org.apache.cayenne.modeler.toolkit.valuetype.ValueTypes;

import javax.swing.*;
import javax.swing.event.ListSelectionEvent;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;


/**
 * Detail view of the ObjEntity attributes.
 */
public class ObjAttributePanel extends ProjectPanel implements ObjEntityDisplayListener, ObjEntityListener, ObjAttributeListener, ProjectBeforeSaveListener {

    private static final ImageIcon INHERITANCE_ICON = IconFactory.buildIcon("icon-inheritance.png");

    private final ObjEntityPropertiesView parentPanel;
    private final CMTable table;
    private final JMenuItem editMenu;

    public ObjAttributePanel(ProjectSession session, ObjEntityPropertiesView parentPanel) {
        super(session);
        this.parentPanel = parentPanel;
        this.table = new CMTable();
        TableProblems.install(table, session);
        this.editMenu = new JMenuItem("Edit Attribute", IconFactory.buildIcon("icon-edit.png"));
        initLayout();
        initBindings();
    }

    private void initLayout() {
        setLayout(new BorderLayout());

        GlobalActions globalActions = app.getActionManager();

        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setDefaultRenderer(String.class, new CellRenderer());
        table.setDefaultRenderer(Boolean.class,
                new BooleanTableCellRenderer(table.getDefaultRenderer(Boolean.class)));

        JPopupMenu popup = new JPopupMenu();
        popup.add(editMenu);
        popup.add(globalActions.getAction(RemoveAttributeRelationshipAction.class).buildMenu());
        popup.addSeparator();
        popup.add(globalActions.getAction(CutAttributeRelationshipAction.class).buildMenu());
        popup.add(globalActions.getAction(CopyAttributeRelationshipAction.class).buildMenu());
        popup.add(globalActions.getAction(PasteAction.class).buildMenu());

        TablePopupHandler.install(table, popup);
        add(new CMTablePanel(table), BorderLayout.CENTER);
    }

    private void initBindings() {
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                int row = table.rowAtPoint(e.getPoint());
                int col = table.columnAtPoint(e.getPoint());
                ObjAttribute objAttribute = ((ObjAttributeTableModel) table.getModel()).getAttribute(row);
                int columnFromModel = table.getColumnModel().getColumn(col).getModelIndex();
                if (row >= 0 && columnFromModel == ObjAttributeTableModel.OBJ_ATTRIBUTE) {
                    if (objAttribute.isInherited()) {
                        TableCellRenderer renderer = table.getCellRenderer(row, col);
                        Rectangle rectangle = table.getCellRect(row, col, false);
                        ((CellRenderer) renderer).mouseClicked(e, rectangle.x);
                    }
                }
            }
        });

        editMenu.addActionListener(this::edit);

        session.addObjEntityDisplayListener(this);
        session.addObjEntityListener(this);
        session.addObjAttributeListener(this);

        table.getSelectionModel().addListSelectionListener(this::valueChanged);

        app.getActionManager().setupCutCopyPaste(
                table,
                CutAttributeRelationshipAction.class,
                CopyAttributeRelationshipAction.class);
    }

    public CMTable getTable() {
        return table;
    }

    public void initComboBoxes() {
        List<String> embeddableNames = new ArrayList<>();
        List<String> typeNames = new ArrayList<>();

        for (DataMap dataMap : session.project().getDataMaps()) {
            for (Embeddable emb : dataMap.getEmbeddables()) {
                embeddableNames.add(emb.getClassName());
            }
        }

        String[] registeredTypes = ValueTypes.getTypes();
        Collections.addAll(typeNames, registeredTypes);
        typeNames.addAll(embeddableNames);

        TableColumn typeColumn = table.getColumnModel().getColumn(ObjAttributeTableModel.OBJ_ATTRIBUTE_TYPE);

        JComboBox<String> javaTypesCombo = new CMComboBox<>(typeNames);
        AutoCompletion.enable(javaTypesCombo, false, true, session::getSelectedDataMap);
        typeColumn.setCellEditor(new CMAutoCompleteComboBoxCellEditor(javaTypesCombo));
    }

    /**
     * Selects a specified attribute.
     */
    public void selectAttributes(ObjAttribute[] attrs) {
        ObjAttributeTableModel model = (ObjAttributeTableModel) table.getModel();

        List<ObjAttribute> listAttrs = model.getObjectList();
        int[] newSel = new int[attrs.length];

        parentPanel.updateActions(attrs);

        // search for attributes to select from attributes that model has
        for (int i = 0; i < attrs.length; i++) {
            for (int j = 0; j < listAttrs.size(); j++) {
                // an inherited attribute is a new copy each time it is read, so it matches by name
                ObjAttribute listed = listAttrs.get(j);
                if (listed == attrs[i]
                        || listed.isInherited() && Objects.equals(listed.getName(), attrs[i].getName())) {
                    newSel[i] = j;
                    break;
                }
            }
        }

        table.select(newSel);

        parentPanel.rebindEditButton(attrs.length > 0, "Edit Attribute", this::edit);
    }

    public void objAttributeChanged(ObjAttributeEvent e) {
        ObjAttributeTableModel model = (ObjAttributeTableModel) table.getModel();

        model.fireTableDataChanged();

        int ind = -1;
        List<ObjAttribute> list = model.getObjectList();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == e.getAttribute()) {
                ind = i;
            }
        }

        table.select(ind);
        if (e.getOldName() != null) {
            removeDuplicateAttribute(e);
        }
    }

    public void objAttributeAdded(ObjAttributeEvent e) {
        ObjAttributeTableModel model = (ObjAttributeTableModel) table.getModel();

        model.addRow(e.getAttribute());
        model.fireTableDataChanged();

        int ind = -1;
        List<ObjAttribute> list = model.getObjectList();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == e.getAttribute()) {
                ind = i;
            }
        }

        table.select(ind);
    }

    public void objAttributeRemoved(ObjAttributeEvent e) {
        ObjAttributeTableModel model = (ObjAttributeTableModel) table.getModel();
        int ind = -1;
        List<ObjAttribute> list = model.getObjectList();

        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == e.getAttribute()) {
                ind = i;
            }
        }

        if (ind >= 0) {
            model.removeRow(list.get(ind));
            model.fireTableDataChanged();
            table.select(ind);
        }
    }

    public void removeDuplicateAttribute(ObjAttributeEvent e) {
        Collection<ObjEntity> objEntities = ObjEntityOps.subentities(e.getEntity());

        for (ObjEntity objEntity : objEntities) {
            if (objEntity.getDeclaredAttribute(e.getAttribute().getName()) != null) {

                JOptionPane pane = new JOptionPane(
                        String.format("'%s' and '%s' can't both have attribute '%s'. " +
                                        "Would you like to delete this attribute from the '%s'?",
                                objEntity.getName(), e.getEntity().getName(), e.getAttribute().getName(), objEntity.getName()),
                        JOptionPane.QUESTION_MESSAGE,
                        JOptionPane.YES_NO_OPTION);

                JDialog dialog = pane.createDialog(app.getFrame(), "Confirm Remove");
                dialog.setVisible(true);

                boolean shouldDelete;
                Object selectedValue = pane.getValue();
                shouldDelete = selectedValue != null && selectedValue.equals(JOptionPane.YES_OPTION);
                if (shouldDelete) {
                    objEntity.removeAttribute(e.getAttribute().getName());
                    objEntity.removeAttributeOverride(e.getAttribute().getName());
                }
            }
        }
    }

    public void objEntitySelected(ObjEntityDisplayEvent e) {
        if (e.getSource() == this) {
            return;
        }

        ObjEntity entity = e.getEntity();

        // Important: process event even if this is the same entity,
        // since the inheritance structure might have changed
        if (entity != null) {
            rebuildTable(entity);
        }

        // if an entity was selected on a tree,
        // unselect currently selected row
        if (e.isUnselectAttributes()) {
            table.clearSelection();
        }
    }

    protected void rebuildTable(ObjEntity entity) {
        if (table.getEditingRow() != -1 && table.getEditingColumn() != -1) {
            TableCellEditor cellEditor = table.getCellEditor(table.getEditingRow(), table.getEditingColumn());
            cellEditor.stopCellEditing();
        }
        ObjAttributeTableModel model = new ObjAttributeTableModel(entity, session, this);
        table.setModel(model);
        table.setRowHeight(25);
        table.setRowMargin(3);
        setUpTableStructure();
    }

    private void setUpTableStructure() {
        Map<Integer, Integer> minSizes = new HashMap<>();
        minSizes.put(ObjAttributeTableModel.OBJ_ATTRIBUTE, 150);

        initComboBoxes();

        table.getColumnModel().getColumn(ObjAttributeTableModel.DB_ATTRIBUTE).setCellRenderer(new DbAttributePathComboBoxRenderer());
        table.getColumnModel().getColumn(ObjAttributeTableModel.DB_ATTRIBUTE).setCellEditor(new DbAttributePathComboBoxEditor(session::getSelectedDataMap));

        new CMTablePrefs(app.getPrefsManager().uiNode("objEntity/attributeTable"))
                .bind(table, minSizes, ObjAttributeTableModel.OBJ_ATTRIBUTE);
    }

    /**
     * Refreshes attributes view for the updated entity
     */
    public void objEntityChanged(ObjEntityEvent e) {
        if (e.getSource() == this) {
            return;
        }

        if (!(table.getModel() instanceof ObjAttributeTableModel model)) {
            // probably means this panel hasn't been loaded yet...
            return;
        }

        if (model.getDbEntity() != e.getEntity().getDbEntity()) {
            model.resetDbEntity();
            setUpTableStructure();
        }
    }

    public void objEntityAdded(ObjEntityEvent e) {
        if (e.getSource() == this) {
            return;
        }

        this.rebuildTable(e.getEntity());
    }

    public void objEntityRemoved(ObjEntityEvent e) {
    }

    // custom renderer used for inherited attributes highlighting
    final class CellRenderer extends DefaultTableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(
                JTable table,
                Object value,
                boolean isSelected,
                boolean hasFocus,
                int row,
                int column) {

            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);

            ObjAttributeTableModel model = (ObjAttributeTableModel) table.getModel();
            column = table.getColumnModel().getColumn(column).getModelIndex();
            ObjAttribute attribute = model.getAttribute(row);

            if (!model.isCellEditable(row, column)) {
                setForeground(isSelected ? table.getSelectionForeground() : Color.GRAY);
            } else {
                setForeground(isSelected && !hasFocus ? table.getSelectionForeground() : table.getForeground());
            }

            setIcon(null);

            if (attribute.isInherited()) {
                Font font = getFont();
                Font newFont = font.deriveFont(Font.ITALIC);
                setFont(newFont);
                if (column == ObjAttributeTableModel.OBJ_ATTRIBUTE) {
                    setIcon(INHERITANCE_ICON);
                }
            }

            setFont(UIManager.getFont("Label.font"));
            setBorder(BorderFactory.createEmptyBorder(0, 5, 0, 0));

            return this;
        }

        public void mouseClicked(MouseEvent event, int x) {
            Point point = event.getPoint();
            if (point.x - x <= INHERITANCE_ICON.getIconWidth()) {
                GlobalActions globalActions = app.getActionManager();
                globalActions.getAction(ObjEntityToSuperEntityAction.class).performAction(null);
            }
        }
    }

    private void resetTableModel() {
        CMTableModel model = table.getCayenneModel();
        if (model != null && !model.isValid()) {
            model.resetModel();
            model.fireTableDataChanged();
        }
    }

    @Override
    public void projectWillBeSaved(ProjectBeforeSaveEvent e) {
        resetTableModel();
    }

    private void edit(ActionEvent e) {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }

        ObjAttributeTableModel model = (ObjAttributeTableModel) table.getModel();

        // ... show dialog...
        new ObjAttributeInfoDialog(
                session,
                app.getFrame(),
                row, model).open();

        // This is required for a table to be updated properly
        table.cancelEditing();

        // need to refresh selected row... do this by unselecting/selecting the row
        table.getSelectionModel().clearSelection();
        table.select(row);
    }

    private void valueChanged(ListSelectionEvent e) {

        if (e.getValueIsAdjusting()) {
            return;
        }

        ObjAttribute[] attrs = new ObjAttribute[0];

        if (!((ListSelectionModel) e.getSource()).isSelectionEmpty()) {

            parentPanel.getRelationshipPanel().getTable().getSelectionModel().clearSelection();
            if (parentPanel.getRelationshipPanel().getTable().getCellEditor() != null) {
                parentPanel.getRelationshipPanel().getTable().getCellEditor().stopCellEditing();
            }

            GlobalActions globalActions = app.getActionManager();
            globalActions.getAction(RemoveAttributeRelationshipAction.class).setCurrentSelectedPanel(this);
            globalActions.getAction(CutAttributeRelationshipAction.class).setCurrentSelectedPanel(this);
            globalActions.getAction(CopyAttributeRelationshipAction.class).setCurrentSelectedPanel(this);

            boolean editEnabled = table.getSelectedRow() >= 0;
            parentPanel.rebindEditButton(editEnabled, "Edit Attribute", this::edit);

            if (editEnabled) {
                ObjAttributeTableModel model = (ObjAttributeTableModel) table.getModel();

                int[] sel = table.getSelectedRows();
                attrs = new ObjAttribute[sel.length];

                for (int i = 0; i < sel.length; i++) {
                    attrs[i] = model.getAttribute(sel[i]);
                }

                if (sel.length == 1) {
                    table.scrollToSelectedRow();
                }
            }

            editMenu.setEnabled(editEnabled);
        }

        session.displayObjAttribute(new ObjAttributeDisplayEvent(
                this,
                session.getSelectedProject(),
                session.getSelectedDataMap(),
                session.getSelectedObjEntity(),
                attrs));

        parentPanel.updateActions(attrs);
    }

    /**
     * Goes to the cell of the selected row that a validation inspection checks.
     */
    public void revealProblem(Inspection inspection) {
        TableProblems.reveal(table, problemColumn(inspection));
    }

    // the column of the cell that an inspection checks
    private static int problemColumn(Inspection inspection) {
        return switch (inspection) {
            case OBJ_ATTRIBUTE_NO_TYPE -> ObjAttributeTableModel.OBJ_ATTRIBUTE_TYPE;
            case OBJ_ATTRIBUTE_INVALID_MAPPING, OBJ_ATTRIBUTE_PATH_DUPLICATE -> ObjAttributeTableModel.DB_ATTRIBUTE;
            case null, default -> ObjAttributeTableModel.OBJ_ATTRIBUTE;
        };
    }
}
