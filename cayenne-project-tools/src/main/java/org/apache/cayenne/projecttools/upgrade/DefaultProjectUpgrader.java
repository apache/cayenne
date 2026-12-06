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

package org.apache.cayenne.projecttools.upgrade;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.project.ProjectLoadingMode;
import org.apache.cayenne.project.upgrade.UpgradeContext;
import org.apache.cayenne.project.upgrade.ProjectFileUpgrader;
import org.apache.cayenne.project.upgrade.UpgradeHandler;
import org.apache.cayenne.project.upgrade.UpgradeType;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.EntityResolver;
import org.apache.cayenne.projecttools.ProjectSaver;
import org.apache.cayenne.util.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.xml.transform.Result;
import javax.xml.transform.Source;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.util.Map;

/**
 * Upgrades project files permanently, rewriting the XML on disk. The actual upgrade is done by the
 * {@link ProjectFileUpgrader} shared with the runtime.
 *
 * @since 4.1
 */
public class DefaultProjectUpgrader implements ProjectUpgrader {

    private static final Logger LOGGER = LoggerFactory.getLogger(DefaultProjectUpgrader.class);

    // the latest Cayenne release whose CayenneModeler can upgrade a given old project version
    private static final Map<String, String> INTERMEDIATE_UPGRADE_RELEASES = Map.of(
            "1.0", "3.0",
            "1.1", "3.0",
            "1.2", "3.0",
            "2.0", "3.0",
            "3.0.0.1", "3.1",
            "6", "4.2",
            "7", "4.2",
            "8", "4.2");

    @Inject
    private ProjectSaver projectSaver;

    @Inject
    private ProjectLoader loader;

    @Inject
    private ProjectFileUpgrader upgrader;

    @Inject
    private ProjectLoadingMode loadingMode;

    @Override
    public PreUpgradeState checkUpgradeNeeded(File projectFile) {
        String version = upgrader.readVersion(url(projectFile));
        UpgradeType upgradeType = upgrader.checkUpgradeNeeded(version);
        boolean intermediate = upgradeType == UpgradeType.INTERMEDIATE_UPGRADE_NEEDED;
        return new PreUpgradeState(
                upgradeType,
                version,
                UpgradeHandler.CURRENT_VERSION,
                intermediate ? UpgradeHandler.MIN_SUPPORTED_VERSION : null,
                intermediate ? INTERMEDIATE_UPGRADE_RELEASES.get(version) : null);
    }

    @Override
    public PostUpgradeState upgrade(File projectFile) {
        // a runtime-only load would drop the tool-only parts on save
        if (loadingMode != ProjectLoadingMode.FULL) {
            throw new CayenneRuntimeException("Upgrading project files requires the %s project loading mode, "
                    + "but the current mode is %s. Enable it with 'CoreModule.extend(binder).loadFullProjectModel()'",
                    ProjectLoadingMode.FULL, loadingMode);
        }

        URL url = url(projectFile);
        String version = upgrader.readVersion(url);

        // upgrade and save the project DOM, that includes all its DataMaps
        UpgradeContext context = upgrader.upgradeProjectDOM(url, version);
        saveDocument(context);
        deleteObsoleteFiles(context);

        // load the model back from the upgraded XML and save once again via the project saver,
        // which normalizes the XML to minimize the final diff
        Project project = loadProject(url);
        projectSaver.save(project);

        return new PostUpgradeState(context.getChanges());
    }

    protected Project loadProject(URL url) {
        Project project = loader.load(url);

        // link all datamaps, or else we will lose cross-datamaps relationships
        EntityResolver resolver = new EntityResolver();
        for (DataMap dataMap : project.getDataMaps()) {
            resolver.addDataMap(dataMap);
            dataMap.setNamespace(resolver);
        }

        return project;
    }

    protected void deleteObsoleteFiles(UpgradeContext context) {
        File directory = Util.toFile(context.getSource()).getParentFile();
        for (String relativePath : context.getObsoleteFiles()) {
            File file = new File(directory, relativePath);
            try {
                if (!Files.deleteIfExists(file.toPath())) {
                    LOGGER.warn("Obsolete file not found, skipping deletion: {}", file);
                }
            } catch (IOException e) {
                LOGGER.warn("Can't delete obsolete file {}", file, e);
            }
        }
    }

    protected void saveDocument(UpgradeContext context) {
        try {
            Source input = new DOMSource(context.getDocument());
            Result output = new StreamResult(Util.toFile(context.getSource()));
            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.transform(input, output);
        } catch (Exception ex) {
            LOGGER.warn("Can't save the document: ", ex);
        }
    }

    private static URL url(File file) {
        try {
            return file.toURI().toURL();
        } catch (MalformedURLException e) {
            throw new CayenneRuntimeException("Invalid project file '%s'", e, file);
        }
    }
}
