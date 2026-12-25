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
package org.apache.cayenne.unit.datasource;

import org.apache.cayenne.project.DataSourceDescriptor;
import org.testcontainers.containers.Db2Container;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.utility.DockerImageName;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;

public class DB2DataSource extends TestContainersDataSource {

    public static DataSourceDescriptor start() {
        return TestContainersDataSource.start(new DB2DataSource());
    }

    @Override
    protected JdbcDatabaseContainer<?> startContainer(String version) {
        JdbcDatabaseContainer<?> container = super.startContainer(version);
        // need to wait to ensure that DB has started
        try {
            Thread.sleep(40000);
        } catch (InterruptedException ignored) {
        }

        createUserTemporaryTablespace(container);
        return container;
    }

    // DB2 has no user temporary tablespace by default, and global temporary tables can't be declared without it
    private static void createUserTemporaryTablespace(JdbcDatabaseContainer<?> container) {
        try (Connection connection = container.createConnection("");
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE USER TEMPORARY TABLESPACE USERTEMP1");
        } catch (SQLException e) {
            throw new RuntimeException("Error creating a user temporary tablespace", e);
        }
    }

    @Override
    protected JdbcDatabaseContainer<?> createContainer(DockerImageName dockerImageName) {
        return new Db2Container(dockerImageName)
                .withStartupTimeout(Duration.ofMinutes(15))
                .withDatabaseName("testdb")
                .acceptLicense();
    }

    @Override
    protected String dockerImage() {
        return "ibmcom/db2";
    }
}
