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
package org.apache.cayenne.modeler.ui.project.editor.dbentity.properties;

import org.apache.cayenne.project.Project;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.EntityResolver;
import org.apache.cayenne.projecttools.validation.Inspection;
import org.apache.cayenne.modeler.ui.project.validator.TableProblems;
import org.apache.cayenne.modeler.event.model.DbRelationshipEvent;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.event.model.DbEntityListener;
import org.apache.cayenne.modeler.event.model.DbRelationshipListener;
import org.apache.cayenne.modeler.toolkit.ProjectPanel;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.service.action.GlobalActions;
import org.apache.cayenne.modeler.ui.action.CopyAttributeRelationshipAction;
import org.apache.cayenne.modeler.ui.action.CutAttributeRelationshipAction;
import org.apache.cayenne.modeler.ui.action.PasteAction;
import org.apache.cayenne.modeler.ui.action.RemoveAttributeRelationshipAction;
import org.apache.cayenne.modeler.ui.dbrelationship.DbRelationshipDialog;
import org.apache.cayenne.modeler.event.display.DbEntityDisplayEvent;
import org.apache.cayenne.modeler.event.display.DbEntityDisplayListener;
import org.apache.cayenne.modeler.event.display.DbRelationshipDisplayEvent;
import org.apache.cayenne.modeler.event.display.TablePopupHandler;
import org.apache.cayenne.modeler.pref.adapters.CMTablePrefs;
import org.apache.cayenne.modeler.toolkit.table.BoardTableCellRenderer;
import org.apache.cayenne.modeler.toolkit.table.BooleanTableCellRenderer;
import org.apache.cayenne.modeler.toolkit.table.CMTable;
import org.apache.cayenne.modeler.toolkit.table.CMTablePanel;
import org.apache.cayenne.modeler.toolkit.Renderers;
import org.apache.cayenne.modeler.toolkit.combobox.AutoCompletion;
import org.apache.cayenne.modeler.toolkit.combobox.CMComboBox;
import org.apache.cayenne.modeler.toolkit.combobox.CMAutoCompleteComboBoxCellEditor;

import javax.swing.*;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.TableModelEvent;
import javax.swing.event.TableModelListener;
import javax.swing.table.TableColumn;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.util.List;

/**
 * Displays DbRelationships for the current DbEntity.
 */
public class DbRelationshipPanel extends ProjectPanel implements DbEntityDisplayListener,
        DbEntityListener, DbRelationshipListener, TableModelListener {

    private final CMTable table;
    private final DbEntityPropertiesView parentPanel;
    private final JMenuItem editMenu;
    private JComboBox<DbEntity> targetCombo;

    public DbRelationshipPanel(ProjectSession session, DbEntityPropertiesView parentPanel) {
        super(session);
        this.parentPanel = parentPanel;
        this.table = new CMTable();
        TableProblems.install(table, session);
        this.editMenu = new JMenuItem("Edit Relationship", IconFactory.buildIcon("icon-edit.png"));
        initLayout();
        initBindings();
    }

    private void initLayout() {
        setLayout(new BorderLayout());

        GlobalActions globalActions = app.getActionManager();

        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setDefaultRenderer(DbEntity.class, Renderers.entityTableRendererWithIcons(session));
        table.setDefaultRenderer(String.class, new BoardTableCellRenderer());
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
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && isTargetColumn(table.columnAtPoint(e.getPoint()))) {
                    openTarget(targetAt(table.rowAtPoint(e.getPoint())));
                }
            }
        });

        table.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                boolean link = isTargetColumn(table.columnAtPoint(e.getPoint()))
                        && targetAt(table.rowAtPoint(e.getPoint())) != null;
                table.setCursor(Cursor.getPredefinedCursor(link ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        });

        session.addDbEntityDisplayListener(this);
        session.addDbEntityListener(this);
        session.addDbRelationshipListener(this);

        editMenu.addActionListener(this::edit);

        table.getSelectionModel().addListSelectionListener(this::valueChanged);

        app.getActionManager().setupCutCopyPaste(
                table,
                CutAttributeRelationshipAction.class,
                CopyAttributeRelationshipAction.class);
    }

    public CMTable getTable() {
        return table;
    }

    private boolean isTargetColumn(int viewColumn) {
        return viewColumn >= 0
                && table.getColumnModel().getColumn(viewColumn).getModelIndex() == DbRelationshipTableModel.TARGET;
    }

    private DbEntity targetAt(int row) {
        if (row < 0 || !(table.getModel() instanceof DbRelationshipTableModel model)) {
            return null;
        }
        DbRelationship relationship = model.getRelationship(row);
        return relationship != null ? relationship.getTargetEntity() : null;
    }

    /**
     * Navigates to the entity on the other end of the relationship.
     */
    private void openTarget(DbEntity target) {
        if (target == null) {
            return;
        }

        Project project = session.project();
        session.displayDbEntity(new DbEntityDisplayEvent(
                app.getFrame().getProjectView().getProjectTreeView(),
                project,
                target.getDataMap(),
                target));
    }

    @Override
    public void tableChanged(TableModelEvent e) {
        if (table.getSelectedRow() >= 0) {
            DbRelationshipTableModel model = (DbRelationshipTableModel) table.getModel();
            DbRelationship rel = model.getRelationship(table.getSelectedRow());
            editMenu.setEnabled(rel.getTargetEntity() != null);
        }
    }

    /**
     * Selects a specified relationship in the relationships table.
     */
    public void selectRelationships(DbRelationship[] rels) {
        DbRelationshipTableModel model = (DbRelationshipTableModel) table.getModel();

        List<DbRelationship> listRels = model.getObjectList();
        int[] newSel = new int[rels.length];

        GlobalActions globalActions = app.getActionManager();
        globalActions.getAction(RemoveAttributeRelationshipAction.class).setCurrentSelectedPanel(this);
        globalActions.getAction(CutAttributeRelationshipAction.class).setCurrentSelectedPanel(this);
        globalActions.getAction(CopyAttributeRelationshipAction.class).setCurrentSelectedPanel(this);

        parentPanel.updateActions(rels);

        for (int i = 0; i < rels.length; i++) {
            newSel[i] = listRels.indexOf(rels[i]);
        }

        table.select(newSel);
        parentPanel.rebindEditButton(rels.length > 0, "Edit Relationship", this::edit);
    }

    /**
     * Loads obj relationships into table.
     */
    public void dbEntitySelected(DbEntityDisplayEvent e) {
        DbEntity entity = e.getEntity();
        if (entity != null) {
            // TODO: this line seems to slow down the Modeler significantly sometimes
            // (esp. noticable if selected entity has no relationships!),
            // even when this tab is not showing...maybe we should simply mark the view as
            // dirty and rebuild it when it becomes visible
            rebuildTable(entity);
        }

        // if an entity was selected on a tree,
        // unselect currently selected row
        if (e.isUnselectAttributes()) {
            table.clearSelection();
        }
    }

    protected void rebuildTable(DbEntity entity) {
        DbRelationshipTableModel model = new DbRelationshipTableModel(
                entity,
                session,
                this);
        model.addTableModelListener(this);
        table.setModel(model);
        table.setRowHeight(25);
        table.setRowMargin(3);

        targetCombo = new CMComboBox<>();
        AutoCompletion.enable(targetCombo, session::getSelectedDataMap);

        targetCombo.setRenderer(Renderers.entityListRendererWithIcons(entity.getDataMap()));
        targetCombo.setModel(createComboModel());

        TableColumn targetColumn = table.getColumnModel().getColumn(DbRelationshipTableModel.TARGET);
        targetColumn.setCellEditor(new CMAutoCompleteComboBoxCellEditor(targetCombo));

        new CMTablePrefs(app.getPrefsManager().uiNode("dbEntity/relationshipTable"))
                .bind(table, null, DbRelationshipTableModel.NAME);
    }

    public void dbEntityChanged(DbEntityEvent e) {
    }

    public void dbEntityAdded(DbEntityEvent e) {
        reloadEntityList(e);
    }

    public void dbEntityRemoved(DbEntityEvent e) {
        reloadEntityList(e);
    }

    public void dbRelationshipChanged(DbRelationshipEvent e) {
        if (e.getSource() != this) {
            if (!(table.getModel() instanceof DbRelationshipTableModel)) {
                rebuildTable(e.getEntity());
            }

            table.select(e.getRelationship());
            DbRelationshipTableModel model = (DbRelationshipTableModel) table.getModel();
            model.fireTableDataChanged();
        }
    }

    public void dbRelationshipAdded(DbRelationshipEvent e) {
        rebuildTable(e.getEntity());
        table.select(e.getRelationship());
    }

    public void dbRelationshipRemoved(DbRelationshipEvent e) {
        DbRelationshipTableModel model = (DbRelationshipTableModel) table.getModel();
        DbRelationship relationship = e.getRelationship();
        int ind = model.getObjectList().indexOf(relationship);
        model.removeRelationship(relationship);
        table.select(ind);
    }

    /**
     * Refresh the list of db entities (targets). Also refresh the table in case some db
     * relationships were deleted.
     */
    private void reloadEntityList(DbEntityEvent e) {
        if (e.getSource() == this
                || session.getSelectedDbEntity() == e.getEntity()  // If current model added/removed, do nothing.
                || session.getSelectedDbEntity() == null) { // If this is just loading new currentDbEntity, do nothing
            return;
        }

        targetCombo.setModel(createComboModel());

        DbRelationshipTableModel model = (DbRelationshipTableModel) table.getModel();
        model.fireTableDataChanged();
    }

    /**
     * Creates a list of DbEntities.
     */
    private ComboBoxModel<DbEntity> createComboModel() {
        EntityResolver resolver = session.entityResolver();
        DbEntity[] objects = resolver.getDbEntities().toArray(new DbEntity[0]);
        return new DefaultComboBoxModel<>(objects);
    }

    private void edit(ActionEvent e) {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }

        DbRelationshipTableModel model = (DbRelationshipTableModel) table.getModel();
        DbRelationship rel = model.getRelationship(row);
        DbRelationshipDialog.openForEdit(session, app.getFrame(), rel);
    }

    private void valueChanged(ListSelectionEvent e) {

        if (e.getValueIsAdjusting()) {
            return;
        }

        DbRelationship[] rels = new DbRelationship[0];

        if (!((ListSelectionModel) e.getSource()).isSelectionEmpty()) {

            parentPanel.getAttributePanel().getTable().getSelectionModel().clearSelection();
            if (parentPanel.getAttributePanel().getTable().getCellEditor() != null) {
                parentPanel.getAttributePanel().getTable().getCellEditor().stopCellEditing();
            }

            GlobalActions globalActions = app.getActionManager();
            globalActions.getAction(RemoveAttributeRelationshipAction.class).setCurrentSelectedPanel(this);
            globalActions.getAction(CutAttributeRelationshipAction.class).setCurrentSelectedPanel(this);
            globalActions.getAction(CopyAttributeRelationshipAction.class).setCurrentSelectedPanel(this);

            boolean editEnabled = table.getSelectedRow() >= 0;
            parentPanel.rebindEditButton(editEnabled, "Edit Relationship", this::edit);

            if (editEnabled) {
                DbRelationshipTableModel model = (DbRelationshipTableModel) table.getModel();

                int[] sel = table.getSelectedRows();
                rels = new DbRelationship[sel.length];

                for (int i = 0; i < sel.length; i++) {
                    rels[i] = model.getRelationship(sel[i]);
                }

                if (sel.length == 1) {
                    table.scrollToSelectedRow();
                }
            }

            editMenu.setEnabled(editEnabled);
        }

        session.displayDbRelationship(new DbRelationshipDisplayEvent(
                this,
                session.getSelectedProject(),
                session.getSelectedDataMap(),
                session.getSelectedDbEntity(),
                rels));

        parentPanel.updateActions(rels);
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
            case DB_RELATIONSHIP_NO_TARGET -> DbRelationshipTableModel.TARGET;
            case DB_RELATIONSHIP_ONE_TO_ONE_NO_FOREIGN_KEY, DB_RELATIONSHIP_FOREIGN_KEY_MISMATCH ->
                    DbRelationshipTableModel.FOREIGN_KEY;
            case DB_RELATIONSHIP_BOTH_TO_MANY -> DbRelationshipTableModel.CARDINALITY;
            case null, default -> DbRelationshipTableModel.NAME;
        };
    }
}
