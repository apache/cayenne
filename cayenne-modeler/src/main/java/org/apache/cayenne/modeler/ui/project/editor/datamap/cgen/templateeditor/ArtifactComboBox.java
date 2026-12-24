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

package org.apache.cayenne.modeler.ui.project.editor.datamap.cgen.templateeditor;

import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.validation.ValidationFailure;

import javax.swing.*;
import java.awt.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * A dropdown of the artifacts to preview. The artifacts with validation problems are shown disabled, with an error icon,
 * and can't be selected.
 */
class ArtifactComboBox extends JComboBox<String> {

    private static final Icon ERROR_ICON = IconFactory.buildIcon("icon-error.png");

    private final Map<String, String> problems;

    /**
     * @param names     the names of the artifacts to show
     * @param problemOf returns the problem of the artifact with a given name, or null if it is valid
     */
    ArtifactComboBox(List<String> names, Function<String, ValidationFailure> problemOf) {
        this.problems = new HashMap<>();
        for (String name : names) {
            ValidationFailure problem = problemOf.apply(name);
            if (problem != null) {
                problems.put(name, problem.getDescription());
            }
        }

        setRenderer(new ArtifactRenderer());

        // unlike the array-based model, this one doesn't select the first item, which may be invalid
        DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
        model.addAll(names);
        setModel(model);
        names.stream().filter(n -> !problems.containsKey(n)).findFirst().ifPresent(this::setSelectedItem);
    }

    @Override
    public void setSelectedItem(Object item) {
        if (item == null || !problems.containsKey(item.toString())) {
            super.setSelectedItem(item);
        }
    }

    @Override
    public void setSelectedIndex(int index) {
        // with the popup closed, the keys change the selection directly, so step over the disabled items
        if (index >= 0 && !isPopupVisible()) {
            int step = index < getSelectedIndex() ? -1 : 1;
            while (index >= 0 && index < getItemCount() && problems.containsKey(getItemAt(index))) {
                index += step;
            }

            if (index < 0 || index >= getItemCount()) {
                return;
            }
        }

        super.setSelectedIndex(index);
    }

    private class ArtifactRenderer extends DefaultListCellRenderer {

        @Override
        public Component getListCellRendererComponent(
                JList<?> list,
                Object value,
                int index,
                boolean isSelected,
                boolean cellHasFocus) {

            String problem = value != null ? problems.get(value.toString()) : null;

            super.getListCellRendererComponent(list, value, index, isSelected && problem == null, cellHasFocus);

            setHorizontalTextPosition(LEADING);
            setIcon(problem != null ? ERROR_ICON : null);
            // keep the icon red in a disabled label
            setDisabledIcon(problem != null ? ERROR_ICON : null);
            setEnabled(problem == null && list.isEnabled());
            setToolTipText(problem);
            return this;
        }
    }
}
