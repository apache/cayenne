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
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypeFactory;
import org.apache.cayenne.access.types.ExtendedTypeMap;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.query.resolved.DeleteBatch;
import org.apache.cayenne.query.resolved.InsertBatch;
import org.apache.cayenne.query.resolved.UpdateBatch;

import java.util.List;

/**
 * A superclass of the detectors, that holds the runtime services passed to the constructors of the Databases, and
 * creates the ExtendedTypes of the Databases. The subclasses are created by DI, so they inject the services in their
 * own constructors.
 *
 * @since 6.0
 */
public abstract class BaseDetector implements DatabaseDetector {

    protected final SQLLogger sqlLogger;
    protected final SelectTranslator selectTranslator;
    protected final ProcedureTranslator procedureTranslator;
    protected final SQLTranslator sqlTranslator;
    protected final BatchTranslator<InsertBatch> insertBatchTranslator;
    protected final BatchTranslator<UpdateBatch> updateBatchTranslator;
    protected final BatchTranslator<DeleteBatch> deleteBatchTranslator;
    protected final RowReaderFactory rowReaderFactory;
    private final List<ExtendedType> defaultExtendedTypes;
    private final List<ExtendedType> userExtendedTypes;
    private final List<ExtendedTypeFactory> extendedTypeFactories;
    private final ValueObjectTypeRegistry valueObjectTypeRegistry;

    protected BaseDetector(
            SQLLogger sqlLogger,
            SelectTranslator selectTranslator,
            ProcedureTranslator procedureTranslator,
            SQLTranslator sqlTranslator,
            BatchTranslator<InsertBatch> insertBatchTranslator,
            BatchTranslator<UpdateBatch> updateBatchTranslator,
            BatchTranslator<DeleteBatch> deleteBatchTranslator,
            List<ExtendedType> defaultExtendedTypes,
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
        this.defaultExtendedTypes = defaultExtendedTypes;
        this.userExtendedTypes = userExtendedTypes;
        this.extendedTypeFactories = extendedTypeFactories;
        this.valueObjectTypeRegistry = valueObjectTypeRegistry;
        this.rowReaderFactory = rowReaderFactory;
    }

    /**
     * Creates the ExtendedTypeMap of the Database: the default types, overridden by the database-specific
     * {@link #extendedTypeOverrides()}, overridden by the user types.
     */
    protected ExtendedTypeMap createExtendedTypes() {
        return ExtendedTypeMap.of(
                defaultExtendedTypes,
                extendedTypeOverrides(),
                userExtendedTypes,
                extendedTypeFactories,
                valueObjectTypeRegistry);
    }

    /**
     * Returns the database-specific ExtendedTypes, that override the default types of the same Java classes, and are
     * overridden by the user types. There are none by default. A subclass of the detector may override this method
     * to add or replace types.
     */
    protected List<ExtendedType> extendedTypeOverrides() {
        return List.of();
    }
}
