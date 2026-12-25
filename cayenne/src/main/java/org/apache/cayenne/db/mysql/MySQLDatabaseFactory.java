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

import org.apache.cayenne.CoreModule;
import org.apache.cayenne.RuntimeProperties;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.types.ByteArrayType;
import org.apache.cayenne.access.types.CharType;
import org.apache.cayenne.access.types.DateType;
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypeFactory;
import org.apache.cayenne.access.types.JsonType;
import org.apache.cayenne.access.types.TimeType;
import org.apache.cayenne.access.types.TimestampType;
import org.apache.cayenne.access.types.UtilDateType;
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
 * Detects MySQL database from JDBC metadata.
 * 
 * @since 1.2
 */
public class MySQLDatabaseFactory extends BaseDatabaseFactory {

    protected final RuntimeProperties runtimeProperties;

    public MySQLDatabaseFactory(
            @Inject SQLLogger sqlLogger,
            @Inject SelectTranslator selectTranslator,
            @Inject ProcedureTranslator procedureTranslator,
            @Inject SQLTranslator sqlTranslator,
            @Inject(BatchTranslator.INSERT) BatchTranslator<InsertBatch> insertBatchTranslator,
            @Inject(BatchTranslator.UPDATE) BatchTranslator<UpdateBatch> updateBatchTranslator,
            @Inject(BatchTranslator.DELETE) BatchTranslator<DeleteBatch> deleteBatchTranslator,
            @Inject RuntimeProperties runtimeProperties,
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

        this.runtimeProperties = runtimeProperties;
    }

    @Override
    public boolean supportsDatabase(DatabaseMetaData md) throws SQLException {
        String dbName = md.getDatabaseProductName();
        if (dbName == null) {
            return false;
        }

        // MariaDB is handled as MySQL. Its own driver reports "MariaDB", while the MySQL driver reports "MySQL" for it
        String upper = dbName.toUpperCase();
        return upper.contains("MYSQL") || upper.contains("MARIADB");
    }

    @Override
    public MySQLDatabase database(
            String name,
            DataSource dataSource,
            PkGenerator pkGenerator,
            DatabaseMetaData md) throws SQLException {

        return new MySQLDatabase(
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
                runtimeProperties.getBoolean(RuntimeProperties.CI_PROPERTY, false),
                streamingFetchSize(md));
    }

    // the fetch size that switches the JDBC driver to streaming the results
    static int streamingFetchSize(DatabaseMetaData md) throws SQLException {
        // Integer.MIN_VALUE is a special value that turns on streaming in the MySQL driver. The MariaDB driver rejects
        // it, and streams with any positive fetch size, i.e. the number of rows to keep in memory
        String driverName = md.getDriverName();
        return driverName != null && driverName.toUpperCase().contains("MARIADB") ? 100 : Integer.MIN_VALUE;
    }

    @Override
    protected void appendExtendedTypes(List<ExtendedType<?>> types) {
        super.appendExtendedTypes(types);

        // must handle CLOBs as strings, otherwise there are problems with NULL clobs that are treated as empty
        // strings... somehow this doesn't happen for BLOBs (ConnectorJ v. 3.0.9)
        CharType charType = new CharType(false, false);
        types.add(charType);
        types.add(new ByteArrayType(false, false));
        types.add(new JsonType(charType, true));
        // non-default types for the dates, see CAY-2691
        types.add(new DateType(true));
        types.add(new TimeType(true));
        types.add(new TimestampType(true));
        types.add(new UtilDateType(true));
    }
}
