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

package org.apache.cayenne.project.xml;

import org.apache.cayenne.project.Project;
import org.xml.sax.Attributes;
import org.xml.sax.ContentHandler;

/**
 * @since 4.1
 */
final class ProjectChildrenHandler extends NamespaceAwareNestedTagHandler {

    private final Project project;

    ProjectChildrenHandler(ProjectHandler parentHandler) {
        super(parentHandler);
        this.project = parentHandler.project;
    }

    @Override
    protected boolean processElement(String namespaceURI, String localName, Attributes attributes) {
        return ProjectHandler.PROJECT_TAG.equals(localName);
    }

    @Override
    protected ContentHandler createChildTagHandler(String namespaceURI, String localName,
                                                   String qName, Attributes attributes) {

        if (namespaceURI.equals(targetNamespace)) {
            if (DataMapHandler.DATA_MAP_TAG.equals(localName)) {
                return new DataMapHandler(this, project);
            }

            // tool-only settings
            if (loaderContext.isFullModel() && ValidationHandler.VALIDATION_TAG.equals(localName)) {
                return new ValidationHandler(this, project);
            }
        }

        return super.createChildTagHandler(namespaceURI, localName, qName, attributes);
    }
}
