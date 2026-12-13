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

package org.apache.cayenne.db.frontbase;

import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.sqlbuilder.sqltree.SQLTreeProcessor;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.translator.TranslatedSQL;
import org.apache.cayenne.access.types.ExtendedTypeMap;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.Dialects;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.db.generic.GenericDatabase;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.query.resolved.DeleteBatch;
import org.apache.cayenne.query.resolved.InsertBatch;
import org.apache.cayenne.query.resolved.UpdateBatch;

import javax.sql.DataSource;
import java.sql.Connection;

/**
 * Database implementation for FrontBase RDBMS
 *
 * @since 1.2
 */

// TODO: Andrus 11/8/2005:
// Limitations (also see FrontBaseStackAdapter in unit tests):
//
// Case insensitive ordering (i.e. UPPER in the ORDER BY clause) is supported by
// FrontBase, however aliases don't work ( ORDER BY UPPER(t0.ARTIST_NAME)) ...
public class FrontBaseDatabase extends GenericDatabase {

    public FrontBaseDatabase(
            String name,
            DataSource dataSource,
            PkGenerator pkGenerator,
            SQLLogger sqlLogger,
            SelectTranslator selectTranslator,
            ProcedureTranslator procedureTranslator,
            SQLTranslator sqlTranslator,
            BatchTranslator<InsertBatch> insertBatchTranslator,
            BatchTranslator<UpdateBatch> updateBatchTranslator,
            BatchTranslator<DeleteBatch> deleteBatchTranslator,
            ExtendedTypeMap extendedTypes,
            RowReaderFactory rowReaderFactory) {
        super(
                name,
                dataSource,
                pkGenerator,
                sqlLogger,
                selectTranslator,
                procedureTranslator,
                sqlTranslator,
                insertBatchTranslator,
                updateBatchTranslator,
                deleteBatchTranslator,
                extendedTypes,
                rowReaderFactory,
                new IdentifierQuotes("\"", "\""));
        setSupportsBatchUpdates(true);
    }

    @Override
    public String getDialect() {
        return Dialects.FRONTBASE;
    }

    @Override
    public SQLTreeProcessor getSqlTreeProcessor() {
        return new FrontBaseSQLTreeProcessor();
    }

    @Override
    public FrontBaseDDLGenerator getDDLGenerator() {
        return new FrontBaseDDLGenerator(getIdentifierQuotes());
    }

    @Override
    public FrontBaseIntrospectionHints getIntrospectionHints() {
        return new FrontBaseIntrospectionHints();
    }

    /**
     * Returns a {@link FrontBasePkGenerator}.
     */
    @Override
    protected PkGenerator createPkGenerator() {
        return new FrontBasePkGenerator();
    }

    /**
     * Uses FrontBaseActionBuilder to create the right action.
     *
     * @since 4.2
     */
    @Override
    protected void executeSQL(TranslatedSQL sql, Connection connection, StatementContext context) throws Exception {
        new FrontBaseSQLAction(sql, this, rowReaderFactory).execute(connection, context);
    }
}
