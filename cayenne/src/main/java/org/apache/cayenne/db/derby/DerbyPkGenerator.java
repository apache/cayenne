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

package org.apache.cayenne.db.derby;

import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.SequencePkGenerator;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.tx.BaseTransaction;
import org.apache.cayenne.tx.Transaction;

/**
 * PK generator for Derby that uses sequences.
 *
 * @since 4.0 (old one used AUTO_PK_SUPPORT table)
 */
public class DerbyPkGenerator extends SequencePkGenerator {

    public DerbyPkGenerator() {
    }

    @Override
    protected String sequenceName(CompiledTable table) {
        return super.sequenceName(table).toUpperCase();
    }

    @Override
    protected long longPkFromDatabase(Database database, CompiledTable table) {

        // Read the sequence outside the current transaction. Otherwise, under contention Derby may update
        // SYS.SYSSEQUENCES in the user transaction and hold the row lock until commit, failing concurrent
        // commits with X0Y84 ("Too much contention on sequence").
        Transaction transaction = BaseTransaction.getThreadTransaction();
        BaseTransaction.bindThreadTransaction(null);
        try {
            return super.longPkFromDatabase(database, table);
        } finally {
            BaseTransaction.bindThreadTransaction(transaction);
        }
    }

    @Override
    protected String selectNextValQuery(String pkGeneratingSequenceName) {
        return "VALUES (NEXT VALUE FOR " + pkGeneratingSequenceName + ")";
    }

    @Override
    protected String selectAllSequencesQuery() {
        return "SELECT SEQUENCENAME FROM SYS.SYSSEQUENCES";
    }

    @Override
    protected String dropSequenceString(Database database, CompiledTable table) {
        return "DROP SEQUENCE " + sequenceFQN(database, table) + " RESTRICT";
    }

    @Override
    protected String createSequenceString(Database database, CompiledTable table) {
        return "CREATE SEQUENCE " + sequenceFQN(database, table) + " AS BIGINT START WITH "
                + pkStartValue + " INCREMENT BY " + getPkCacheSize() + " NO MAXVALUE NO CYCLE";
    }
}
