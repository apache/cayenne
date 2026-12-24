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
package org.apache.cayenne.modeler.ui.welcome;

import java.io.File;

/**
 * A project shown in the recent projects list of the welcome screen.
 *
 * @param exists whether the project file was on disk when the list was built
 */
record RecentProject(File file, boolean exists) {

    static RecentProject of(File file) {
        return new RecentProject(file, file.isFile());
    }

    String name() {
        String name = file.getName();
        return name.endsWith(".xml") && name.length() > 4 ? name.substring(0, name.length() - 4) : name;
    }

    /**
     * Returns the file path with the user home directory shortened to "~".
     */
    String displayPath() {
        String path = file.getAbsolutePath();
        String home = System.getProperty("user.home");
        return path.startsWith(home + File.separator) ? "~" + path.substring(home.length()) : path;
    }
}
