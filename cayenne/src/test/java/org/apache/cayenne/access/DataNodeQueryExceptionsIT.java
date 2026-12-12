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

package org.apache.cayenne.access;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.datasource.UnmanagedPoolingDataSource;
import org.apache.cayenne.query.SQLQuery;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.apache.cayenne.access.translator.TranslatedStatement;
import org.apache.cayenne.dba.DbAdapter;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.query.resolved.ResolvedQuery;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class DataNodeQueryExceptionsIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT);

    @Test
    public void queryException() {
        DataNode failingNode = failingNode(() -> {
            throw new CayenneRuntimeException("Emulated exception");
        });

        assertEquals(0, activeConnections());
        assertThrows(CayenneRuntimeException.class,
                () -> StatementContexts.run(failingNode, env.mapping(), SQLQuery.of("SELECT 1")));

        assertEquals(0, activeConnections());
    }

    @Test
    public void queryError() {
        DataNode failingNode = failingNode(() -> {
            throw new Error("Emulated error");
        });

        assertEquals(0, activeConnections());
        assertThrows(Error.class,
                () -> StatementContexts.run(failingNode, env.mapping(), SQLQuery.of("SELECT 1")));

        assertEquals(0, activeConnections());
    }

    // a node over the test DataSource that fails translating a query, i.e. after it has opened a connection
    private DataNode failingNode(Runnable failure) {
        DataNode node = env.dataNode();
        return new DataNode("failing", node.getDataSource(), node::getAdapter, null, null, null, null, null,
                null, null, null) {
            @Override
            protected TranslatedStatement translate(ResolvedQuery query, DbAdapter adapter, CompiledMapping mapping) {
                assertEquals(1, activeConnections());
                failure.run();
                return null;
            }
        };
    }

    int activeConnections() {
        try {
            UnmanagedPoolingDataSource ds = CayenneTestsEnv.COMMON_SCHEMA.dataSource().unwrap(UnmanagedPoolingDataSource.class);

            Method poolSize = UnmanagedPoolingDataSource.class.getDeclaredMethod("poolSize");
            poolSize.setAccessible(true);

            Method availableSize = UnmanagedPoolingDataSource.class.getDeclaredMethod("availableSize");
            availableSize.setAccessible(true);

            return (int) poolSize.invoke(ds) - (int) availableSize.invoke(ds);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
