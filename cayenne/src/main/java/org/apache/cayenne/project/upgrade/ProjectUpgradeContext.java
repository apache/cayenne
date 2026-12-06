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

package org.apache.cayenne.project.upgrade;

import org.apache.cayenne.resource.Resource;
import org.w3c.dom.Document;

/**
 * A context for the XML document of a project being upgraded. Provides the upgrader, so that a handler can upgrade
 * the separate DataMap files referenced by the projects of the older versions.
 *
 * @since 6.0
 */
public class ProjectUpgradeContext extends UpgradeContext {

    private final ProjectFileUpgrader upgrader;

    ProjectUpgradeContext(Resource source, Document document, ProjectFileUpgrader upgrader) {
        super(source, document);
        this.upgrader = upgrader;
    }

    ProjectFileUpgrader getUpgrader() {
        return upgrader;
    }
}
