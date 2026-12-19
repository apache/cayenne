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

import org.apache.cayenne.access.DataContext;
import org.apache.cayenne.access.ObjectContextFactory;
import org.apache.cayenne.access.ObjectContextFactoryFactory;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.tx.BaseTransaction;
import org.apache.cayenne.tx.TransactionFactory;
import org.apache.cayenne.tx.Transaction;
import org.apache.cayenne.tx.ReadOnlyTransaction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class CayenneRuntimeTest {

    @Test
    public void performInTransaction() {

        Transaction tx = new ReadOnlyTransaction();
        TransactionFactory txFactory = descriptor -> tx;

        Module module = binder -> binder.bind(TransactionFactory.class).toInstance(txFactory);

        CayenneRuntime runtime = CayenneRuntime.of().addModule(module).build();
        try {

            final Object expectedResult = new Object();
            Object result = runtime.performInTransaction(() -> {
                assertSame(tx, BaseTransaction.getThreadTransaction());
                return expectedResult;
            });

            assertSame(expectedResult, result);
        } finally {
            runtime.shutdown();
        }

    }

    @Test
    public void getObjectContext_CustomModule() {
        ObjectContext context = DataContext.builder(new MockDataChannel()).build();
        ObjectContextFactory factory = new ObjectContextFactory() {

            @Override
            public ObjectContext createContext(DataChannel parent) {
                return context;
            }

            @Override
            public ObjectContext createContext(ObjectContext parent) {
                return context;
            }
        };

        Module module = binder -> binder.bind(ObjectContextFactoryFactory.class).toInstance((cache, validating) -> factory);

        CayenneRuntime runtime = CayenneRuntime.of().addModule(module).build();
        try {
            assertSame(context, runtime.newContext());
            assertSame(context, runtime.newContext());
        } finally {
            runtime.shutdown();
        }
    }
}
