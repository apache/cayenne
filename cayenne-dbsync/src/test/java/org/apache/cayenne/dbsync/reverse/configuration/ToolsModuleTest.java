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

package org.apache.cayenne.dbsync.reverse.configuration;

import org.apache.cayenne.db.hsqldb.HSQLDBDatabase;
import org.apache.cayenne.di.AdhocObjectFactory;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.di.spi.DefaultAdhocObjectFactory;
import org.apache.cayenne.unit.jdbc.TestConnection;
import org.apache.cayenne.unit.jdbc.TestDataSource;
import org.apache.cayenne.project.ProjectLoadingMode;
import org.apache.cayenne.db.DatabaseFactories;
import org.slf4j.Logger;
import org.slf4j.helpers.NOPLogger;
import org.junit.jupiter.api.Test;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ToolsModuleTest {

    @Test
    public void moduleContents() {

        Logger log = NOPLogger.NOP_LOGGER;
        Injector i = DIBootstrap.createInjector(new ToolsModule(log));

        assertSame(log, i.getInstance(Logger.class));
        assertTrue(i.getInstance(AdhocObjectFactory.class) instanceof DefaultAdhocObjectFactory);
        assertEquals(ProjectLoadingMode.FULL, i.getInstance(ProjectLoadingMode.class));
    }

    @Test
    public void dbApdater() throws Exception {
        Logger log = NOPLogger.NOP_LOGGER;
        Injector i = DIBootstrap.createInjector(new ToolsModule(log));

        DatabaseFactories registry = i.getInstance(DatabaseFactories.class);

        TestDataSource dataSource = new TestDataSource();
        dataSource.setupConnection(new TestConnection().databaseProductName("HSQL Database Engine"));

        // no explicit dialect - must detect the Database off the DataSource
        assertInstanceOf(HSQLDBDatabase.class, registry.database(null, "db", dataSource, null));
    }
}
