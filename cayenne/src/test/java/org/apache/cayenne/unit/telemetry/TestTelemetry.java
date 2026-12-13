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
package org.apache.cayenne.unit.telemetry;

import org.apache.cayenne.db.Database;
import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.query.resolved.ResolvedBatch;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class TestTelemetry {

    public static void runWithQueriesBlocked(CayenneRuntime runtime, Runnable task) {

        Collection<Database> databases = databases(runtime);
        setBlockingQueries(databases, true);
        try {
            task.run();
        } finally {
            setBlockingQueries(databases, false);
        }
    }

    public static int runWithQueryCounter(CayenneRuntime runtime, Runnable task) {
        TelemetricDatabaseFactories.TelemetricDatabase database =
                (TelemetricDatabaseFactories.TelemetricDatabase) databases(runtime).iterator().next();

        int start = database.getQueriesCount();
        int end;
        try {
            task.run();
        } finally {
            end = database.getQueriesCount();
        }
        return end - start;
    }

    /**
     * Runs the task, and returns the DML batches it sent to the DB, including the ones the DB rejected.
     */
    public static List<ResolvedBatch> runWithBatchRecorder(CayenneRuntime runtime, Runnable task) {
        Collection<Database> databases = databases(runtime);
        List<ResolvedBatch> batches = Collections.synchronizedList(new ArrayList<>());
        setBatchRecorder(databases, batches);
        try {
            task.run();
        } finally {
            setBatchRecorder(databases, null);
        }
        return List.copyOf(batches);
    }

    private static void setBatchRecorder(Collection<Database> databases, List<ResolvedBatch> batches) {
        for (Database database : databases) {
            ((TelemetricDatabaseFactories.TelemetricDatabase) database).setBatchRecorder(batches);
        }
    }

    private static void setBlockingQueries(Collection<Database> databases, boolean blocking) {
        for (Database database : databases) {
            ((TelemetricDatabaseFactories.TelemetricDatabase) database).setBlockingQueries(blocking);
        }
    }

    private static Collection<Database> databases(CayenneRuntime runtime) {
        return runtime.getDatabaseNames().stream().map(runtime::getDatabase).toList();
    }
}
