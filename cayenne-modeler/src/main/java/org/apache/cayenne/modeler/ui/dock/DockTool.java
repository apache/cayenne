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
package org.apache.cayenne.modeler.ui.dock;

import javax.swing.Icon;
import javax.swing.JComponent;

/**
 * A tool window that can be shown as a tab of the main frame {@link Dock}.
 */
public interface DockTool {

    /**
     * A stable id used to address the tool and to save the open tools in the preferences.
     */
    String id();

    /**
     * The title shown on the tool tab. If it changes, the tool must call {@link Dock#titleChanged(String)}.
     */
    String title();

    /**
     * The icon shown on the tool tab before the title, or null. If it changes, the tool must call
     * {@link Dock#titleChanged(String)}.
     */
    default Icon icon() {
        return null;
    }

    JComponent component();

    /**
     * Returns the tool actions shown in the dock header while the tool is selected, or null if it has none.
     */
    default JComponent toolbar() {
        return null;
    }

    /**
     * Called after the tool is removed from the dock. The dock doesn't use it again, and creates a new one when it is
     * needed, so this is the place to stop listening to anything that outlives the tool.
     */
    default void closed() {
    }
}
