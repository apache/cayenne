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

package org.apache.cayenne.db.sqlserver;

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
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypeMap;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.Dialects;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.db.generic.GenericDatabase;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.query.resolved.DeleteBatch;
import org.apache.cayenne.query.resolved.InsertBatch;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.apache.cayenne.query.resolved.UpdateBatch;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Types;

/**
 * Cayenne Database implementation for Microsoft SQL Server RDBMS.
 *
 * @since 1.1
 */
public class SQLServerDatabase extends GenericDatabase {

    // the major version of the database: versions 12 and higher support OFFSET / FETCH, the older ones use TOP N
    private final Integer version;

    public SQLServerDatabase(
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
            RowReaderFactory rowReaderFactory,
            Integer version) {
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
                new IdentifierQuotes("[", "]"));

        this.version = version;

        this.setSupportsGeneratedKeys(true);
        this.setSupportsBatchUpdates(true);
    }

    @Override
    public String getDialect() {
        return Dialects.SQLSERVER;
    }

    @Override
    public SQLTreeProcessor getSqlTreeProcessor() {
        return version != null && version >= 12 ? new SQLServerTreeProcessorV12() : new SQLServerTreeProcessor();
    }

    @Override
    public SQLServerDDLGenerator getDDLGenerator() {
        return new SQLServerDDLGenerator(getIdentifierQuotes());
    }

    @Override
    public SQLServerIntrospectionHints getIntrospectionHints() {
        return new SQLServerIntrospectionHints();
    }

    @Override
    @SuppressWarnings("rawtypes")
    protected void bind(PreparedStatement statement, Object value, int psPosition, int psType, int psScale,
                        ExtendedType binder) throws Exception {

        // SQL Server driver doesn't like CLOBs and BLOBs as parameters
        if (value == null) {
            int jdbcType = switch (psType) {
                case Types.CLOB, 0 -> Types.VARCHAR;
                case Types.BLOB -> Types.VARBINARY;
                default -> psType;
            };
            statement.setNull(psPosition, jdbcType);
        } else {
            super.bind(statement, value, psPosition, psType, psScale, binder);
        }
    }

    /**
     * Not supported, see: <a href="https://github.com/microsoft/mssql-jdbc/issues/245">mssql-jdbc #245</a>
     */
    @Override
    public boolean supportsGeneratedKeysForBatchInserts() {
        return false;
    }

    /**
     * Returns a {@link SQLServerPkGenerator}.
     */
    @Override
    protected PkGenerator createPkGenerator() {
        return new SQLServerPkGenerator();
    }

    @Override
    protected void executeSelect(TranslatedSelect select, Connection connection, StatementContext context)
            throws Exception {
        new SQLServerSelectAction(select, this, rowReaderFactory, needsInMemoryOffset(select.query()))
                .execute(connection, context);
    }

    @Override
    protected void executeProcedure(TranslatedProcedure procedure, Connection connection, StatementContext context)
            throws Exception {
        new SQLServerProcedureAction(procedure, this, rowReaderFactory).execute(connection, context);
    }

    @Override
    protected void executeBatch(TranslatedBatch batch, Connection connection, StatementContext context)
            throws Exception {
        new SQLServerBatchAction(batch, this, rowReaderFactory, runsAsBatch(batch)).execute(connection, context);
    }

    /**
     * SQL Server before version 12 has no OFFSET clause, and a later version needs an ORDER BY for it, so the offset
     * is applied in memory in those cases.
     */
    private boolean needsInMemoryOffset(ResolvedSelect select) {
        return select.orderings().isEmpty() || version == null || version < 12;
    }

    // overridden to make it accessible to the database factory
    @Override
    protected void setSupportsGeneratedKeys(boolean flag) {
        super.setSupportsGeneratedKeys(flag);
    }
}
