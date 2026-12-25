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

package org.apache.cayenne.modeler.toolkit;

import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.Attribute;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.Entity;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.ProcedureParameter;
import org.apache.cayenne.map.Relationship;
import org.apache.cayenne.map.MappingNamespace;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.reflect.PropertyUtils;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import java.awt.*;

/**
 * Utility class that serves as a factory for various project renderers.
 */
public final class Renderers {

    private static final Font defaultFont = UIManager.getFont("Label.font");

    /**
     * Returns a ListCellRenderer to display Cayenne project tree nodes without icons.
     */
    public static ListCellRenderer<Object> listRenderer() {
        return new ListRenderer(false);
    }

    /**
     * Returns a ListCellRenderer to display Cayenne project tree nodes with icons.
     */
    public static ListCellRenderer<Object> listRendererWithIcons() {
        return new ListRenderer(true);
    }

    /**
     * Returns a ListCellRenderer to display Cayenne project tree nodes with icons.
     */
    public static ListCellRenderer<Object> entityListRendererWithIcons(MappingNamespace namespace) {
        return new EntityRenderer(namespace);
    }

    /**
     * Returns a TableCellRenderer to display Cayenne project entities with icons in table.
     */
    public static TableCellRenderer entityTableRendererWithIcons(ProjectSession session) {
        return new EntityTableRenderer(session);
    }

    /**
     * Converts a non-String Object used in renderers (mapping nodes, DataMaps) to String
     */
    public static String asString(Object obj, MappingNamespace namespace) {
        if (obj instanceof Entity<?, ?, ?> entity) {
            String label = entity.getName();
            DataMap dataMap = entity.getDataMap();
            if (dataMap != null && dataMap != namespace) {
                label += " (" + dataMap.getName() + ")";
            }
            return label;
        } else if (obj instanceof DataMap dm) {
            return dm.getName();
        }

        String name = mapNodeName(obj);
        if (name != null) {
            return name;
        }

        return obj == null ? null : String.valueOf(obj);
    }

    public static String asString(Object object) {
        String name = mapNodeName(object);
        if (object == null) {
            return null;
        } else if (name != null) {
            return name;
        } else if (object instanceof String s) {
            return s;
        } else {
            try {
                // use reflection
                return (String) PropertyUtils.getProperty(object, "name");
            } catch (Exception ex) {
                return null;
            }
        }
    }

    /**
     * Returns the name of a mapping node: an entity, attribute, relationship, procedure or procedure parameter, or
     * "project" for a project. Returns null for anything else.
     */
    private static String mapNodeName(Object object) {
        return switch (object) {
            case Entity<?, ?, ?> e -> e.getName();
            case Attribute<?, ?, ?> a -> a.getName();
            case Relationship<?, ?, ?> r -> r.getName();
            case Procedure p -> p.getName();
            case ProcedureParameter p -> p.getName();
            case Project p -> "project";
            case null, default -> null;
        };
    }

    /**
     * Returns the name of a project object, or "(unnamed)" if it has none.
     */
    public static String objectName(Object object) {
        String name = switch (object) {
            case DataMap m -> m.getName();
            case Embeddable e -> e.getClassName();
            case NamedQuery q -> q.getName();
            case null, default -> asString(object);
        };
        return name == null || name.isEmpty() ? "(unnamed)" : name;
    }

    final static class EntityRenderer extends DefaultListCellRenderer {
        MappingNamespace namespace;

        EntityRenderer(MappingNamespace namespace) {
            this.namespace = namespace;
        }

        /**
         * Will trim the value to fit defined size.
         */
        public Component getListCellRendererComponent(
                JList list,
                Object value,
                int index,
                boolean isSelected,
                boolean cellHasFocus) {

            // the sequence is important - call super with converted value,
            // then set an icon, and then return "this" 
            Icon icon = IconFactory.iconForObject(value);

            value = asString(value, namespace);

            super.getListCellRendererComponent(
                    list,
                    value,
                    index,
                    isSelected,
                    cellHasFocus);

            setIcon(icon);//isSelected ? FilteredIconFactory.createIcon(icon, FilteredIconFactory.FilterType.SELECTION) : icon);
            setFont(defaultFont);

            return this;
        }
    }

    final static class ListRenderer extends DefaultListCellRenderer {
        boolean showIcons;

        ListRenderer(boolean showIcons) {
            this.showIcons = showIcons;
        }

        /**
         * Will trim the value to fit defined size.
         */
        public Component getListCellRendererComponent(
                JList list,
                Object value,
                int index,
                boolean isSelected,
                boolean cellHasFocus) {

            // the sequence is important - call super with converted value,
            // then set an icon, and then return "this" 

            Object renderedValue = asString(value);
            if (renderedValue == null) {
                // render NULL as empty string
                renderedValue = " ";
            }

            super.getListCellRendererComponent(
                    list,
                    renderedValue,
                    index,
                    isSelected,
                    cellHasFocus);

            if (showIcons) {
                Icon icon = IconFactory.iconForObject(value);
                setIcon(icon);
            }
            setFont(defaultFont);

            return this;
        }
    }

    final static class EntityTableRenderer extends DefaultTableCellRenderer {

        private final ProjectSession session;

        public EntityTableRenderer(ProjectSession session) {
            this.session = session;
        }

        public Component getTableCellRendererComponent(
                JTable table,
                Object value,
                boolean isSelected,
                boolean hasFocus,
                int row,
                int column) {

            Object oldValue = value;
            value = Renderers.asString(value, session.getSelectedDataMap());

            super.getTableCellRendererComponent(
                    table,
                    value,
                    isSelected,
                    hasFocus,
                    row,
                    column);

            Icon icon = IconFactory.iconForObject(oldValue);
            setIcon(icon);
            setFont(defaultFont);

            return this;
        }
    }
}
