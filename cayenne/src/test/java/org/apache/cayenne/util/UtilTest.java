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

package org.apache.cayenne.util;

import org.apache.cayenne.CayenneRuntimeException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileWriter;
import java.math.BigDecimal;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class UtilTest {

    private File fTmpFileInCurrentDir;
    private String fTmpFileName;
    private File fTmpFileCopy;

    @BeforeEach
    public void setUp() throws Exception {
        fTmpFileName = "." + File.separator + System.currentTimeMillis() + ".tmp";

        fTmpFileInCurrentDir = new File(fTmpFileName);

        // right some garbage to the temp file, so that it is not empty
        try (FileWriter fout = new FileWriter(fTmpFileInCurrentDir)) {
            fout.write("This is total garbage..");
        }

        fTmpFileCopy = new File(fTmpFileName + ".copy");
    }

    @AfterEach
    public void tearDown() throws Exception {
        if (!fTmpFileInCurrentDir.delete())
            throw new Exception("Error deleting temporary file: " + fTmpFileInCurrentDir);

        if (fTmpFileCopy.exists() && !fTmpFileCopy.delete())
            throw new Exception("Error deleting temporary file: " + fTmpFileCopy);

    }

    @Test
    @SuppressWarnings("deprecation")
    public void getJavaClass() throws Exception {
        assertEquals(byte.class.getName(), Util.getJavaClass("byte").getName());
        assertEquals(byte[].class.getName(), Util.getJavaClass("byte[]").getName());
        assertEquals(String[].class.getName(), Util.getJavaClass("java.lang.String[]").getName());
        assertEquals(UtilTest[].class.getName(), Util.getJavaClass(getClass().getName() + "[]").getName());
    }

    @Test
    public void stripLineBreaks() {

        // no breaks
        assertEquals("PnMusdkams34 H AnYtk M", Util.stripLineBreaks("PnMusdkams34 H AnYtk M", 'A'));

        // Windows
        assertEquals("TyusdsdsdQaAbAc", Util.stripLineBreaks("TyusdsdsdQa\r\nb\r\nc", 'A'));

        // Mac
        assertEquals("aBbBc", Util.stripLineBreaks("a\rb\rc", 'B'));

        // UNIX
        assertEquals("aCbCc", Util.stripLineBreaks("a\nb\nc", 'C'));
    }

    @Test
    public void packagePath1() throws Exception {
        String expectedPath = "org/apache/cayenne/util";
        assertEquals(expectedPath, Util.getPackagePath(UtilTest.class.getName()));
    }

    @Test
    public void packagePath2() throws Exception {
        // inner class
        class TmpTest extends Object {
        }

        String expectedPath = "org/apache/cayenne/util";
        assertEquals(expectedPath, Util.getPackagePath(TmpTest.class.getName()));
    }

    @Test
    public void packagePath3() throws Exception {
        assertEquals("", Util.getPackagePath("ClassWithNoPackage"));
    }

    @Test
    public void isEmptyString1() throws Exception {
        assertTrue(Util.isEmptyString(""));
    }

    @Test
    public void isEmptyString2() throws Exception {
        assertFalse(Util.isEmptyString("  "));
    }

    @Test
    public void isEmptyString3() throws Exception {
        assertTrue(Util.isEmptyString(null));
    }

    @Test
    public void backslashFix() throws Exception {
        String strBefore = "abcd\\12345\\";
        String strAfter = "abcd/12345/";
        assertEquals(strAfter, Util.substBackslashes(strBefore));
    }

    @Test
    public void extractFileExtension1() throws Exception {
        String fullName = "n.ext";
        assertEquals("ext", Util.extractFileExtension(fullName));
    }

    @Test
    public void extractFileExtension2() throws Exception {
        String fullName = "n";
        assertNull(Util.extractFileExtension(fullName));
    }

    @Test
    public void extractFileExtension3() throws Exception {
        String fullName = ".ext";
        assertNull(Util.extractFileExtension(fullName));
    }

    @Test
    public void stripFileExtension1() throws Exception {
        String fullName = "n.ext";
        assertEquals("n", Util.stripFileExtension(fullName));
    }

    @Test
    public void stripFileExtension2() throws Exception {
        String fullName = "n";
        assertEquals("n", Util.stripFileExtension(fullName));
    }

    @Test
    public void stripFileExtension3() throws Exception {
        String fullName = ".ext";
        assertEquals(".ext", Util.stripFileExtension(fullName));
    }

    @Test
    public void encodeXmlAttribute1() throws Exception {
        String unencoded = "normalstring";
        assertEquals(unencoded, Util.encodeXmlAttribute(unencoded));
    }

    @Test
    public void encodeXmlAttribute2() throws Exception {
        String unencoded = "<a>";
        assertEquals("&lt;a&gt;", Util.encodeXmlAttribute(unencoded));
    }

    @Test
    public void encodeXmlAttribute3() throws Exception {
        String unencoded = "a&b";
        assertEquals("a&amp;b", Util.encodeXmlAttribute(unencoded));
    }

    @Test
    public void unwindException1() throws Exception {
        Throwable e = new Throwable();
        assertSame(e, Util.unwindException(e));
    }

    @Test
    public void unwindException2() throws Exception {
        CayenneRuntimeException e = new CayenneRuntimeException();
        assertSame(e, Util.unwindException(e));
    }

    @Test
    public void unwindException3() throws Exception {
        Throwable root = new Throwable();
        CayenneRuntimeException e = new CayenneRuntimeException(root);
        assertSame(root, Util.unwindException(e));
    }

    @Test
    public void underscoredToJava1() throws Exception {
        String expected = "ClassNameIdentifier";
        assertEquals(expected, Util.underscoredToJava(
                "_CLASS_NAME_IDENTIFIER_",
                true));
    }

    @Test
    public void underscoredToJava2() throws Exception {
        String expected = "propNameIdentifier123";
        assertEquals(expected, Util.underscoredToJava(
                "_prop_name_Identifier_123",
                false));
    }

    @Test
    public void underscoredToJava3() throws Exception {
        String expected = "lastName";
        assertEquals(expected, Util.underscoredToJava("lastName", false));
    }

    @Test
    public void underscoredToJava4() throws Exception {
        String expected = "lastName";
        assertEquals(expected, Util.underscoredToJava("LastName", false));
    }

    @Test
    public void underscoredToJava5() throws Exception {
        String expected = "LastName";
        assertEquals(expected, Util.underscoredToJava("LastName", true));
    }

    @Test
    public void underscoredToJavaSpecialChars() throws Exception {
        assertEquals("ABCpoundXyz", Util.underscoredToJava("ABC#_XYZ", true));
    }

    @Test
    public void underscoredToJavaLeadingDigit() {
        assertEquals("_20WinSeasons", Util.underscoredToJava("20_WIN_SEASONS", false));
        assertEquals("_2faCode", Util.underscoredToJava("2FA_CODE", true));

        // already prefixed
        assertEquals("_20WinSeasons", Util.underscoredToJava("_20_WIN_SEASONS", false));
    }

    @Test
    public void unwindException() {
        SQLException sql = new SQLException("bad sql");
        CayenneRuntimeException wrapper = new CayenneRuntimeException(sql);

        // the plain form unwinds all the way to the non-Cayenne root
        assertSame(sql, Util.unwindException(wrapper));
    }

    @Test
    public void unwindExceptionUpTo_stopsAtWrapper() {
        SQLException sql = new SQLException("bad sql");
        CayenneRuntimeException wrapper = new CayenneRuntimeException(sql);

        // does not unwind past the CayenneRuntimeException into its lower-level SQLException cause
        assertSame(wrapper, Util.unwindException(wrapper, CayenneRuntimeException.class));
    }

    @Test
    public void unwindExceptionUpTo_returnsInnermostMatch() {
        SQLException sql = new SQLException("bad sql");
        CayenneRuntimeException inner = new CayenneRuntimeException("inner", sql);
        CayenneRuntimeException outer = new CayenneRuntimeException("outer", inner);

        // generic outer wrapper is stripped, but unwinding stops at the innermost matching exception
        assertSame(inner, Util.unwindException(outer, CayenneRuntimeException.class));
    }

    @Test
    public void unwindExceptionUpTo_noMatchUnwindsToRoot() {
        IllegalArgumentException root = new IllegalArgumentException("root");
        RuntimeException wrapper = new RuntimeException(root);

        // no exception of the requested type in the chain, so behaves like the plain unwind
        assertSame(root, Util.unwindException(wrapper, SQLException.class));
    }

    @Test
    public void idValueEquals() {
        assertTrue(Util.idValueEquals(null, null));
        assertFalse(Util.idValueEquals(null, 5));
        assertFalse(Util.idValueEquals(5, null));

        // numbers compare by long value regardless of type
        assertTrue(Util.idValueEquals(5, 5L));
        assertTrue(Util.idValueEquals(5L, BigDecimal.valueOf(5)));
        assertFalse(Util.idValueEquals(5, 6L));
        assertFalse(Util.idValueEquals(5, "5"));

        assertTrue(Util.idValueEquals("a", "a"));
        assertFalse(Util.idValueEquals("a", "b"));

        // arrays compare by content
        assertTrue(Util.idValueEquals(new byte[]{1, 2}, new byte[]{1, 2}));
        assertFalse(Util.idValueEquals(new byte[]{1, 2}, new byte[]{2, 1}));
    }

    @Test
    public void encodeXmlText() {
        assertNull(Util.encodeXmlText(null));
        assertEquals("normalstring", Util.encodeXmlText("normalstring"));

        // the quotes need no escaping in a text
        assertEquals("&lt;a&gt; &amp; \"b\" 'c'", Util.encodeXmlText("<a> & \"b\" 'c'"));
    }

    @Test
    public void encodeXmlTextInvalidChars() {
        assertEquals("a\tb\r\nc", Util.encodeXmlText("a\tb\r\nc"));
        assertEquals("bell", Util.encodeXmlText("be\u0007ll\u0000"));
        assertEquals("ab", Util.encodeXmlText("a\uFFFE\uFFFFb"));

        // a surrogate pair is kept, an unpaired surrogate is dropped
        assertEquals("a\uD83D\uDE00b", Util.encodeXmlText("a\uD83D\uDE00b"));
        assertEquals("ab", Util.encodeXmlText("a\uD83Db\uDE00"));
    }
}
