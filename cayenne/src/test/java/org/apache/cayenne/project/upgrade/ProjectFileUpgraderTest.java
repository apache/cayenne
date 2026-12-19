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

import org.apache.cayenne.ConfigurationException;
import org.apache.cayenne.project.xml.XMLReaderProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.io.File;
import java.net.URL;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ProjectFileUpgraderTest {

    @TempDir
    public File tempDir;

    ProjectFileUpgrader upgrader;

    @BeforeEach
    public void createUpgrader() {
        upgrader = new ProjectFileUpgrader(new XMLReaderProvider(false));
    }

    @ParameterizedTest
    @CsvSource({
        "0,       INTERMEDIATE_UPGRADE_NEEDED",
        "3.2.1.0, INTERMEDIATE_UPGRADE_NEEDED",
        "5,       INTERMEDIATE_UPGRADE_NEEDED",
        "6,       INTERMEDIATE_UPGRADE_NEEDED",
        "8,       INTERMEDIATE_UPGRADE_NEEDED",
        "9,       UPGRADE_NEEDED",
        "10,      UPGRADE_NEEDED",
        "11,      UPGRADE_NEEDED",
        "12,      UPGRADE_NEEDED",
        "13,      UPGRADE_NEEDED",
        "14,      UPGRADE_NEEDED",
        "15,      UPGRADE_NOT_NEEDED",
        "16,      DOWNGRADE_NEEDED"
    })
    public void checkUpgradeNeeded(String version, UpgradeType expectedType) {
        assertEquals(expectedType, upgrader.checkUpgradeNeeded(version));
    }

    @Test
    public void all() {
        List<String> versions = UpgradeHandler.all().stream().map(UpgradeHandler::getVersion).toList();
        assertEquals(List.of("10", "11", "12", "13", "14", "15"), versions,
                "handlers must cover every version after the oldest supported one, in order");
        assertEquals(UpgradeHandler.CURRENT_VERSION, versions.getLast());
    }

    @Test
    public void handlersForVersion() {
        assertEquals(6, upgrader.handlersForVersion(UpgradeHandler.MIN_SUPPORTED_VERSION).size());
        assertTrue(upgrader.handlersForVersion(UpgradeHandler.CURRENT_VERSION).isEmpty());

        List<String> versions = upgrader.handlersForVersion("9").stream().map(UpgradeHandler::getVersion).toList();
        assertEquals(List.of("10", "11", "12", "13", "14", "15"), versions);
    }

    @Test
    public void readVersion() {
        assertEquals("3.2.1.0", upgrader.readVersion(getResourceForVersion("3.2.1.0")));
        assertEquals("10", upgrader.readVersion(getResourceForVersion("10")));

        // starting with version 14 there is no version attribute, and the version is a part of the namespace
        assertEquals("14", upgrader.readVersion(getResourceForVersion("14")));
        assertEquals("15", upgrader.readVersion(getResourceForVersion("15")));
        assertEquals("16", upgrader.readVersion(getResourceForVersion("16")));
        assertEquals("6", upgrader.readVersion(getClass().getResource("test-map-v6.map.xml")));
    }

    @Test
    public void readVersion_NotAProject() throws Exception {
        File pom = new File(tempDir, "pom.xml");
        Files.writeString(pom.toPath(), """
                <?xml version="1.0" encoding="UTF-8"?>
                <project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion></project>""");
        URL pomUrl = pom.toURI().toURL();
        ConfigurationException e = assertThrows(ConfigurationException.class, () -> upgrader.readVersion(pomUrl));
        assertEquals(pomUrl + " is not a Cayenne project", e.getUnlabeledMessage());

        File text = new File(tempDir, "text.xml");
        Files.writeString(text.toPath(), "not XML");
        URL textUrl = text.toURI().toURL();
        e = assertThrows(ConfigurationException.class, () -> upgrader.readVersion(textUrl));
        assertEquals(textUrl + " is not a Cayenne project", e.getUnlabeledMessage());
    }

    @ParameterizedTest
    @CsvSource({
        "1.2.3.4,   1.234",
        "1.0.0.0.4, 1.0004",
        "10,        10.0"
    })
    public void decodeVersion(String version, double expected) {
        assertEquals(expected, ProjectFileUpgrader.decodeVersion(version), 0.000001);
    }

    @Test
    public void upgradeProjectDOM() {
        UpgradeContext context = upgrader.upgradeProjectDOM(getResourceForVersion("9"), "9");

        Element root = context.getDocument().getDocumentElement();
        assertFalse(root.hasAttribute("project-version"));
        assertEquals("http://cayenne.apache.org/schema/15/project", root.getAttribute("xmlns"));

        // the DataMap files are upgraded and moved into the project
        assertEquals(0, root.getElementsByTagName("map").getLength());
        List<Element> dataMaps = childElements(root, "dataMap");
        assertEquals(List.of("testProjectMap1_1", "testProjectMap1_2"),
                dataMaps.stream().map(e -> e.getAttribute("name")).toList());
        for (Element dataMap : dataMaps) {
            assertFalse(dataMap.hasAttribute("xmlns"));
            assertFalse(dataMap.hasAttribute("xsi:schemaLocation"));
            assertEquals(1, dataMap.getElementsByTagName("dbEntity").getLength());
        }
        assertEquals(List.of("testProjectMap1_1.map.xml", "testProjectMap1_2.map.xml"), context.getObsoleteFiles());

        UpgradeChange merge = context.getChanges().getLast();
        assertFalse(merge.affectsRuntime());
        assertEquals(List.of(
                "DataMap: testProjectMap1_1 (testProjectMap1_1.map.xml)",
                "DataMap: testProjectMap1_2 (testProjectMap1_2.map.xml)"), merge.details());

        // the version 9 fixture has a Database, which version 13 removes without a replacement
        assertEquals(0, root.getElementsByTagName("node").getLength());
        assertEquals(1, context.getChanges().stream().filter(UpgradeChange::affectsRuntime).count());
    }

    @Test
    public void upgradeDataMapDOM() {
        URL resource = getClass().getResource("test-map-v9.map.xml");

        UpgradeContext context = upgrader.upgradeDataMapDOM(resource, "9");
        Element root = context.getDocument().getDocumentElement();
        assertEquals("dataMap", root.getNodeName());
        assertFalse(root.hasAttribute("project-version"));
        assertEquals("http://cayenne.apache.org/schema/15/dataMap", root.getAttribute("xmlns"));
    }

    private URL getResourceForVersion(String version) {
        return getClass().getResource("cayenne-project-v" + version + ".xml");
    }

    private static List<Element> childElements(Element parent, String name) {
        List<Element> elements = new ArrayList<>();
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element element && name.equals(element.getNodeName())) {
                elements.add(element);
            }
        }
        return elements;
    }
}
