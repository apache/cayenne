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

package org.apache.cayenne.tools.model;

import groovy.lang.MissingMethodException;
import groovy.lang.MissingPropertyException;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class DbImportConfigTest {

    @Test
    public void namingStrategy() {
        DbImportConfig config = new DbImportConfig();
        assertNull(config.getNamingStrategy());

        config.namingStrategy("com.example.naming");
        assertEquals("com.example.naming", config.getNamingStrategy());
        assertEquals(Set.of(), config.getIgnoredSettings());
    }

    @Test
    public void ignoredSettings() {
        DbImportConfig config = new DbImportConfig();
        config.propertyMissing("defaultPackage", "com.example");
        config.methodMissing("excludeTable", new Object[]{"A"});
        config.methodMissing("excludeTable", new Object[]{"B"});

        assertEquals(Set.of("defaultPackage", "excludeTable"), config.getIgnoredSettings());
    }

    @Test
    public void unknownSettings() {
        DbImportConfig config = new DbImportConfig();
        assertThrows(MissingPropertyException.class, () -> config.propertyMissing("unknown", "x"));
        assertThrows(MissingMethodException.class, () -> config.methodMissing("unknown", new Object[]{"x"}));
    }
}
