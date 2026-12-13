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
package org.apache.cayenne.docs;

import org.apache.cayenne.RuntimeProperties;
import org.apache.cayenne.project.DatabaseDescriptor;
import org.apache.cayenne.CoreModule;
import org.apache.cayenne.datasource.CayenneDataSource;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.docs.persistent.Artist;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.db.Dialects;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class StartingTest {

    @Test
    public void startAndStop() {
        // tag::start[]
        CayenneRuntime runtime = CayenneRuntime.of()
                .addProject("com/example/cayenne-project.xml")
                .build();
        // end::start[]

        assertNotNull(runtime.getMapping());

        // tag::stop[]
        runtime.shutdown();
        // end::stop[]
    }

    @Test
    public void externalTransactions() {
        // tag::externalTransactions[]
        Module extensions = binder ->
                CoreModule.extend(binder).setProperty(RuntimeProperties.EXTERNAL_TX_PROPERTY, "true");

        CayenneRuntime runtime = CayenneRuntime.of()
                .addProject("com/example/cayenne-project.xml")
                .addModule(extensions)
                .build();
        // end::externalTransactions[]

        assertNotNull(runtime.getMapping());
        runtime.shutdown();
    }

    @Test
    public void multipleProjects() {
        // tag::multipleProjects[]
        CayenneRuntime runtime = CayenneRuntime.of()
                .addProject("com/example/cayenne-project.xml")
                .addProject("org/foo/cayenne-library1.xml")
                .addProject("org/foo/cayenne-library2.xml")
                .build();
        // end::multipleProjects[]

        assertNotNull(runtime.getMapping());
        runtime.shutdown();
    }

    @Test
    public void dataSource() {
        // tag::dataSource[]
        DataSource dataSource = CayenneDataSource.of("jdbc:hsqldb:mem:starting")
                .userName("sa")
                .password("")
                .pool(1, 5)
                .build();

        CayenneRuntime runtime = CayenneRuntime.of()
                .addProject("cayenne-project.xml")
                .defaultDatabase(dataSource)
                .build();
        // end::dataSource[]

        assertEquals(1, runtime.getDatabaseNames().size());
        runtime.shutdown();
    }

    @Test
    public void databaseDescriptor() {
        DataSource dataSource = CayenneDataSource.of("jdbc:hsqldb:mem:starting").build();

        // tag::databaseDescriptor[]
        DatabaseDescriptor node = DatabaseDescriptor.of("node1")
                .dataSource(dataSource)
                .dialect(Dialects.HSQLDB) // optional, detected from the DB if not set
                .createSchemaIfNeeded()
                .build();

        CayenneRuntime runtime = CayenneRuntime.of()
                .addProject("cayenne-project.xml")
                .defaultDatabase(node)
                .build();
        // end::databaseDescriptor[]

        assertNotNull(runtime.getDatabase("node1"));
        assertEquals(0, ObjectSelect.of(Artist.class).selectCount(runtime.newContext()));
        runtime.shutdown();
    }

    @Test
    public void multipleDatabases() {
        DataSource ds1 = CayenneDataSource.of("jdbc:hsqldb:mem:starting1").build();
        DataSource ds2 = CayenneDataSource.of("jdbc:hsqldb:mem:starting2").build();

        // tag::multipleDatabases[]
        CayenneRuntime runtime = CayenneRuntime.of()
                .addProject("cayenne-project.xml")
                .addDatabase(ds1, "docs")
                .defaultDatabase(ds2)
                .build();
        // end::multipleDatabases[]

        assertEquals(2, runtime.getDatabaseNames().size());
        runtime.shutdown();
    }
}
