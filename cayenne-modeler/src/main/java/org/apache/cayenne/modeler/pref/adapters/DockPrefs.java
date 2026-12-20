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
package org.apache.cayenne.modeler.pref.adapters;

import org.apache.cayenne.modeler.pref.PrefsAdapter;

import java.util.Arrays;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * The state of the main frame dock: the ids of the open tools in the tab order and the id of the selected tool. The
 * height of the dock is saved separately as the main frame split pane divider.
 */
public final class DockPrefs extends PrefsAdapter {

    public static final String OPEN = "open";
    public static final String SELECTED = "selected";

    public DockPrefs(Preferences prefs) {
        super(prefs);
    }

    public List<String> getOpen() {
        String open = prefs.get(OPEN, "");
        return open.isEmpty() ? List.of() : Arrays.asList(open.split(","));
    }

    public void setOpen(List<String> ids) {
        prefs.put(OPEN, String.join(",", ids));
    }

    public String getSelected() {
        return prefs.get(SELECTED, null);
    }

    public void setSelected(String id) {
        putOrRemove(SELECTED, id);
    }
}
