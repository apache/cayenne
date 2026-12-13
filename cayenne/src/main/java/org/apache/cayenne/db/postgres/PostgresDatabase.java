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

package org.apache.cayenne.db.postgres;

import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.sqlbuilder.sqltree.SQLTreeProcessor;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.translator.TranslatedBatch;
import org.apache.cayenne.access.translator.TranslatedProcedure;
import org.apache.cayenne.access.translator.TranslatedSelect;
import org.apache.cayenne.access.types.ExtendedTypeMap;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.Dialects;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.db.generic.GenericDatabase;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.query.resolved.DeleteBatch;
import org.apache.cayenne.query.resolved.InsertBatch;
import org.apache.cayenne.query.resolved.ResolvedProcedure;
import org.apache.cayenne.query.resolved.UpdateBatch;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Types;

/**
 * Database implementation for PostgreSQL RDBMS
 */
public class PostgresDatabase extends GenericDatabase {

    public PostgresDatabase(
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
        setSupportsGeneratedKeys(true);
    }

    @Override
    public String getDialect() {
        return Dialects.POSTGRES;
    }

    @Override
    public SQLTreeProcessor getSqlTreeProcessor() {
        return new PostgreSQLTreeProcessor();
    }

    @Override
    public ProcedureTranslator getProcedureTranslator(ResolvedProcedure procedure) {
        return new PostgresProcedureTranslator();
    }

    @Override
    public PostgresDDLGenerator getDDLGenerator() {
        return new PostgresDDLGenerator(getIdentifierQuotes());
    }

    @Override
    public PostgresIntrospectionHints getIntrospectionHints() {
        return new PostgresIntrospectionHints();
    }

    /**
     * Returns a {@link PostgresPkGenerator}.
     */
    @Override
    protected PkGenerator createPkGenerator() {
        return new PostgresPkGenerator();
    }

    @Override
    protected void executeSelect(TranslatedSelect select, Connection connection, StatementContext context)
            throws Exception {
        new PostgresSelectAction(select, this, rowReaderFactory).execute(connection, context);
    }

    @Override
    protected void executeProcedure(TranslatedProcedure procedure, Connection connection, StatementContext context)
            throws Exception {
        new PostgresProcedureAction(procedure, this, rowReaderFactory).execute(connection, context);
    }

    @Override
    protected void executeBatch(TranslatedBatch batch, Connection connection, StatementContext context)
            throws Exception {
        new PostgresBatchAction(batch, this, rowReaderFactory, runsAsBatch(batch)).execute(connection, context);
    }

    @Override
    public int preferredBindingType(int jdbcType) {
        return switch (jdbcType) {
            case Types.NCHAR -> Types.CHAR;
            case Types.NCLOB -> Types.CLOB;
            case Types.NVARCHAR -> Types.VARCHAR;
            case Types.LONGNVARCHAR -> Types.LONGVARCHAR;
            default -> jdbcType;
        };
    }

}
