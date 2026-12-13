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

import org.apache.cayenne.CoreModule;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.types.ByteArrayType;
import org.apache.cayenne.access.types.ByteType;
import org.apache.cayenne.access.types.CharType;
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypeFactory;
import org.apache.cayenne.access.types.JsonType;
import org.apache.cayenne.access.types.ShortType;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.db.BaseDetector;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.query.resolved.DeleteBatch;
import org.apache.cayenne.query.resolved.InsertBatch;
import org.apache.cayenne.query.resolved.UpdateBatch;

import javax.sql.DataSource;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.List;

/**
 * Detects SQLServer database from JDBC metadata.
 *
 * @since 1.2
 */
public class SQLServerDetector extends BaseDetector {

    public SQLServerDetector(
            @Inject SQLLogger sqlLogger,
            @Inject SelectTranslator selectTranslator,
            @Inject ProcedureTranslator procedureTranslator,
            @Inject SQLTranslator sqlTranslator,
            @Inject(BatchTranslator.INSERT) BatchTranslator<InsertBatch> insertBatchTranslator,
            @Inject(BatchTranslator.UPDATE) BatchTranslator<UpdateBatch> updateBatchTranslator,
            @Inject(BatchTranslator.DELETE) BatchTranslator<DeleteBatch> deleteBatchTranslator,
            @Inject(CoreModule.DEFAULT_TYPES_LIST) List<ExtendedType> defaultExtendedTypes,
            @Inject(CoreModule.USER_TYPES_LIST) List<ExtendedType> userExtendedTypes,
            @Inject(CoreModule.TYPE_FACTORIES_LIST) List<ExtendedTypeFactory> extendedTypeFactories,
            @Inject ValueObjectTypeRegistry valueObjectTypeRegistry,
            @Inject RowReaderFactory rowReaderFactory) {

        super(
                sqlLogger,
                selectTranslator,
                procedureTranslator,
                sqlTranslator,
                insertBatchTranslator,
                updateBatchTranslator,
                deleteBatchTranslator,
                defaultExtendedTypes,
                userExtendedTypes,
                extendedTypeFactories,
                valueObjectTypeRegistry,
                rowReaderFactory);
    }

    @Override
    public boolean supportsDatabase(DatabaseMetaData md) throws SQLException {
        String dbName = md.getDatabaseProductName();
        return dbName != null && dbName.toUpperCase().contains("MICROSOFT SQL SERVER");
    }

    @Override
    public SQLServerDatabase database(
            String name,
            DataSource dataSource,
            PkGenerator pkGenerator,
            DatabaseMetaData md) throws SQLException {

        SQLServerDatabase database = new SQLServerDatabase(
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
                createExtendedTypes(),
                rowReaderFactory,
                md.getDatabaseMajorVersion());

        // detect whether generated keys are supported
        boolean generatedKeys = false;

        try {
            generatedKeys = md.supportsGetGeneratedKeys();
        } catch (Throwable th) {
            // catch exceptions resulting from incomplete JDBC3 implementation
            // ** we have to catch Throwable, as unimplemented methods would result in
            // "AbstractMethodError".
        }
        database.setSupportsGeneratedKeys(generatedKeys);
        return database;
    }

    /**
     * Returns the database-specific ExtendedTypes, that override the default types of the same Java classes, and are
     * overridden by the user types. A subclass of the detector may override this method to add or replace types.
     *
     * @since 6.0
     */
    protected List<ExtendedType> extendedTypeOverrides() {
        CharType charType = new CharType(true, false);
        return List.of(
                charType,
                new ByteArrayType(true, false),
                // address driver inability to handle java.lang.Short and java.lang.Byte
                new ShortType(true),
                new ByteType(true),
                new JsonType(charType, true));
    }
}
