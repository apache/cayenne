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

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;

/**
 * Brings a component of an editor in front of the user.
 */
public final class ComponentRevealer {

    private ComponentRevealer() {
    }

    /**
     * Reveals a component after the current event is processed. To be used by the editors when they are asked to display
     * an object, as they select their tabs while processing that event.
     */
    public static void revealLater(JComponent component) {
        SwingUtilities.invokeLater(() -> reveal(component));
    }

    /**
     * Selects the tabs that contain a component, scrolls to it and focuses it.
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
