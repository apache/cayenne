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
package org.apache.cayenne.modeler.toolkit.rows;

import javax.swing.Icon;

/**
 * A row of an {@link ObjectRowList}: the icon and the name of a project object, optionally followed by the count of the
 * rows under it, a text about the object, and an action. A click on a row selects and activates it. A row that has
 * others under it can have an arrow that collapses it.
 */
public class ObjectRow {

    private final int level;
    private final Object key;
    private final Icon icon;
    private final String name;
    private final Runnable onActivate;

    private boolean note;
    private String count;
    private String text;

    private boolean collapsed;
    private Runnable onToggle;

    private Icon actionIcon;
    private String actionTooltip;
    private Runnable onAction;

    /**
     * @param key        identifies the row when the rows of the list are replaced
     * @param onActivate called on a click on the row, or on Enter
     */
    public ObjectRow(int level, Object key, Icon icon, String name, Runnable onActivate) {
        this.level = level;
        this.key = key;
        this.icon = icon;
        this.name = name;
        this.onActivate = onActivate;
    }

    /**
     * Makes this row a note, that is not about an object.
     */
    public ObjectRow note() {
        this.note = true;
        return this;
    }

    /**
     * Adds an arrow that collapses and expands the row.
     */
    public ObjectRow collapsible(boolean collapsed, Runnable onToggle) {
        this.collapsed = collapsed;
        this.onToggle = onToggle;
        return this;
    }

    public ObjectRow count(int count) {
        this.count = String.valueOf(count);
        return this;
    }

    /**
     * Adds a muted text after the name.
     */
    public ObjectRow text(String text) {
        this.text = text;
        return this;
    }

    /**
     * Adds an icon button at the end of the row. It is shown on hover and on the selected row.
     */
    public ObjectRow action(Icon icon, String tooltip, Runnable onAction) {
        this.actionIcon = icon;
        this.actionTooltip = tooltip;
        this.onAction = onAction;
        return this;
    }

    public int level() {
        return level;
    }

    public Object key() {
        return key;
    }

    public String name() {
        return name;
    }

    /**
     * Returns the text of the row, or null if there's none.
     */
    public String text() {
        return text;
    }

    Icon icon() {
        return icon;
    }

    boolean isNote() {
        return note;
    }

    String count() {
        return count;
    }

    boolean isCollapsible() {
        return onToggle != null;
    }

    boolean isCollapsed() {
        return collapsed;
    }

    Icon actionIcon() {
        return actionIcon;
    }

    String actionTooltip() {
        return actionTooltip;
    }

    void activate() {
        onActivate.run();
    }

    void toggle() {
        onToggle.run();
    }

    void act() {
        onAction.run();
    }

    // the list selects a row by the first letters of the name typed
    @Override
    public String toString() {
        return name;
    }
}
