/*****************************************************************
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 * <p/>
 * https://www.apache.org/licenses/LICENSE-2.0
 * <p/>
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 ****************************************************************/

package org.apache.cayenne.db;

import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.types.BigDecimalType;
import org.apache.cayenne.access.types.BooleanType;
import org.apache.cayenne.access.types.ByteArrayType;
import org.apache.cayenne.access.types.ByteType;
import org.apache.cayenne.access.types.CalendarType;
import org.apache.cayenne.access.types.CharType;
import org.apache.cayenne.access.types.DateType;
import org.apache.cayenne.access.types.DoubleType;
import org.apache.cayenne.access.types.DurationType;
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypeFactory;
import org.apache.cayenne.access.types.ExtendedTypeMap;
import org.apache.cayenne.access.types.FloatType;
import org.apache.cayenne.access.types.GeoJsonType;
import org.apache.cayenne.access.types.IntegerType;
import org.apache.cayenne.access.types.LocalDateTimeType;
import org.apache.cayenne.access.types.LocalDateType;
import org.apache.cayenne.access.types.LocalTimeType;
import org.apache.cayenne.access.types.LongType;
import org.apache.cayenne.access.types.ShortType;
import org.apache.cayenne.access.types.TimeType;
import org.apache.cayenne.access.types.TimestampType;
import org.apache.cayenne.access.types.UUIDType;
import org.apache.cayenne.access.types.UtilDateType;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.access.types.VoidType;
import org.apache.cayenne.access.types.WktType;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.query.resolved.DeleteBatch;
import org.apache.cayenne.query.resolved.InsertBatch;
import org.apache.cayenne.query.resolved.UpdateBatch;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;

/**
 * A superclass of the database factories, that holds the runtime services passed to the constructors of the Databases,
 * and creates the ExtendedTypes of the Databases. The subclasses are created by DI, so they inject the services in
 * their own constructors.
 *
 * @since 6.0
 */
public abstract class BaseDatabaseFactory implements DatabaseFactory {

    protected final SQLLogger sqlLogger;
    protected final SelectTranslator selectTranslator;
    protected final ProcedureTranslator procedureTranslator;
    protected final SQLTranslator sqlTranslator;
    protected final BatchTranslator<InsertBatch> insertBatchTranslator;
    protected final BatchTranslator<UpdateBatch> updateBatchTranslator;
    protected final BatchTranslator<DeleteBatch> deleteBatchTranslator;
    protected final RowReaderFactory rowReaderFactory;
    private final List<ExtendedType> userExtendedTypes;
    private final List<ExtendedTypeFactory> extendedTypeFactories;
    private final ValueObjectTypeRegistry valueObjectTypeRegistry;

    protected BaseDatabaseFactory(
            SQLLogger sqlLogger,
            SelectTranslator selectTranslator,
            ProcedureTranslator procedureTranslator,
            SQLTranslator sqlTranslator,
            BatchTranslator<InsertBatch> insertBatchTranslator,
            BatchTranslator<UpdateBatch> updateBatchTranslator,
            BatchTranslator<DeleteBatch> deleteBatchTranslator,
            List<ExtendedType> userExtendedTypes,
            List<ExtendedTypeFactory> extendedTypeFactories,
            ValueObjectTypeRegistry valueObjectTypeRegistry,
            RowReaderFactory rowReaderFactory) {

        this.sqlLogger = sqlLogger;
        this.selectTranslator = selectTranslator;
        this.procedureTranslator = procedureTranslator;
        this.sqlTranslator = sqlTranslator;
        this.insertBatchTranslator = insertBatchTranslator;
        this.updateBatchTranslator = updateBatchTranslator;
        this.deleteBatchTranslator = deleteBatchTranslator;
        this.userExtendedTypes = userExtendedTypes;
        this.extendedTypeFactories = extendedTypeFactories;
        this.valueObjectTypeRegistry = valueObjectTypeRegistry;
        this.rowReaderFactory = rowReaderFactory;
    }

    /**
     * Creates the ExtendedTypeMap of the Database: the types of the Database (see
     * {@link #appendExtendedTypes(List)}), overridden by the user types.
     */
    protected ExtendedTypeMap createExtendedTypes() {
        List<ExtendedType> types = new ArrayList<>();
        appendExtendedTypes(types);
        types.addAll(userExtendedTypes);

        return ExtendedTypeMap.of(
                types,
                extendedTypeFactories,
                valueObjectTypeRegistry);
    }

    /**
     * Appends the ExtendedTypes of the Database to the list. These are the types of a generic database, followed by the
     * types that a database factory of a specific database appends in its override of this method, replacing the
     * generic ones registered for the same Java classes. A subclass of a database factory may override this method to
     * append more types, calling the super method first.
     */
    protected void appendExtendedTypes(List<ExtendedType> types) {
        types.add(new VoidType());
        types.add(new BigDecimalType());
        types.add(new BooleanType());
        types.add(new ByteType(false));
        types.add(new CharType(false, true));
        types.add(new DoubleType());
        types.add(new FloatType());
        types.add(new IntegerType());
        types.add(new LongType());
        types.add(new ShortType(false));
        types.add(new ByteArrayType(false, true));
        types.add(new DateType());
        types.add(new TimeType());
        types.add(new TimestampType());
        types.add(new DurationType());
        types.add(new LocalDateType());
        types.add(new LocalTimeType());
        types.add(new LocalDateTimeType());
        // TODO: this one should be converted from ExtendedType to ValueType
        types.add(new UtilDateType());
        types.add(new CalendarType<>(GregorianCalendar.class));
        types.add(new CalendarType<>(Calendar.class));
        types.add(new UUIDType());
        types.add(new GeoJsonType());
        types.add(new WktType());
    }
}
