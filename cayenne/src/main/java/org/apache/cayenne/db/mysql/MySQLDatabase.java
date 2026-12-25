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

package org.apache.cayenne.db.mysql;

import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.sqlbuilder.sqltree.SQLTreeProcessor;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.translator.TranslatedProcedure;
import org.apache.cayenne.access.translator.TranslatedSelect;
import org.apache.cayenne.access.types.ExtendedTypes;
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
 * Database implementation for MySQL RDBMS.
 */
public class MySQLDatabase extends GenericDatabase {

    private final boolean caseInsensitiveCollations;
    private final int streamingFetchSize;

    /**
     * @param streamingFetchSize the fetch size that makes the JDBC driver stream a result instead of reading it in
     *                           memory. It is different in the MySQL and MariaDB drivers
     */
    public MySQLDatabase(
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
            ExtendedTypes extendedTypes,
            RowReaderFactory rowReaderFactory,
            boolean caseInsensitiveCollations,
            int streamingFetchSize) {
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
                new IdentifierQuotes("`", "`"));

        this.caseInsensitiveCollations = caseInsensitiveCollations;
        this.streamingFetchSize = streamingFetchSize;

        setSupportsBatchUpdates(true);
        setSupportsGeneratedKeys(true);
    }

    @Override
    public String getDialect() {
        return Dialects.MYSQL;
    }

    @Override
    public SQLTreeProcessor getSqlTreeProcessor() {
        return MySQLTreeProcessor.getInstance(caseInsensitiveCollations);
    }

    @Override
    public ProcedureTranslator getProcedureTranslator(ResolvedProcedure procedure) {
        return new MySQLProcedureTranslator();
    }

    @Override
    public MySQLDDLGenerator getDDLGenerator() {
        return new MySQLDDLGenerator(getIdentifierQuotes());
    }

    @Override
    public MySQLIntrospectionHints getIntrospectionHints() {
        return new MySQLIntrospectionHints();
    }

    /**
     * Returns a {@link MySQLPkGenerator}.
     */
    @Override
    protected PkGenerator createPkGenerator() {
        return new MySQLPkGenerator();
    }

    /**
     * Uses special action builder to create the right action.
     *
     * @since 1.2
     */
    @Override
    protected void executeSelect(TranslatedSelect select, Connection connection, StatementContext context)
            throws Exception {
        new MySQLSelectAction(select, this, rowReaderFactory, streamingFetchSize).execute(connection, context);
    }

    @Override
    protected void executeProcedure(TranslatedProcedure procedure, Connection connection, StatementContext context)
            throws Exception {
        new MySQLProcedureAction(procedure, this, rowReaderFactory).execute(connection, context);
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
