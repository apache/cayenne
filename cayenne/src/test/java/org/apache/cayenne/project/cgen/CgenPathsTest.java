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

package org.apache.cayenne.project.cgen;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.resource.URLResource;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CgenPathsTest {

    private static Path absolute(String path) {
        return Path.of(path).toAbsolutePath();
    }

    private static Path resolve(Path root, String destDir) {
        return root.resolve(destDir).normalize();
    }

    /**
     * An unset output directory keeps pointing at the old root.
     */
    @Test
    public void rebase_ExistingRootOverride() {
        Path newRoot = absolute("/tmp/src/main/resources");

        String destDir = CgenPaths.rebase(null, absolute("/tmp/src/main/java"), newRoot);

        assertEquals("../java", destDir);
        assertEquals(absolute("/tmp/src/main/java"), resolve(newRoot, destDir));
    }

    @Test
    public void rebase_ExistingRootAndRelPath() {
        Path newRoot = absolute("/tmp/src/main/resources");

        String destDir = CgenPaths.rebase("", absolute("/tmp/src/main/java"), newRoot);

        assertEquals("../java", destDir);
        assertEquals(absolute("/tmp/src/main/java"), resolve(newRoot, destDir));
    }

    /**
     * With no old root, the output directory is the Maven source directory.
     */
    @Test
    public void rebase_EmptyRootInMavenTree() {
        Path newRoot = absolute("/tmp/src/main/resources");

        String destDir = CgenPaths.rebase(null, null, newRoot);

        assertEquals("../java", destDir);
        assertEquals(absolute("/tmp/src/main/java"), resolve(newRoot, destDir));
    }

    @Test
    public void rebase_EmptyRootInMavenTestTree() {
        Path newRoot = absolute("/tmp/src/test/resources");

        assertEquals("../java", CgenPaths.rebase(null, null, newRoot));
    }

    /**
     * With no old root and outside a Maven tree, the output directory follows the new root.
     */
    @Test
    public void rebase_EmptyRoot() {
        Path newRoot = absolute("/tmp/somefolder");

        String destDir = CgenPaths.rebase(null, null, newRoot);

        assertEquals(".", destDir);
        assertEquals(absolute("/tmp/somefolder"), resolve(newRoot, destDir));
    }

    /**
     * With no old root, a configured relative output directory stays relative to the new root.
     */
    @Test
    public void rebase_RelativeWithoutRoot() {
        assertEquals("gen", CgenPaths.rebase("gen", null, absolute("/tmp/somefolder")));
        assertEquals("gen", CgenPaths.rebase("gen", null, absolute("/tmp/src/main/resources")));
        assertEquals("../generated", CgenPaths.rebase("../generated", null, absolute("/tmp/src/main/resources")));
        assertEquals(".", CgenPaths.rebase(".", null, absolute("/tmp/src/main/resources")));
        assertEquals("../java", CgenPaths.rebase("", null, absolute("/tmp/src/main/resources")));
    }

    @Test
    public void rebase_AbsoluteOutputDirSurvives() {
        Path newRoot = absolute("/tmp/other/project");

        String destDir = CgenPaths.rebase(absolute("/tmp/generated").toString(), absolute("/tmp/project"), newRoot);

        assertEquals("../../generated", destDir);
        assertEquals(absolute("/tmp/generated"), resolve(newRoot, destDir));
    }

    @Test
    public void rebase_RelativeOutputDirSurvives() {
        Path newRoot = absolute("/tmp/other/project");

        String destDir = CgenPaths.rebase("../java", absolute("/tmp/project/resources"), newRoot);

        assertEquals("../../project/java", destDir);
        assertEquals(absolute("/tmp/project/java"), resolve(newRoot, destDir));
    }

    @Test
    public void rebase_RelativeOutputDirToSibling() {
        Path newRoot = absolute("/tmp/new");

        String destDir = CgenPaths.rebase("../java", absolute("/tmp/old"), newRoot);

        assertEquals("../java", destDir);
        assertEquals(absolute("/tmp/java"), resolve(newRoot, destDir));
    }

    /**
     * Rebasing to the same root normalizes the output directory.
     */
    @Test
    public void rebase_SameRoot() {
        Path root = absolute("/tmp/project");

        assertEquals("../java", CgenPaths.rebase("../java/", root, root));
        assertEquals("out", CgenPaths.rebase(absolute("/tmp/project/out").toString(), root, root));
        assertEquals(".", CgenPaths.rebase(".", root, root));
        assertEquals(".", CgenPaths.rebase(null, root, root));
    }

    @Test
    public void rebase_SameRootRoundTrip() {
        Path root = absolute("/tmp/project");

        for (String destDir : new String[]{".", "../java", "../../java", "cgenConfigTest"}) {
            String saved = CgenPaths.rebase(destDir, root, root);
            assertEquals(destDir, saved);
            assertEquals(saved, CgenPaths.rebase(saved, root, root));
            assertEquals(resolve(root, destDir), resolve(root, saved));
        }
    }

    @Test
    public void encode() {
        Path root = absolute("/tmp/project");

        assertEquals(".", CgenPaths.encode(root, root));
        assertEquals(".", CgenPaths.encode(Path.of(""), root));
        assertEquals("out", CgenPaths.encode(root.resolve("out"), root));
        assertEquals("../java", CgenPaths.encode(absolute("/tmp/java"), root));
        assertEquals("../java", CgenPaths.encode(Path.of("..", "java"), root));
    }

    @Test
    public void encode_NoRoot() {
        assertEquals(".", CgenPaths.encode(Path.of(""), null));
        assertEquals("../java", CgenPaths.encode(Path.of("..", "java"), null));
        assertEquals(absolute("/tmp/java").toString().replace('\\', '/'),
                CgenPaths.encode(absolute("/tmp/java"), null));
    }

    @Test
    public void mavenSourceDir() {
        Path project = absolute("/tmp/project");

        assertEquals(Optional.of(project.resolve(Path.of("src", "main", "java"))),
                CgenPaths.mavenSourceDir(project.resolve(Path.of("src", "main", "resources", "maps"))));
        assertEquals(Optional.of(project.resolve(Path.of("src", "test", "java"))),
                CgenPaths.mavenSourceDir(project.resolve(Path.of("src", "test", "resources"))));
        assertEquals(Optional.empty(), CgenPaths.mavenSourceDir(project));
    }

    @Test
    public void projectDir(@TempDir Path tempDir) throws Exception {
        Path projectFile = Files.createFile(tempDir.resolve("cayenne-test.xml"));
        assertEquals(Optional.of(tempDir), CgenPaths.projectDir(dataMapInProject(projectFile.toUri().toURL())));
    }

    @Test
    public void projectDir_MissingFile(@TempDir Path tempDir) throws Exception {
        URL missing = tempDir.resolve("cayenne-missing.xml").toUri().toURL();
        assertEquals(Optional.of(tempDir), CgenPaths.projectDir(dataMapInProject(missing)));
    }

    @Test
    public void projectDir_NoProject() {
        assertTrue(CgenPaths.projectDir(new DataMap("test")).isEmpty());
    }

    @Test
    public void projectDir_NotSaved() {
        DataMap dataMap = new DataMap("test");
        dataMap.setProject(new Project());
        assertTrue(CgenPaths.projectDir(dataMap).isEmpty());
    }

    @Test
    public void projectDir_NotAFile() throws Exception {
        URL jar = URI.create("jar:file:/tmp/maps.jar!/cayenne-test.xml").toURL();
        assertTrue(CgenPaths.projectDir(dataMapInProject(jar)).isEmpty());

        URL jarWithSpaces = new URL("jar:file:/tmp/my maps.jar!/cayenne-my project.xml");
        assertTrue(CgenPaths.projectDir(dataMapInProject(jarWithSpaces)).isEmpty());
    }

    /**
     * Path.of(..) can resolve a "jar:" URL once a file system is open for the jar.
     */
    @Test
    public void projectDir_JarWithOpenFileSystem(@TempDir Path tempDir) throws Exception {
        URI jar = URI.create("jar:" + tempDir.resolve("maps.jar").toUri());
        try (FileSystem fileSystem = FileSystems.newFileSystem(jar, Map.of("create", "true"))) {
            URI location = URI.create(jar + "!/maps/cayenne-test.xml");
            assertEquals(fileSystem.getPath("/maps/cayenne-test.xml"), Path.of(location));
            assertTrue(CgenPaths.projectDir(dataMapInProject(location.toURL())).isEmpty());
        }
    }

    /**
     * The spaces in the location of a project may be unencoded.
     */
    @Test
    public void projectDir_Spaces(@TempDir Path tempDir) throws Exception {
        Path dir = Files.createDirectory(tempDir.resolve("my maps"));
        URL encoded = dir.resolve("cayenne-my project.xml").toUri().toURL();
        URL unencoded = new URL(encoded.toExternalForm().replace("%20", " "));
        URL resolved = new URLResource(dir.toUri().toURL()).getRelativeResource("cayenne-my project.xml").getURL();
        assertTrue(encoded.toExternalForm().endsWith("/my%20maps/cayenne-my%20project.xml"), encoded.toExternalForm());
        assertTrue(unencoded.toExternalForm().endsWith("/my maps/cayenne-my project.xml"), unencoded.toExternalForm());
        assertTrue(resolved.toExternalForm().endsWith("/my%20maps/cayenne-my project.xml"), resolved.toExternalForm());

        for (URL url : List.of(encoded, unencoded, resolved)) {
            assertEquals(Optional.of(dir), CgenPaths.projectDir(dataMapInProject(url)), url.toExternalForm());
        }
    }

    private static DataMap dataMapInProject(URL projectUrl) {
        Project project = new Project();
        project.setConfigurationSource(new URLResource(projectUrl));
        DataMap dataMap = new DataMap("test");
        dataMap.setProject(project);
        project.getDataMaps().add(dataMap);
        return dataMap;
    }

    /**
     * Path.toUri() gives a "file:" URL with an authority for a Windows UNC path, which java.io.File rejects.
     */
    @Nested
    public class WindowsProjectDirTest {

        @BeforeEach
        public void checkPlatform() {
            Assumptions.assumeTrue(System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("win"));
        }

        @Test
        public void uncPath() throws Exception {
            Path dir = Path.of("\\\\server\\share\\my maps");
            URL projectUrl = dir.resolve("cayenne-project.xml").toUri().toURL();
            assertEquals(Optional.of(dir), CgenPaths.projectDir(dataMapInProject(projectUrl)),
                    projectUrl.toExternalForm());
        }
    }

    @Nested
    public class UnixProjectDirTest {

        @BeforeEach
        public void checkPlatform() {
            Assumptions.assumeFalse(System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("win"));
        }

        /**
         * A "file:" URL with an authority, the form of a Windows UNC path, names no local file here.
         */
        @Test
        public void authority() throws Exception {
            URL projectUrl = new URL("file://server/share/my%20maps/cayenne-project.xml");
            assertTrue(CgenPaths.projectDir(dataMapInProject(projectUrl)).isEmpty());
        }
    }

    /**
     * Windows has more than one filesystem root - drive letters and UNC shares - and {@code relativize()} throws
     * across them. Output directories that cannot be relativized against the root are encoded absolute, unchanged.
     * See CAY-2615 and CAY-2710.
     */
    @Nested
    public class WindowsEncodeTest {

        @BeforeEach
        public void checkPlatform() {
            Assumptions.assumeTrue(System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("win"));
        }

        @Test
        public void equalRootsEqualDirectories() {
            assertEquals(".", CgenPaths.encode(Path.of("C:\\test1\\test2\\test3"),
                    Path.of("C:\\test1\\test2\\test3")));
        }

        @Test
        public void equalRootsNotEqualDirectories() {
            assertEquals("../testAnother", CgenPaths.encode(Path.of("C:\\test1\\test2\\testAnother"),
                    Path.of("C:\\test1\\test2\\test3")));
        }

        @Test
        public void equalRootsEmptyDirectories() {
            assertEquals(".", CgenPaths.encode(Path.of("C:\\"), Path.of("C:\\")));
        }

        @Test
        public void notEqualRootsEqualDirectories() {
            assertEquals("E:/test1/test2/test3", CgenPaths.encode(Path.of("E:\\test1\\test2\\test3"),
                    Path.of("C:\\test1\\test2\\test3")));
        }

        @Test
        public void notEqualRootsNotEqualDirectories() {
            assertEquals("E:/test1/test2/testAnother", CgenPaths.encode(Path.of("E:\\test1\\test2\\testAnother"),
                    Path.of("C:\\test1\\test2\\test3")));
        }

        @Test
        public void notEqualRootsEmptyDirectories() {
            assertEquals("E:/", CgenPaths.encode(Path.of("E:\\"), Path.of("C:\\")));
        }

        /**
         * UNC shares are separate filesystem roots too: same share relativizes, different shares don't.
         */
        @Test
        public void uncShares() {
            Path root = Path.of("\\\\server\\share\\project");
            assertEquals("../java", CgenPaths.encode(Path.of("\\\\server\\share\\java"), root));
            assertEquals("//server/other/java", CgenPaths.encode(Path.of("\\\\server\\other\\java"), root));
        }

        /**
         * A drive-relative path such as {@code C:foo} carries a root but is not absolute, so it cannot be
         * relativized against an absolute root - {@code relativize()} would throw "different type of Path".
         */
        @Test
        public void driveRelativeOutputDirIsNotRelativized() {
            assertEquals("C:foo", CgenPaths.encode(Path.of("C:foo"), Path.of("C:\\test1")));
        }

        @Test
        public void notEmptyRootEmptyRelPath() {
            assertEquals(".", CgenPaths.encode(Path.of(""), Path.of("E:\\")));
        }

        @Test
        public void nullRootPath() {
            assertEquals("C:/test1/test2/test3", CgenPaths.encode(Path.of("C:\\test1\\test2\\test3"), null));
        }
    }

    @Nested
    public class UnixEncodeTest {

        @BeforeEach
        public void checkPlatform() {
            Assumptions.assumeFalse(System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("win"));
        }

        @Test
        public void equalRootsEqualDirectories() {
            assertEquals(".", CgenPaths.encode(Path.of("/test1/test2/test3"), Path.of("/test1/test2/test3")));
        }

        @Test
        public void equalRootsNotEqualDirectories() {
            assertEquals("../testAnother",
                    CgenPaths.encode(Path.of("/test1/test2/testAnother"), Path.of("/test1/test2/test3")));
        }

        @Test
        public void equalRootsEmptyDirectories() {
            assertEquals(".", CgenPaths.encode(Path.of("/"), Path.of("/")));
        }

        @Test
        public void relativeDirectory() {
            assertEquals("test1/test2/test3",
                    CgenPaths.encode(Path.of("test1/test2/test3"), Path.of("/test1/test2/test3")));
        }

        @Test
        public void notEmptyRootEmptyRelPath() {
            assertEquals(".", CgenPaths.encode(Path.of(""), Path.of("/")));
        }

        @Test
        public void nullRootPath() {
            assertEquals("/test1/test2/test3", CgenPaths.encode(Path.of("/test1/test2/test3"), null));
        }
    }
}
