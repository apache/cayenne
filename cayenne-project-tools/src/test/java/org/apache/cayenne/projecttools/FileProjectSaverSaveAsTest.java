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
import org.apache.cayenne.project.ConfigurationNameMapper;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.project.ProjectLoadingMode;
import org.apache.cayenne.project.DefaultConfigurationNameMapper;
import org.apache.cayenne.project.upgrade.ProjectFileUpgrader;
import org.apache.cayenne.project.xml.XMLProjectLoader;
import org.apache.cayenne.project.xml.XMLReaderProvider;
import org.apache.cayenne.di.AdhocObjectFactory;
import org.apache.cayenne.di.ClassLoaderManager;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.di.spi.DefaultAdhocObjectFactory;
import org.apache.cayenne.di.spi.DefaultClassLoaderManager;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.project.cgen.CgenDescriptor;
import org.apache.cayenne.project.cgen.CgenPaths;
import org.apache.cayenne.resource.Resource;
import org.apache.cayenne.resource.URLResource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xml.sax.XMLReader;

import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

public class FileProjectSaverSaveAsTest {

    @TempDir
    public File tempDir;

    @Test
    public void saveAs() throws Exception {

        FileProjectSaver saver = new FileProjectSaver();

        Injector injector = DIBootstrap.createInjector(testModule());
        injector.injectMembers(saver);

        String testConfigName = "PROJECT2";
        String baseUrl = getClass().getPackage().getName().replace('.', '/');
        URL url = getClass().getClassLoader().getResource(
                baseUrl + "/cayenne-" + testConfigName + ".xml");

        Resource source = new URLResource(url);
        Project project = injector.getInstance(ProjectLoader.class).load(source);

        saver.saveAs(project, new URLResource(tempDir.toURI().toURL()));

        File rootFile = new File(tempDir, "cayenne-PROJECT2.xml");
        assertTrue(rootFile.exists());
        assertTrue(rootFile.length() > 0);

        // the DataMaps are saved in the project file
        assertEquals(List.of("cayenne-PROJECT2.xml"), List.of(tempDir.list()));
        String xml = Files.readString(rootFile.toPath());
        assertTrue(xml.contains("<dataMap name=\"testProjectMap2_1\""), xml);
        assertTrue(xml.contains("<dataMap name=\"testProjectMap2_2\""), xml);
    }

    @Test
    public void saveAs_RecoverFromSaveError() throws Exception {

        FileProjectSaver saver = new FileProjectSaver() {

            @Override
            File saveToTempFile(Project project, File targetFile) {
                throw new CayenneRuntimeException("Test Exception");
            }
        };

        Injector injector = DIBootstrap.createInjector(testModule());
        injector.injectMembers(saver);

        String testConfigName = "PROJECT2";
        String baseUrl = getClass().getPackage().getName().replace('.', '/');
        URL url = getClass().getClassLoader().getResource(
                baseUrl + "/cayenne-" + testConfigName + ".xml");

        Resource source = new URLResource(url);
        Project project = injector.getInstance(ProjectLoader.class).load(source);

        assertEquals(0, tempDir.list().length);

        assertThrows(CayenneRuntimeException.class,
                () -> saver.saveAs(project, new URLResource(tempDir.toURI().toURL())));

        assertEquals(0, tempDir.list().length);
    }

    @Test
    public void saveAs_KeepsCgenOutputDir() throws Exception {
        File oldDir = new File(tempDir, "old");
        File newDir = Files.createDirectories(tempDir.toPath().resolve(Path.of("new", "project"))).toFile();
        Resource source = copyProject("PROJECT2", oldDir);

        FileProjectSaver saver = new FileProjectSaver();
        Injector injector = DIBootstrap.createInjector(testModule());
        injector.injectMembers(saver);

        Project project = injector.getInstance(ProjectLoader.class).load(source);
        DataMap dataMap = project.getDataMap("testProjectMap2_1");
        CgenDescriptor relative = new CgenDescriptor();
        relative.setName("Relative");
        relative.setDestDir("../java");
        dataMap.addCgenDescriptor(relative);
        CgenDescriptor absolute = new CgenDescriptor();
        absolute.setName("Absolute");
        absolute.setDestDir(new File(tempDir, "generated").getAbsolutePath());
        dataMap.addCgenDescriptor(absolute);
        CgenDescriptor notSet = new CgenDescriptor();
        notSet.setName("NotSet");
        dataMap.addCgenDescriptor(notSet);

        saver.saveAs(project, new URLResource(newDir.toURI().toURL()));

        String xml = Files.readString(new File(newDir, "cayenne-PROJECT2.xml").toPath());
        assertTrue(xml.contains("<destDir>../../java</destDir>"), xml);
        assertTrue(xml.contains("<destDir>../../generated</destDir>"), xml);
        assertTrue(xml.contains("<destDir>../../old</destDir>"), xml);

        Path projectDir = CgenPaths.projectDir(dataMap).orElseThrow();
        assertEquals(newDir.toPath(), projectDir);
        assertEquals(tempDir.toPath().resolve("java"), projectDir.resolve(relative.getDestDir()).normalize());
        assertEquals(tempDir.toPath().resolve("generated"), projectDir.resolve(absolute.getDestDir()).normalize());
        assertEquals(oldDir.toPath(), projectDir.resolve(notSet.getDestDir()).normalize());
    }

    /**
     * A never saved DataMap saved to a Maven resource directory gets the Maven source directory.
     */
    @Test
    public void saveAs_NeverSavedDataMapInMavenTree() throws Exception {
        File resourceDir = Files.createDirectories(tempDir.toPath().resolve(Path.of("src", "main", "resources")))
                .toFile();

        FileProjectSaver saver = new FileProjectSaver();
        DIBootstrap.createInjector(testModule()).injectMembers(saver);

        DataMap dataMap = new DataMap("newMap");
        CgenDescriptor descriptor = new CgenDescriptor();
        dataMap.addCgenDescriptor(descriptor);
        Project project = new Project();
        project.setName("newProject");
        project.getDataMaps().add(dataMap);

        saver.saveAs(project, new URLResource(resourceDir.toURI().toURL()));

        String xml = Files.readString(new File(resourceDir, "cayenne-newProject.xml").toPath());
        assertTrue(xml.contains("<destDir>../java</destDir>"), xml);
        assertEquals("../java", descriptor.getDestDir());
    }

    @Test
    public void saveAs_NeverSavedDataMap() throws Exception {
        File dir = Files.createDirectories(tempDir.toPath().resolve("project")).toFile();

        FileProjectSaver saver = new FileProjectSaver();
        DIBootstrap.createInjector(testModule()).injectMembers(saver);

        DataMap dataMap = new DataMap("newMap");
        dataMap.addCgenDescriptor(new CgenDescriptor());
        Project project = new Project();
        project.setName("newProject");
        project.getDataMaps().add(dataMap);

        saver.saveAs(project, new URLResource(dir.toURI().toURL()));

        String xml = Files.readString(new File(dir, "cayenne-newProject.xml").toPath());
        assertTrue(xml.contains("<destDir>.</destDir>"), xml);
    }

    /**
     * Settings shared by two DataMaps are rebased once.
     */
    @Test
    public void saveAs_SharedCgenSettings() throws Exception {
        File oldDir = new File(tempDir, "old");
        File newDir = Files.createDirectories(tempDir.toPath().resolve(Path.of("new", "project"))).toFile();
        Resource source = copyProject("PROJECT2", oldDir);

        FileProjectSaver saver = new FileProjectSaver();
        Injector injector = DIBootstrap.createInjector(testModule());
        injector.injectMembers(saver);

        Project project = injector.getInstance(ProjectLoader.class).load(source);
        CgenDescriptor shared = new CgenDescriptor();
        shared.setDestDir("../java");
        project.getDataMap("testProjectMap2_1").addCgenDescriptor(shared);
        project.getDataMap("testProjectMap2_2").addCgenDescriptor(shared);

        saver.saveAs(project, new URLResource(newDir.toURI().toURL()));

        assertEquals("../../java", shared.getDestDir());
        String xml = Files.readString(new File(newDir, "cayenne-PROJECT2.xml").toPath());
        assertEquals(2, xml.split("<destDir>../../java</destDir>", -1).length - 1, xml);
    }

    @Test
    public void saveAs_FailedSaveKeepsCgenOutputDirs() throws Exception {
        File oldDir = new File(tempDir, "old");
        File newDir = Files.createDirectories(tempDir.toPath().resolve(Path.of("new", "project"))).toFile();
        Resource source = copyProject("PROJECT2", oldDir);

        FileProjectSaver failingSaver = new FileProjectSaver() {

            @Override
            File saveToTempFile(Project project, File targetFile) {
                throw new CayenneRuntimeException("Test Exception");
            }
        };
        Injector injector = DIBootstrap.createInjector(testModule());
        injector.injectMembers(failingSaver);

        Project project = injector.getInstance(ProjectLoader.class).load(source);
        DataMap dataMap = project.getDataMap("testProjectMap2_1");
        List<CgenDescriptor> descriptors = addCgenDescriptors(dataMap);
        List<String> destDirs = descriptors.stream().map(CgenDescriptor::getDestDir).toList();
        List<Path> outputDirs = outputDirs(dataMap);

        assertThrows(CayenneRuntimeException.class,
                () -> failingSaver.saveAs(project, new URLResource(newDir.toURI().toURL())));

        assertEquals(destDirs, descriptors.stream().map(CgenDescriptor::getDestDir).toList());
        assertEquals(outputDirs, outputDirs(dataMap));

        FileProjectSaver saver = new FileProjectSaver();
        injector.injectMembers(saver);
        saver.save(project);

        String xml = Files.readString(new File(oldDir, "cayenne-PROJECT2.xml").toPath());
        assertTrue(xml.contains("<destDir>../java</destDir>"), xml);
        assertTrue(xml.contains("<destDir>../generated</destDir>"), xml);
        assertTrue(xml.contains("<destDir>.</destDir>"), xml);
    }

    // a relative, an absolute and an unset output directory
    private List<CgenDescriptor> addCgenDescriptors(DataMap dataMap) {
        CgenDescriptor relative = new CgenDescriptor();
        relative.setDestDir("../java");
        CgenDescriptor absolute = new CgenDescriptor();
        absolute.setDestDir(new File(tempDir, "generated").getAbsolutePath());
        CgenDescriptor notSet = new CgenDescriptor();

        List<CgenDescriptor> descriptors = List.of(relative, absolute, notSet);
        descriptors.forEach(dataMap::addCgenDescriptor);
        return descriptors;
    }

    private static List<Path> outputDirs(DataMap dataMap) {
        Path projectDir = CgenPaths.projectDir(dataMap).orElseThrow();
        return dataMap.getCgenDescriptors().stream()
                .map(descriptor -> projectDir.resolve(Objects.requireNonNullElse(descriptor.getDestDir(), ""))
                        .normalize())
                .toList();
    }

    private static Module testModule() {
        return binder -> {
            binder.bind(ClassLoaderManager.class).to(DefaultClassLoaderManager.class);
            binder.bind(AdhocObjectFactory.class).to(DefaultAdhocObjectFactory.class);
            binder.bind(ProjectFileUpgrader.class).to(ProjectFileUpgrader.class);
            binder.bind(ProjectLoader.class).to(XMLProjectLoader.class);
            binder.bind(ConfigurationNameMapper.class).to(DefaultConfigurationNameMapper.class);
            binder.bind(ProjectLoadingMode.class).toInstance(ProjectLoadingMode.FULL);
            binder.bind(XMLReader.class).toProviderInstance(new XMLReaderProvider(false)).withoutScope();
        };
    }

    private Resource copyProject(String projectName, File dir) throws Exception {
        Files.createDirectories(dir.toPath());
        String file = "cayenne-" + projectName + ".xml";
        String packagePath = getClass().getPackage().getName().replace('.', '/');
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(packagePath + "/" + file)) {
            Files.copy(in, new File(dir, file).toPath());
        }
        return new URLResource(new File(dir, file).toURI().toURL());
    }
}
