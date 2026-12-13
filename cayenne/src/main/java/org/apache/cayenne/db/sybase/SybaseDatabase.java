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

package org.apache.cayenne.db.sybase;

import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.sqlbuilder.sqltree.SQLTreeProcessor;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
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
import org.apache.cayenne.query.resolved.UpdateBatch;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Types;

/**
 * Database implementation for Sybase RDBMS.
 */
public class SybaseDatabase extends GenericDatabase {

    public SybaseDatabase(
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
                new IdentifierQuotes("[", "]"));
        
		this.setSupportsGeneratedKeys(true);
    }

    @Override
    public String getDialect() {
        return Dialects.SYBASE;
    }

    @Override
    public SQLTreeProcessor getSqlTreeProcessor() {
        return new SybaseSQLTreeProcessor();
    }

    @Override
    public SybaseDDLGenerator getDDLGenerator() {
        return new SybaseDDLGenerator(getIdentifierQuotes());
    }

    /**
     * Returns a {@link SybasePkGenerator}.
     */
    @Override
    protected PkGenerator createPkGenerator() {
        return new SybasePkGenerator();
    }

    @Override
    protected void executeSelect(TranslatedSelect select, Connection connection, StatementContext context)
            throws Exception {
        new SybaseSelectAction(select, this, rowReaderFactory).execute(connection, context);
    }

    @Override
    @SuppressWarnings("rawtypes")
    protected void bind(PreparedStatement statement, Object value, int psPosition, int psType, int psScale,
                        ExtendedType binder) throws Exception {

        // Sybase driver doesn't like CLOBs and BLOBs as parameters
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
}
