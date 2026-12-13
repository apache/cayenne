/*****************************************************************
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 * <p/>
 * https://www.apache.org/licenses/LICENSE-2.0
 * <p/>
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 ****************************************************************/
package org.apache.cayenne.db;

import org.apache.cayenne.CayenneRuntime.DatabaseHolder;
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.CoreModule;
import org.apache.cayenne.datasource.CayenneDataSource;
import org.apache.cayenne.db.hsqldb.HSQLDBDatabase;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.map.compiled.CompiledSchema;
import org.apache.cayenne.map.compiled.MappingCompiler;
import org.apache.cayenne.unit.jdbc.TestDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class Database_BuilderTest {

    private Injector injector;
    private CompiledSchema schema;

    @BeforeEach
    public void createInjector() {
        injector = DIBootstrap.createInjector(new CoreModule());
        schema = injector.getInstance(MappingCompiler.class).compile(List.of()).schema();
    }

    @AfterEach
    public void shutdownInjector() {
        injector.shutdown();
    }

    @Test
    public void build() throws SQLException {
        DataSource dataSource = CayenneDataSource.of("jdbc:hsqldb:mem:dbbuilder").userName("sa").build();
        PkGenerator pkGenerator = new JdbcPkGenerator();

        DatabaseHolder holder = Database.of("db1")
                .dataSource(dataSource)
                .pkGenerator(pkGenerator)
                .build(injector, schema, List.of());

        Database database = holder.getOrCreate();
        assertEquals("db1", database.getName());
        assertInstanceOf(HSQLDBDatabase.class, database);
        assertSame(dataSource, database.getDataSource().unwrap(DataSource.class));
        assertSame(pkGenerator, database.getPkGenerator());
    }

    @Test
    public void build_Dialect() {
        DataSource dataSource = CayenneDataSource.of("jdbc:hsqldb:mem:dbbuilder").userName("sa").build();
        DatabaseHolder holder = Database.of("db1")
                .dataSource(dataSource)
                .dialect(Dialects.GENERIC)
                .build(injector, schema, List.of());

        assertEquals(Dialects.GENERIC, holder.getOrCreate().getDialect());
    }

    @Test
    public void build_UnknownDialect() {
        Database.Builder builder = Database.of("db1").dataSource(new TestDataSource()).dialect("no_such_dialect");
        assertThrows(CayenneRuntimeException.class, () -> builder.build(injector, schema, List.of()));
    }

    @Test
    public void build_DBDown() {
        TestDataSource dataSource = new TestDataSource().failGetConnection(new SQLException("DB is down"));

        // the holder is created without connecting to the DB...
        DatabaseHolder holder = Database.of("db1").dataSource(dataSource).build(injector, schema, List.of());
        assertEquals(0, dataSource.getConnectionRequests());

        // ... and fails on the first access to the Database
        CayenneRuntimeException e = assertThrows(CayenneRuntimeException.class, holder::getOrCreate);
        assertTrue(e.getMessage().contains("'db1'"), e.getMessage());
    }
}
