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
package org.apache.cayenne;

import org.apache.cayenne.db.Database;
import org.apache.cayenne.datasource.CayenneDataSource;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.project.DataSourceDescriptor;
import org.apache.cayenne.query.SQLQuery;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.apache.cayenne.unit.CayenneProjects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import javax.sql.DataSource;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class CayenneRuntimeBuilderIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT);

    private DataSourceDescriptor dsi;
    private CayenneRuntime localRuntime;
    private DataSource dataSource;

    @AfterEach
    public void stopLocalRuntime() {

        // even though we don't supply real configs here, we sometimes access
        // CayenneRuntime, and this starts EventManager threads that need to be
        // shutdown
        if (localRuntime != null) {
            localRuntime.shutdown();
        }
    }

    @BeforeEach
    public void setUp() throws Exception {

        this.dsi = CayenneTestsEnv.COMMON_SCHEMA.dataSourceDescriptor();
        this.dataSource = CayenneTestsEnv.COMMON_SCHEMA.dataSource();

        env.table("ARTIST", "ARTIST_ID", "ARTIST_NAME")
                .insert(33001, "AA1")
                .insert(33002, "AA2");
    }

    private DataSource dataSourceFromDescriptor() {
        return CayenneDataSource.of(dsi.getDataSourceUrl())
                .driverClass(dsi.getJdbcDriver())
                .userName(dsi.getUserName())
                .password(dsi.getPassword())
                .pool(1, 2)
                .build();
    }

    @Test
    public void configFree_WithDBParams() {

        localRuntime = new CayenneRuntimeBuilder()
                .defaultDatabase(dataSourceFromDescriptor())
                .build();

        List<DataRow> result = SQLQuery.of("SELECT * FROM ARTIST").select(localRuntime.newContext());
        assertEquals(2, result.size());
    }

    @Test
    public void configFree_WithDBParams_WithProject() {

        localRuntime = new CayenneRuntimeBuilder()
                .addProject(CayenneProjects.TESTMAP_PROJECT)
                .defaultDatabase(dataSourceFromDescriptor())
                .build();

        CompiledDataMap map = localRuntime.getMapping().schema().map("testmap");
        assertNotNull(map);

        Database database = localRuntime.getDefaultDatabase();
        assertNotNull(database);
        assertSame(database, localRuntime.getDatabaseForDataMap(map.name()));
    }

    @Test
    public void configFree_WithDefaultDatabase() {

        localRuntime = new CayenneRuntimeBuilder().defaultDatabase(dataSource).build();

        List<DataRow> result = SQLQuery.of("SELECT * FROM ARTIST").select(localRuntime.newContext());
        assertEquals(2, result.size());
    }

    @Test
    public void noNodeConfig_WithDefaultDatabase() {

        localRuntime = new CayenneRuntimeBuilder()
                .addProject(CayenneProjects.TESTMAP_PROJECT)
                .defaultDatabase(dataSource)
                .build();

        CompiledDataMap map = localRuntime.getMapping().schema().map("testmap");
        assertNotNull(map);

        Database database = localRuntime.getDefaultDatabase();
        assertNotNull(database);
        assertSame(database, localRuntime.getDatabaseForDataMap(map.name()));
    }

    @Test
    public void autoNodeName() {
        localRuntime = new CayenneRuntimeBuilder()
                .addProject(CayenneProjects.TESTMAP_PROJECT)
                .defaultDatabase(dataSource)
                .build();

        assertEquals("cayenne-0", localRuntime.getDefaultDatabase().getName());
    }

    @Test
    public void autoNodeName_MultipleNodes() {
        localRuntime = new CayenneRuntimeBuilder()
                .addProject(CayenneProjects.TESTMAP_PROJECT)
                .addDatabase(dataSource, "testmap")
                .defaultDatabase(dataSource)
                .build();

        CayenneRuntime domain = localRuntime;

        // database names are auto-generated in the order the databases are added to the builder
        assertNotNull(domain.getDatabase("cayenne-0"));
        assertEquals("cayenne-1", domain.getDefaultDatabase().getName());
    }

    /**
     * Test case for CAY-2265
     */
    @Test
    public void customNameProjectFile() {
        localRuntime = new CayenneRuntimeBuilder().addProjects(CayenneProjects.CUSTOM_NAME_PROJECT).build();

        ObjectContext context = localRuntime.newContext();
        assertNotNull(context);
    }
}
