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

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.types.BigDecimalType;
import org.apache.cayenne.access.types.BooleanType;
import org.apache.cayenne.access.types.ByteArrayType;
import org.apache.cayenne.access.types.ByteType;
import org.apache.cayenne.access.types.ByteWrapperArrayType;
import org.apache.cayenne.access.types.CalendarType;
import org.apache.cayenne.access.types.CharArrayType;
import org.apache.cayenne.access.types.CharType;
import org.apache.cayenne.access.types.CharacterArrayType;
import org.apache.cayenne.access.types.DateType;
import org.apache.cayenne.access.types.DoubleType;
import org.apache.cayenne.access.types.DurationType;
import org.apache.cayenne.access.types.EnumTypeFactory;
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypeFactory;
import org.apache.cayenne.access.types.ExtendedTypes;
import org.apache.cayenne.access.types.FloatType;
import org.apache.cayenne.access.types.GeoJsonType;
import org.apache.cayenne.access.types.IntegerType;
import org.apache.cayenne.access.types.InternalUnsupportedTypeFactory;
import org.apache.cayenne.access.types.LocalDateTimeType;
import org.apache.cayenne.access.types.LocalDateType;
import org.apache.cayenne.access.types.LocalTimeType;
import org.apache.cayenne.access.types.LongType;
import org.apache.cayenne.access.types.SerializableTypeFactory;
import org.apache.cayenne.access.types.ShortType;
import org.apache.cayenne.access.types.TimeType;
import org.apache.cayenne.access.types.TimestampType;
import org.apache.cayenne.access.types.UUIDType;
import org.apache.cayenne.access.types.UtilDateType;
import org.apache.cayenne.access.types.ValueObjectExtendedType;
import org.apache.cayenne.access.types.ValueObjectType;
import org.apache.cayenne.access.types.ValueObjectTypes;
import org.apache.cayenne.access.types.VoidType;
import org.apache.cayenne.access.types.WktType;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.query.resolved.DeleteBatch;
import org.apache.cayenne.query.resolved.InsertBatch;
import org.apache.cayenne.query.resolved.UpdateBatch;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
    private final ValueObjectTypes valueObjectTypes;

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
            ValueObjectTypes valueObjectTypes,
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
        this.valueObjectTypes = valueObjectTypes;
        this.rowReaderFactory = rowReaderFactory;
    }

    /**
     * Creates the ExtendedTypes of the Database. Its types are those of the Database (see
     * {@link #appendExtendedTypes(List)}), overridden by the user types, and the types derived from them for the
     * classes with no other type: of the value objects, converted to and from their target classes, and of char[],
     * Character[] and Byte[], stored as String and byte[]. Its type factories are the user factories, followed by
     * those of the Database (see {@link #appendExtendedTypeFactories(List, Map)}).
     */
    @SuppressWarnings("unchecked")
    protected ExtendedTypes createExtendedTypes() {
        List<ExtendedType<?>> databaseTypes = new ArrayList<>();
        appendExtendedTypes(databaseTypes);

        // a later type replaces an earlier one of the same Java class, so the user types replace the database ones
        Map<String, ExtendedType<?>> types = new HashMap<>();
        databaseTypes.forEach(t -> types.put(t.getClassName(), t));
        userExtendedTypes.forEach(t -> types.put(t.getClassName(), t));

        // the types derived from the other types are created once all of those are known, and added after, so that
        // a derived type can't be derived from another one. A type registered for the same class takes precedence
        ExtendedType<String> stringType = (ExtendedType<String>) types.get(String.class.getName());
        ExtendedType<byte[]> bytesType = (ExtendedType<byte[]>) types.get("byte[]");

        Map<String, ExtendedType<?>> derivedTypes = new HashMap<>();
        for (ValueObjectType<?, ?> type : valueObjectTypes.getTypes()) {
            derivedTypes.put(type.getValueType().getCanonicalName(), valueObjectExtendedType(type, types));
        }
        derivedTypes.putIfAbsent("char[]", new CharArrayType(stringType));
        derivedTypes.putIfAbsent("java.lang.Character[]", new CharacterArrayType(stringType));
        derivedTypes.putIfAbsent("java.lang.Byte[]", new ByteWrapperArrayType(bytesType));
        derivedTypes.forEach(types::putIfAbsent);

        List<ExtendedTypeFactory> factories = new ArrayList<>(extendedTypeFactories);
        appendExtendedTypeFactories(factories, types);

        return new ExtendedTypes(types, factories);
    }

    @SuppressWarnings("unchecked")
    private static <T, E> ExtendedType<T> valueObjectExtendedType(
            ValueObjectType<T, E> type,
            Map<String, ExtendedType<?>> types) {

        ExtendedType<E> targetType = (ExtendedType<E>) types.get(type.getTargetType().getCanonicalName());
        if (targetType == null) {
            throw new CayenneRuntimeException(
                    "No ExtendedType for %s, the target class of the value object type of %s",
                    type.getTargetType().getName(),
                    type.getValueType().getName());
        }

        return new ValueObjectExtendedType<>(targetType, type);
    }

    /**
     * Appends the ExtendedTypes of the Database to the list. These are the types of a generic database, followed by the
     * types that a database factory of a specific database appends in its override of this method, replacing the
     * generic ones registered for the same Java classes. A subclass of a database factory may override this method to
     * append more types, calling the super method first.
     */
    protected void appendExtendedTypes(List<ExtendedType<?>> types) {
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

    /**
     * Appends the ExtendedTypeFactories of the Database to the list. They are consulted in the list order for a Java
     * class with no ExtendedType, after the user factories. These are the factories of a generic database: of the
     * internal Cayenne values, enums and, as the last resort, Serializable objects. A subclass of a database factory
     * may override this method to add the factories that precede the generic ones, before calling the super method.
     *
     * @param types the ExtendedTypes of the Database, that the created types may delegate to
     */
    @SuppressWarnings("unchecked")
    protected void appendExtendedTypeFactories(
            List<ExtendedTypeFactory> factories,
            Map<String, ExtendedType<?>> types) {

        factories.add(new InternalUnsupportedTypeFactory());
        factories.add(new EnumTypeFactory());
        factories.add(new SerializableTypeFactory((ExtendedType<byte[]>) types.get("byte[]")));
    }
}
