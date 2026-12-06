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

import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Resolves common types of preference nodes against the common root.
 */
public final class PrefsLocator {

    private static final String ALL_ROOT = "org/apache/cayenne/modeler";

    // TODO: move under MODELER_ROOT?
    private static final String HANDSHAKE_ROOT = ALL_ROOT + "/mcp-handshake";

    private static final String MODELER_ROOT = ALL_ROOT + "/v5";
    private static final String APP_ROOT = MODELER_ROOT + "/app";
    private static final String PROJECT_ROOT = MODELER_ROOT + "/project";

    // the DataMaps of a project, keyed by name, under the project node
    private static final String DATAMAPS_NODE = "dataMaps";

    // the DataMap preferences of the Modeler 5.0, keyed by the DataMap file. Only read, to copy them to 6.0
    private static final String V5_DATAMAP_ROOT = MODELER_ROOT + "/datamap";

    private final Preferences root;

    public PrefsLocator() {
        this(Preferences.userRoot());
    }

    /**
     * Test-friendly constructor letting callers point the locator at an isolated
     * preferences subtree instead of {@link Preferences#userRoot()}.
     */
    public PrefsLocator(Preferences root) {
        this.root = root;
    }

    /**
     * The root of the Modeler's preferences' tree.
     */
    public Preferences modelerRoot() {
        return root.node(MODELER_ROOT);
    }

    /**
     * Returns a node under {@code v5/app}, optionally descending into a subtree.
     * Pass {@code null} or empty for the {@code app} node itself.
     */
    public Preferences appNode(String relativePath) {
        Preferences appRoot = root.node(APP_ROOT);
        return relativePath == null || relativePath.isEmpty() ? appRoot : appRoot.node(relativePath);
    }

    /**
     * Returns the preferences node for the project with the given id. The id is preferences node name derived from
     * the project's absolute XML path — a truncated SHA-256 hash with a sanitized basename suffix.
     */
    public Preferences projectNode(String projectId) {
        return root.node(PROJECT_ROOT).node(projectId);
    }

    /**
     * Returns the preferences node of the DataMap with the given name, under the node of the project with the given
     * id (see {@link #projectNode(String)}).
     *
     * @since 6.0
     */
    public Preferences dataMapNode(String projectId, String dataMapName) {
        return projectNode(projectId).node(DATAMAPS_NODE).node(PreferenceNodeIds.idForName(dataMapName));
    }

    /**
     * Copies the preferences of the DataMap of the project with the given absolute path that the Modeler 5.0 stored
     * under the id of the DataMap file, unless the DataMap already has the preferences under its project. Call it
     * before looking up the DataMap preferences with {@link #dataMapNode(String, String)}.
     *
     * @param projectId the id of the project, i.e. {@link PreferenceNodeIds#idForPath(String)} of the project path,
     *                  passed in, as the caller needs it for the lookup anyway
     * @since 6.0
     */
    public void copyV5DataMapNodeIfNeeded(String projectId, String projectPath, String dataMapName) {

        // Ugly, but there's no better way: the Modeler 5.0 keyed the DataMap preferences by the path of the DataMap
        // file ("<dir>/<name>.map.xml"), so we can only migrate it in the context of a project
        String dataMapPath = PROJECT_ROOT + "/" + projectId + "/" + DATAMAPS_NODE + "/"
                + PreferenceNodeIds.idForName(dataMapName);
        if (nodeExists(dataMapPath)) {
            return;
        }

        // the id of the "<name>.map.xml" file next to the project file
        String canonicalProjectPath = PreferenceNodeIds.canonicalize(projectPath);
        String projectDir = canonicalProjectPath.substring(0, canonicalProjectPath.lastIndexOf('/') + 1);
        String v5Id = PreferenceNodeIds.idForPath(projectDir + dataMapName + ".map.xml");
        if (nodeExists(V5_DATAMAP_ROOT + "/" + v5Id)) {
            PrefsCopier.copy(root.node(V5_DATAMAP_ROOT + "/" + v5Id), root.node(dataMapPath));
        }
    }

    private boolean nodeExists(String path) {
        try {
            return root.nodeExists(path);
        } catch (BackingStoreException e) {
            return false;
        }
    }

    public Preferences handshakeNode(String nonce) {
        return root.node(HANDSHAKE_ROOT).node(nonce);
    }

    /**
     * Returns the handshake namespace root node. Only call this after confirming the
     * node exists via {@link #handshakeRootNodeExists()}.
     */
    public Preferences handshakeRootNode() {
        return root.node(HANDSHAKE_ROOT);
    }

    /**
     * Returns {@code true} if the per-nonce handshake node exists without creating it.
     * Returns {@code false} if the backing store cannot be queried.
     */
    public boolean handshakeNodeExists(String nonce) {
        try {
            return root.nodeExists(HANDSHAKE_ROOT + "/" + nonce);
        } catch (BackingStoreException e) {
            return false;
        }
    }

    /**
     * Returns {@code true} if the handshake namespace root node exists without creating it.
     * Returns {@code false} if the backing store cannot be queried.
     */
    public boolean handshakeRootNodeExists() {
        try {
            return root.nodeExists(HANDSHAKE_ROOT);
        } catch (BackingStoreException e) {
            return false;
        }
    }
}
