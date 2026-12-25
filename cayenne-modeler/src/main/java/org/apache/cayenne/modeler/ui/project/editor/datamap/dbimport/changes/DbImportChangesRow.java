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
package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.changes;

import org.apache.cayenne.modeler.toolkit.icon.IconFactory;

import javax.swing.Icon;
import java.util.List;

/**
 * A row of the DB Import Changes panel: a DataMap, a table or a procedure, or a change of a part of a table. The
 * checkbox turns on and off all changes under the row.
 */
class DbImportChangesRow {

    private static final Icon MAP_ICON = IconFactory.buildIcon("icon-datamap.png");
    private static final Icon TABLE_ICON = IconFactory.buildIcon("icon-dbentity.png");
    private static final Icon PROCEDURE_ICON = IconFactory.buildIcon("icon-stored-procedure.png");
    private static final Icon COLUMN_ICON = IconFactory.buildIcon("icon-dbi-column.png");
    private static final Icon RELATIONSHIP_ICON = IconFactory.buildIcon("icon-dbi-relationship.png");

    private final DbImportChanges changes;
    private final Object key;
    private final List<DbImportChange> covered;
    private final DbImportChange change;
    private final int level;
    private final String name;
    private final Icon icon;

    private boolean collapsed;
    private Runnable onToggle;

    /**
     * Creates a row of a DataMap.
     */
    static DbImportChangesRow ofDataMap(DbImportChanges changes) {
        return new DbImportChangesRow(changes, changes, changes.all(), null, 0, changes.dataMap().getName(), MAP_ICON);
    }

    /**
     * Creates a row of a table or a procedure.
     */
    static DbImportChangesRow ofGroup(DbImportChanges changes, DbImportChanges.Group group) {
        return new DbImportChangesRow(changes, group, group.all(), group.self(), 1, group.name(),
                group.procedure() ? PROCEDURE_ICON : TABLE_ICON);
    }

    /**
     * Creates a row of a change of a part of a table.
     */
    static DbImportChangesRow ofChange(DbImportChanges changes, DbImportChange change) {
        return new DbImportChangesRow(changes, change, List.of(change), change, 2, change.name(),
                change.kind() == DbImportChange.Kind.RELATIONSHIP ? RELATIONSHIP_ICON : COLUMN_ICON);
    }

    /**
     * @param key     identifies the row when the rows are rebuilt
     * @param covered the changes that the checkbox turns on and off
     * @param change  the change shown on the row, or null if there are only changes under it
     */
    private DbImportChangesRow(
            DbImportChanges changes,
            Object key,
            List<DbImportChange> covered,
            DbImportChange change,
            int level,
            String name,
            Icon icon) {

        this.changes = changes;
        this.key = key;
        this.covered = covered;
        this.change = change;
        this.level = level;
        this.name = name;
        this.icon = icon;
    }

    /**
     * Shows the arrow that hides and shows the rows under this one.
     */
    void setCollapsible(boolean collapsed, Runnable onToggle) {
        this.collapsed = collapsed;
        this.onToggle = onToggle;
    }

    Object key() {
        return key;
    }

    int level() {
        return level;
    }

    String name() {
        return name;
    }

    Icon icon() {
        return icon;
    }

    /**
     * Returns the type of the change shown on the row, or null if there are only changes under it.
     */
    DbImportChange.Type type() {
        return change != null ? change.type() : null;
    }

    String accessibleName() {
        return "Import " + (change != null ? change.label() : name);
    }

    boolean isCollapsible() {
        return onToggle != null;
    }

    boolean isCollapsed() {
        return collapsed;
    }

    void toggleCollapsed() {
        onToggle.run();
    }

    /**
     * Returns whether all the changes of the row are on.
     */
    boolean isSelected() {
        return covered.stream().allMatch(changes::isSelected);
    }

    /**
     * Returns whether some changes of the row are on, but not all.
     */
    boolean isPartial() {
        return !isSelected() && covered.stream().anyMatch(changes::isSelected);
    }

    /**
     * Returns whether any of the changes of the row can be turned on or off.
     */
    boolean isEnabled() {
        return covered.stream().anyMatch(c -> changes.blocker(c) == null);
    }

    void toggleSelected() {
        changes.toggle(covered);
    }

    String detail() {
        if (level > 0) {
            return change != null ? change.detail() : "";
        }

        int selected = (int) covered.stream().filter(changes::isSelected).count();
        String count = DbImportChangesPanel.countOf(covered.size());
        return selected == covered.size() ? count : selected + " of " + count;
    }

    /**
     * Returns why the change can't be turned on, or an empty String.
     */
    String reason() {
        DbImportChange blocker = change != null ? changes.blocker(change) : null;
        return blocker != null
                ? "needs " + blocker.label() + (blocker.type() == DbImportChange.Type.REMOVE ? " removed" : "")
                : "";
    }

    // the list selects a row by the first letters of the name typed
    @Override
    public String toString() {
        return name;
    }
}
