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
package org.apache.cayenne.modeler.ui.welcome;

import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class RecentProjectRendererTest {

    private static final String PATH = "~/work/shop/src/main/resources/com/shop/project.xml";

    @Test
    public void truncatePath() {
        assertEquals(PATH, truncate(PATH, PATH.length()));
        assertEquals("~/work/shop/src/main/…/com/shop/project.xml", truncate(PATH, PATH.length() - 1));
        assertEquals("~/work/shop/src/…/project.xml", truncate(PATH, 32));
        assertEquals("~/…/project.xml", truncate(PATH, 15));

        // no place even for the file name with the start of the path
        assertEquals("…/project.xml", truncate(PATH, 13));
        assertEquals("…ect.xml", truncate(PATH, 8));
    }

    @Test
    public void truncatePath_Absolute() {
        assertEquals("/data/…/project.xml", truncate("/data/projects/model/project.xml", 20));
    }

    // every character is 1 wide
    private static String truncate(String path, int width) {
        return RecentProjectRenderer
                .truncatePath(path.replace("/", File.separator), String::length, width)
                .replace(File.separator, "/");
    }
}
