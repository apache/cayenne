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

package org.apache.cayenne.db.db2;

import org.apache.cayenne.CoreModule;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.types.ByteArrayType;
import org.apache.cayenne.access.types.CharType;
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypeFactory;
import org.apache.cayenne.access.types.JsonType;
import org.apache.cayenne.access.types.ValueObjectTypes;
import org.apache.cayenne.db.BaseDatabaseFactory;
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
 * @since 1.2
 */
public class DB2DatabaseFactory extends BaseDatabaseFactory {

    public DB2DatabaseFactory(
            @Inject SQLLogger sqlLogger,
            @Inject SelectTranslator selectTranslator,
            @Inject ProcedureTranslator procedureTranslator,
            @Inject SQLTranslator sqlTranslator,
            @Inject(BatchTranslator.INSERT) BatchTranslator<InsertBatch> insertBatchTranslator,
            @Inject(BatchTranslator.UPDATE) BatchTranslator<UpdateBatch> updateBatchTranslator,
            @Inject(BatchTranslator.DELETE) BatchTranslator<DeleteBatch> deleteBatchTranslator,
            @Inject(CoreModule.USER_TYPES_LIST) List<ExtendedType> userExtendedTypes,
            @Inject(CoreModule.TYPE_FACTORIES_LIST) List<ExtendedTypeFactory> extendedTypeFactories,
            @Inject ValueObjectTypes valueObjectTypes,
            @Inject RowReaderFactory rowReaderFactory) {

        super(
                sqlLogger,
                selectTranslator,
                procedureTranslator,
                sqlTranslator,
                insertBatchTranslator,
                updateBatchTranslator,
                deleteBatchTranslator,
                userExtendedTypes,
                extendedTypeFactories,
                valueObjectTypes,
                rowReaderFactory);
    }

    @Override
    public boolean supportsDatabase(DatabaseMetaData md) throws SQLException {
        String dbName = md.getDatabaseProductName();
        return dbName != null && dbName.toUpperCase().contains("DB2");
    }

    @Override
    public DB2Database database(
            String name,
            DataSource dataSource,
            PkGenerator pkGenerator,
            DatabaseMetaData md) throws SQLException {

        return new DB2Database(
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
                isLinuxUnixWindows(md));
    }

    // DB2 for Linux, UNIX and Windows adds the platform to the name, e.g. "DB2/LINUXX8664" or "DB2/NT64". The name is
    // "DB2 UDB for AS/400" on IBM i, and "DB2" on z/OS.
    static boolean isLinuxUnixWindows(DatabaseMetaData md) throws SQLException {
        String dbName = md.getDatabaseProductName();
        return dbName != null && dbName.toUpperCase().startsWith("DB2/");
    }

    @Override
    protected void appendExtendedTypes(List<ExtendedType<?>> types) {
        super.appendExtendedTypes(types);

        // specially configured CharType handler
        CharType charType = new CharType(true, true);
        types.add(charType);
        // boolean type working with numeric columns
        types.add(new DB2BooleanType());
        types.add(new ByteArrayType(false, false));
        types.add(new JsonType(charType, true));
        // DB2 driver has no reliable java.time support in getObject/setObject
        types.add(new DB2LocalDateType());
        types.add(new DB2LocalTimeType());
        types.add(new DB2LocalDateTimeType());
    }
}
