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

package org.apache.cayenne.modeler.pref;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PrefsLocatorTest {

    private final Preferences root = Preferences.userRoot()
            .node("cayenne-test/" + UUID.randomUUID().toString().replace("-", ""));
    private final PrefsLocator locator = new PrefsLocator(root);

    @AfterEach
    public void cleanup() throws BackingStoreException {
        root.removeNode();
    }

    @Test
    public void modelerRootIsUnderAllRoot() {
        assertTrue(locator.modelerRoot().absolutePath().endsWith("/v5"));
    }

    @Test
    public void appNodeNullReturnsAppRoot() {
        assertTrue(locator.appNode(null).absolutePath().endsWith("/v5/app"));
    }

    @Test
    public void appNodeEmptyReturnsAppRoot() {
        assertTrue(locator.appNode("").absolutePath().endsWith("/v5/app"));
    }

    @Test
    public void appNodeDescendsIntoSubtree() {
        assertTrue(locator.appNode("foo/bar").absolutePath().endsWith("/v5/app/foo/bar"));
    }

    @Test
    public void projectNodeIncludesId() {
        assertTrue(locator.projectNode("abc123").absolutePath().endsWith("/v5/project/abc123"));
    }

    @Test
    public void dataMapNodeUnderProject() {
        assertTrue(locator.dataMapNode("abc123", "map").absolutePath()
                .endsWith("/v5/project/abc123/dataMaps/" + PreferenceNodeIds.idForName("map")));
    }

    @Test
    public void dataMapNodeInvalidName() {
        String name = locator.dataMapNode("abc123", "a/b").name();
        assertFalse(name.contains("/"));
        assertNotEquals(name, locator.dataMapNode("abc123", "a_b").name());
    }

    @Test
    public void copyV5DataMapNode() throws BackingStoreException {
        String v5Path = "org/apache/cayenne/modeler/v5/datamap/" + PreferenceNodeIds.idForPath("/work/map.map.xml");
        root.node(v5Path).node("dbConnector").put("url", "jdbc:x");

        String projectId = PreferenceNodeIds.idForPath("/work/cayenne-project.xml");
        locator.copyV5DataMapNodeIfNeeded(projectId, "/work/cayenne-project.xml", "map");
        Preferences node = locator.dataMapNode(projectId, "map");

        assertEquals("jdbc:x", node.node("dbConnector").get("url", null));

        // the Modeler 5.0 keeps its preferences
        assertTrue(root.nodeExists(v5Path));
        node.node("dbConnector").put("url", "jdbc:y");
        assertEquals("jdbc:x", root.node(v5Path).node("dbConnector").get("url", null));
    }

    @Test
    public void copyV5DataMapNodeKeepsExistingNode() {
        String projectId = PreferenceNodeIds.idForPath("/work/cayenne-project.xml");
        locator.dataMapNode(projectId, "map").put("k", "new");
        root.node("org/apache/cayenne/modeler/v5/datamap/" + PreferenceNodeIds.idForPath("/work/map.map.xml"))
                .put("k", "v5");

        locator.copyV5DataMapNodeIfNeeded(projectId, "/work/cayenne-project.xml", "map");

        assertEquals("new", locator.dataMapNode(projectId, "map").get("k", null));
    }

    @Test
    public void copyV5DataMapNodeNoV5Node() throws BackingStoreException {
        String projectId = PreferenceNodeIds.idForPath("/work/cayenne-project.xml");
        locator.copyV5DataMapNodeIfNeeded(projectId, "/work/cayenne-project.xml", "map");

        assertFalse(root.nodeExists("org/apache/cayenne/modeler/v5/project/" + projectId));
    }

    @Test
    public void handshakeNodeExistsFalseByDefault() {
        assertFalse(locator.handshakeNodeExists("nonce-x"));
    }

    @Test
    public void handshakeNodeExistsTrueAfterWrite() throws BackingStoreException {
        locator.handshakeNode("nonce-y").put("pid", "123");
        root.flush();

        assertTrue(locator.handshakeNodeExists("nonce-y"));
    }

    @Test
    public void handshakeRootNodeExistsFalseByDefault() {
        assertFalse(locator.handshakeRootNodeExists());
    }

    @Test
    public void handshakeRootNodeExistsTrueAfterWrite() throws BackingStoreException {
        locator.handshakeNode("any-nonce").put("pid", "1");
        root.flush();

        assertTrue(locator.handshakeRootNodeExists());
    }
}
