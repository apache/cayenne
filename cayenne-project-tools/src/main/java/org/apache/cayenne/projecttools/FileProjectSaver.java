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
package org.apache.cayenne.projecttools;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.project.ConfigurationNameMapper;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.cgen.CgenDescriptor;
import org.apache.cayenne.project.cgen.CgenPaths;
import org.apache.cayenne.project.upgrade.UpgradeHandler;
import org.apache.cayenne.resource.Resource;
import org.apache.cayenne.resource.URLResource;
import org.apache.cayenne.util.Util;
import org.apache.cayenne.util.XMLEncoder;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.UnsupportedEncodingException;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * A ProjectSaver saving the project XML to the file system.
 *
 * @since 3.1
 */
public class FileProjectSaver implements ProjectSaver {

    @Inject
    protected ConfigurationNameMapper nameMapper;

    protected String fileEncoding;

    public FileProjectSaver() {
        // this is not configurable yet... probably doesn't have to be
        fileEncoding = "UTF-8";
    }

    @Override
    public String getSupportedVersion() {
        return UpgradeHandler.CURRENT_VERSION;
    }

    @Override
    public void save(Project project) {
        save(project, project.getConfigurationSource(), true);
    }

    @Override
    public void saveAs(Project project, Resource baseDirectory) {
        if (baseDirectory == null) {
            throw new NullPointerException("Null 'baseDirectory'");
        }
        save(project, baseDirectory, false);
    }

    // "deleteRenamed" - whether to delete the file at the old location, if the project was renamed
    void save(Project project, Resource baseResource, boolean deleteRenamed) {
        if (baseResource == null) {
            throw new CayenneRuntimeException("Project '%s' has no location to save it to", project.getName());
        }

        Resource sourceResource = project.getConfigurationSource();
        String targetLocation = nameMapper.configurationLocation(project.getName());
        File targetFile = targetFile(baseResource.getRelativeResource(targetLocation));
        checkAccess(targetFile);

        Map<CgenDescriptor, String> originalCgenOutputDirs = new IdentityHashMap<>();
        File tempFile = null;
        boolean saved = false;
        try {
            rebaseCgenOutputDirs(project, targetFile, originalCgenOutputDirs);
            tempFile = saveToTempFile(project, targetFile);
            saveCommit(project, tempFile, targetFile);
            saved = true;
        } finally {
            if (!saved) {
                originalCgenOutputDirs.forEach(CgenDescriptor::setDestDir);
            }

            if (tempFile != null && tempFile.exists()) {
                tempFile.delete();
            }
        }

        if (deleteRenamed) {
            try {
                clearRenamedFile(sourceResource, targetFile);
            } catch (IOException ex) {
                throw new CayenneRuntimeException(ex);
            }
        }
    }

    // the target is always a file, even if the source is an abstract resource
    File targetFile(Resource targetResource) {
        URL targetUrl = targetResource.getURL();
        try {
            return Util.toFile(targetUrl);
        } catch (IllegalArgumentException e) {
            throw new CayenneRuntimeException("Can't save configuration to the following location: '%s'. "
                    + "Is this a valid file location?. (%s)", e, targetUrl, e.getMessage());
        }
    }

    void checkAccess(File targetFile) {
        File parent = targetFile.getParentFile();
        if (!parent.exists()) {
            if (!parent.mkdirs()) {
                throw new CayenneRuntimeException("Error creating directory tree for '%s'", parent.getAbsolutePath());
            }
        }

        if (targetFile.isDirectory()) {
            throw new CayenneRuntimeException("Target file '%s' is a directory", targetFile.getAbsolutePath());
        }

        if (targetFile.exists() && !targetFile.canWrite()) {
            throw new CayenneRuntimeException("Can't write to file '%s'", targetFile.getAbsolutePath());
        }
    }

    /**
     * Rebases the cgen output directories of the project DataMaps to the target project directory. Must run before
     * the project is written.
     *
     * @param originalOutputDirs collects the original directories to restore them if the save fails
     */
    void rebaseCgenOutputDirs(Project project, File targetFile, Map<CgenDescriptor, String> originalOutputDirs) {
        Path oldRoot = CgenPaths.resourceDir(project.getConfigurationSource()).orElse(null);
        Path newRoot = targetFile.getParentFile().toPath();
        for (DataMap dataMap : project.getDataMaps()) {
            for (CgenDescriptor descriptor : dataMap.getCgenDescriptors()) {
                if (!originalOutputDirs.containsKey(descriptor)) {
                    originalOutputDirs.put(descriptor, descriptor.getDestDir());
                    descriptor.setDestDir(CgenPaths.rebase(descriptor.getDestDir(), oldRoot, newRoot));
                }
            }
        }
    }

    File saveToTempFile(Project project, File targetFile) {

        String name = targetFile.getName();
        if (name.length() < 3) {
            name = "cayenne-project";
        }

        File tempFile;
        try {
            tempFile = File.createTempFile(name, null, targetFile.getParentFile());
        } catch (IOException e) {
            throw new CayenneRuntimeException("Error creating temp file (%s)", e, e.getMessage());
        }

        try (PrintWriter printWriter = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(tempFile), fileEncoding))) {
            XMLEncoder encoder = new XMLEncoder(printWriter, "\t");
            encoder.println("<?xml version=\"1.0\" encoding=\"utf-8\"?>");
            project.encodeAsXML(encoder);
        } catch (UnsupportedEncodingException e) {
            throw new CayenneRuntimeException("Unsupported encoding '%s' (%s)", e, fileEncoding, e.getMessage());
        } catch (FileNotFoundException e) {
            throw new CayenneRuntimeException("File not found '%s' (%s)", e, tempFile.getAbsolutePath(),
                    e.getMessage());
        }

        return tempFile;
    }

    void saveCommit(Project project, File tempFile, File targetFile) {

        // Per CAY-2119, this is an ugly hack to force Windows to unlock the file that was previously locked by
        // our process. Without it, the delete operation downstream would fail
        System.gc();

        if (targetFile.exists()) {
            if (!targetFile.delete()) {
                throw new CayenneRuntimeException("Unable to remove old master file '%s'",
                        targetFile.getAbsolutePath());
            }
        }

        if (!tempFile.renameTo(targetFile)) {
            throw new CayenneRuntimeException("Unable to move '%s' to '%s'", tempFile.getAbsolutePath(),
                    targetFile.getAbsolutePath());
        }

        try {
            project.setConfigurationSource(new URLResource(targetFile.toURI().toURL()));
        } catch (MalformedURLException e) {
            throw new CayenneRuntimeException("Malformed URL for file '%s'", e, targetFile.getAbsolutePath());
        }
    }

    // deletes the old file of a renamed project
    private void clearRenamedFile(Resource sourceResource, File targetFile) throws IOException {
        if (sourceResource == null) {
            return;
        }

        File sourceFile;
        try {
            sourceFile = Util.toFile(sourceResource.getURL());
        } catch (IllegalArgumentException e) {
            // ignore non-file configurations...
            return;
        }

        if (sourceFile.exists() && !isSameFile(sourceFile, targetFile)) {
            if (!sourceFile.delete()) {
                throw new CayenneRuntimeException("Could not delete file '%s'", sourceFile.getCanonicalPath());
            }
        }
    }

    private static boolean isSameFile(File file1, File file2) throws IOException {
        return file1.exists() && file2.exists() && file1.getCanonicalPath().equals(file2.getCanonicalPath());
    }
}
