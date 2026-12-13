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

import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.CoreModule;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.DatabaseFactory;
import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.query.resolved.ResolvedBatch;
import org.apache.cayenne.unit.DelegatingDatabase;
import org.junit.jupiter.api.Assertions;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class TelemetricDatabaseFactories extends DatabaseFactories {

    public TelemetricDatabaseFactories(
            @Inject(CoreModule.BUILT_IN_DATABASE_FACTORIES_MAP) Map<String, DatabaseFactory> builtInFactories,
            @Inject(CoreModule.DATABASE_FACTORIES_MAP) Map<String, DatabaseFactory> userFactories) {
        super(builtInFactories, userFactories);
    }

    @Override
    public Database database(String dialect, String name, DataSource dataSource, PkGenerator pkGenerator) {
        return new TelemetricDatabase(super.database(dialect, name, dataSource, pkGenerator));
    }

    static class TelemetricDatabase extends DelegatingDatabase {

        private final AtomicInteger queryCounter = new AtomicInteger();
        private volatile boolean blockingQueries;

        // the DML batches executed while recording, or null when not recording
        private volatile List<ResolvedBatch> batchRecorder;

        public TelemetricDatabase(Database delegate) {
            super(delegate);
        }
        @Override
        public void execute(List<StatementContext> contexts) {
            if (blockingQueries) {
                Assertions.fail("Query is unexpected: "
                        + contexts.stream().map(c -> c.getResolvedQuery().source()).toList());
            }

            // recorded before running, so that the batches the DB rejects are recorded too, along with the following
            // ones that don't run
            List<ResolvedBatch> recorder = batchRecorder;
            if (recorder != null) {
                for (StatementContext context : contexts) {
                    if (context.getResolvedQuery() instanceof ResolvedBatch batch) {
                        recorder.add(batch);
                    }
                }
            }

            super.execute(contexts);
            queryCounter.addAndGet(contexts.size());
        }

        public int getQueriesCount() {
            return queryCounter.get();
        }

        public void setBlockingQueries(boolean blockingQueries) {
            this.blockingQueries = blockingQueries;
        }

        public void setBatchRecorder(List<ResolvedBatch> batchRecorder) {
            this.batchRecorder = batchRecorder;
        }
    }

}
