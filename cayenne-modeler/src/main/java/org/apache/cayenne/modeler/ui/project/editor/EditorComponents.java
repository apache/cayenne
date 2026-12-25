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
package org.apache.cayenne.modeler.ui.project.editor;

import java.util.EnumMap;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

import com.formdev.flatlaf.FlatClientProperties;
import org.apache.cayenne.modeler.event.display.DisplayEvent;
import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.modeler.event.display.EditorPart;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.ComponentRevealer;

/**
 * Maps the parts of an editor to its Swing components, to show the component that a display event points to, and to
 * highlight the fields that the event asks for. An editor describes its components once, when it is created.
 */
public class EditorComponents {

    /**
     * @param field       whether the component is a single field, that can be highlighted, as opposed to a tab or a
     *                    text editor
     * @param baseTooltip the tooltip of the component when it is not highlighted
     */
    private record Entry(JComponent component, boolean field, String baseTooltip) {

        void highlight(String tooltip) {
            component.putClientProperty(FlatClientProperties.OUTLINE,
                    tooltip != null ? FlatClientProperties.OUTLINE_ERROR : null);
            component.setToolTipText(tooltip != null ? tooltip : baseTooltip);
            component.repaint();
        }
    }

    private final Map<EditorPart, Entry> entries;

    public EditorComponents(ProjectSession session) {
        this.entries = new EnumMap<>(EditorPart.class);
        session.addEditorHighlightsListener(this::highlight);
    }

    /**
     * Adds a text field or a combo box, that can be highlighted.
     */
    public EditorComponents field(EditorPart part, JComponent field) {
        entries.put(part, new Entry(field, true, field.getToolTipText()));
        return this;
    }

    /**
     * Adds a component that is only navigated to, such as a tab or a text editor.
     */
    public EditorComponents area(EditorPart part, JComponent area) {
        entries.put(part, new Entry(area, false, null));
        return this;
    }

    /**
     * Called by the editor once it shows the object of a display event. Highlights the fields that the event asks for,
     * and goes to the component that the event points to, if there's one here, selecting the tabs that contain it. The
     * latter runs after the event is processed, as the editors select their tabs while processing it.
     */
    public void objectDisplayed(DisplayEvent e) {
        highlight(e.getHighlights());

        Entry entry = e.getEditorPart() != null ? entries.get(e.getEditorPart()) : null;
        if (entry != null) {
            SwingUtilities.invokeLater(() -> ComponentRevealer.reveal(entry.component()));
        }
    }

    private void highlight(EditorHighlights highlights) {
        entries.forEach((part, entry) -> {
            if (entry.field()) {
                entry.highlight(highlights.ofPart(part));
            }
        });
    }
}
