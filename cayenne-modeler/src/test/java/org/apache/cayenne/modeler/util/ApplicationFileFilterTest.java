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

package org.apache.cayenne.modeler.util;

import org.apache.cayenne.modeler.toolkit.filechooser.FileFilters;
import org.junit.jupiter.api.Test;

import javax.swing.filechooser.FileFilter;
import java.io.File;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


public class ApplicationFileFilterTest {

    private final FileFilter filter = FileFilters.getApplicationFilter();

    @Test
    public void acceptDir() {
        assertTrue(filter.accept(new File(".")));
    }

    @Test
    public void acceptAnyXml() {
        assertTrue(filter.accept(new File("cayenne.xml")));
        assertTrue(filter.accept(new File("cayenne-project.xml")));
        assertTrue(filter.accept(new File("my-model.xml")));
    }

    @Test
    public void rejectOther() {
        assertFalse(filter.accept(new File("somefile.txt")));
        assertFalse(filter.accept(new File("cayenne.xml.bak")));
    }
}
