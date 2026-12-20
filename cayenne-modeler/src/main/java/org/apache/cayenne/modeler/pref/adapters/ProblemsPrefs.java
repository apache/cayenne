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
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.prefs.Preferences;

/**
 * The state of the Problems panel of a project: the keys of the collapsed groups.
 */
public final class ProblemsPrefs extends PrefsAdapter {

    public static final String NODE = "problems";
    public static final String COLLAPSED = "collapsed";

    public ProblemsPrefs(Preferences prefs) {
        super(prefs);
    }

    public Set<String> getCollapsed() {
        String collapsed = prefs.get(COLLAPSED, "");
        return collapsed.isEmpty() ? new LinkedHashSet<>() : new LinkedHashSet<>(Arrays.asList(collapsed.split("\n")));
    }

    public void setCollapsed(Set<String> keys) {
        putOrRemove(COLLAPSED, keys.isEmpty() ? null : String.join("\n", keys));
    }
}
