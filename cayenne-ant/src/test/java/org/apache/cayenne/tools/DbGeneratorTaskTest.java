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

package org.apache.cayenne.tools;

import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.hsqldb.HSQLDBDatabase;
import org.apache.cayenne.db.sqlserver.SQLServerDatabase;
import org.apache.cayenne.dbsync.reverse.configuration.ToolsModule;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.unit.jdbc.TestConnection;
import org.apache.cayenne.unit.jdbc.TestDataSource;
import org.apache.cayenne.db.Dialects;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DbGeneratorTaskTest {

    @Test
    public void setUserName() throws Exception {
        DbGeneratorTask task = new DbGeneratorTask();
        task.setUserName("abc");
        assertEquals("abc", task.userName);
    }

    @Test
    public void setPassword() throws Exception {
        DbGeneratorTask task = new DbGeneratorTask();
        task.setPassword("xyz");
        assertEquals("xyz", task.password);
    }

    @Test
    public void setAdapter() throws Exception {
        TestDataSource ds = new TestDataSource();
        ds.setupConnection(new TestConnection().databaseProductName("HSQL Database Engine"));

        Injector injector = DIBootstrap.createInjector(new ToolsModule(NOPLogger.NOP_LOGGER));

        DbGeneratorTask task = new DbGeneratorTask();

        Database detectedDatabase = task.getDatabase(injector, ds);
        assertTrue(detectedDatabase instanceof HSQLDBDatabase);

        task.setDialect(Dialects.SQLSERVER);

        Database sqlServerDatabase = task.getDatabase(injector, ds);
        assertTrue(sqlServerDatabase instanceof SQLServerDatabase);
    }

    @Test
    public void setUrl() throws Exception {
        DbGeneratorTask task = new DbGeneratorTask();
        task.setUrl("jdbc:///");
        assertEquals("jdbc:///", task.url);
    }
}
