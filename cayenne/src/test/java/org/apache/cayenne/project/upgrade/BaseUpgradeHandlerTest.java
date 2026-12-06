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

import org.apache.cayenne.project.xml.XMLReaderProvider;
import org.apache.cayenne.resource.URLResource;
import org.junit.jupiter.api.BeforeEach;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStreamReader;

abstract class BaseUpgradeHandlerTest {

    UpgradeHandler handler;

    @BeforeEach
    public void createHandler() {
        handler = newHandler();
    }

    abstract UpgradeHandler newHandler();

    Document upgradeProjectDOM(String xmlResourceName) throws Exception {
        ProjectUpgradeContext unit = projectContext(xmlResourceName);
        handler.upgradeProjectDOM(unit);
        return unit.getDocument();
    }

    ProjectUpgradeContext projectContext(String xmlResourceName) throws Exception {
        return new ProjectUpgradeContext(
                new URLResource(getClass().getResource(xmlResourceName)),
                documentFromResource(xmlResourceName),
                new ProjectFileUpgrader(new XMLReaderProvider(false)));
    }

    Document upgradeDataMapDOM(String xmlResourceName) throws Exception {
        UpgradeContext unit = new UpgradeContext(new URLResource(getClass().getResource(xmlResourceName)),
                documentFromResource(xmlResourceName));
        handler.upgradeDataMapDOM(unit);
        return unit.getDocument();
    }

    Document documentFromResource(String resource) throws Exception {
        DocumentBuilder db = DocumentBuilderFactory.newInstance().newDocumentBuilder();
        return db.parse(new InputSource(new InputStreamReader(getClass().getResourceAsStream(resource))));
    }

}
