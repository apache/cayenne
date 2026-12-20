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
package org.apache.cayenne.modeler.ui.project.validator;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;

import com.formdev.flatlaf.FlatClientProperties;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.project.validation.ValidationState;
import org.apache.cayenne.modeler.toolkit.ProblemTooltip;
import org.apache.cayenne.projecttools.validation.Inspection;
import org.apache.cayenne.validation.ValidationFailure;

/**
 * Shows the validation problems of the object of an editor on the fields that the inspections check: an error
 * outline, with the messages as the tooltip. Also goes to such a component when
 * the object is displayed to fix a problem, selecting the tabs that contain it.
 */
public class FieldProblems {

    private enum Kind {FIELD, REVEAL_ONLY}

    private record Target(Kind kind, JComponent component, Set<Inspection> inspections, String baseTooltip) {
    }

    private final ProjectSession session;
    private final Supplier<Object> source;
    private final List<Target> targets;

    /**
     * @param source returns the object shown in the editor, or null if none
     */
    public FieldProblems(ProjectSession session, Supplier<Object> source) {
        this.session = session;
        this.source = source;
        this.targets = new ArrayList<>();

        // the editors are created with the project and live as long as it is open
        session.validation().addChangeListener(e -> refresh());
    }

    private static Set<Inspection> set(Inspection first, Inspection... rest) {
        return EnumSet.of(first, rest);
    }

    /**
     * Marks a text field or a combo box with the problems found by the inspections.
     */
    public FieldProblems field(JComponent field, Inspection first, Inspection... rest) {
        targets.add(new Target(Kind.FIELD, field, set(first, rest), field.getToolTipText()));
        return this;
    }

    /**
     * Goes to a component for the problems found by the inspections, with no marks, as the component shows those
     * problems on its own.
     */
    public FieldProblems revealOnly(JComponent component, Inspection first, Inspection... rest) {
        targets.add(new Target(Kind.REVEAL_ONLY, component, set(first, rest), null));
        return this;
    }

    /**
     * Shows the problems of the object of the editor. Called by the editor once it shows another object, and on each
     * change of the problems.
     */
    public void refresh() {
        Object object = source.get();
        ValidationState state = session.validation();

        for (Target target : targets) {
            List<ValidationFailure> failures = object != null && state != null
                    ? state.failuresFor(object, target.inspections())
                    : List.of();
            String tooltip = ProblemTooltip.of(ValidationState.messages(failures));

            switch (target.kind()) {
                case FIELD -> {
                    target.component().putClientProperty(FlatClientProperties.OUTLINE,
                            tooltip != null ? FlatClientProperties.OUTLINE_ERROR : null);
                    target.component().setToolTipText(tooltip != null ? tooltip : target.baseTooltip());
                    target.component().repaint();
                }
                case REVEAL_ONLY -> {
                }
            }
        }
    }

    /**
     * Goes to the component that the inspection checks, if there's one. Runs after the display event is processed,
     * as the editors select their tabs while processing it.
     */
    public void reveal(Inspection inspection) {
        if (inspection == null) {
            return;
        }

        for (Target target : targets) {
            if (target.inspections().contains(inspection)) {
                SwingUtilities.invokeLater(() -> reveal(target.component()));
                return;
            }
        }
    }

    /**
     * Selects the tabs that contain a component, and focuses it.
     */
    public static void reveal(JComponent component) {
        Component child = component;
        for (Container parent = component.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof JTabbedPane tabs && tabs.indexOfComponent(child) >= 0) {
                tabs.setSelectedComponent(child);
            }
            child = parent;
        }

        component.scrollRectToVisible(new Rectangle(component.getSize()));
        component.requestFocusInWindow();
    }
}
