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

package org.apache.cayenne.access.flush;

import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.ObjectId;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.access.flush.operation.DbRowOpVisitor;
import org.apache.cayenne.access.flush.operation.DeleteDbRowOp;
import org.apache.cayenne.access.flush.operation.InsertDbRowOp;
import org.apache.cayenne.access.types.ValueObjectType;
import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.exp.DbPathExp;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledAttribute;
import org.apache.cayenne.map.compiled.CompiledEntity;

import java.util.Map;

/**
 * Visitor that fills replacement map of {@link ObjectId}s of inserted objects.
 *
 * @since 4.2
 */
class PermanentObjectIdVisitor implements DbRowOpVisitor<Void> {

    private final CayenneRuntime runtime;
    private final CompiledMapping mapping;
    private final ValueObjectTypeRegistry valueObjectTypeRegistry;

    private CompiledEntity lastEntity;
    private CompiledTable lastTable;
    private Database lastDatabase;
    private String lastEntityName;

    PermanentObjectIdVisitor(CayenneRuntime runtime, ValueObjectTypeRegistry valueObjectTypeRegistry) {
        this.runtime = runtime;
        this.mapping = runtime.getMapping();
        this.valueObjectTypeRegistry = valueObjectTypeRegistry;
    }

    @Override
    public Void visitInsert(InsertDbRowOp dbRow) {
        ObjectId id = dbRow.getChangeId();
        if (id == null || !id.isTemporary()) {
            return null;
        }

        if ((lastEntity == null && lastTable == null) || !id.getEntityName().equals(lastEntityName)) {
            lastEntityName = id.getEntityName();
            if (lastEntityName.startsWith(DbPathExp.DB_PREFIX)) {
                lastTable = mapping.schema().table(lastEntityName.substring(DbPathExp.DB_PREFIX.length()));
                lastEntity = null;
                lastDatabase = DefaultRuntimeFlushAction.database(runtime, lastTable.map());
            } else {
                lastEntity = mapping.entity(id.getEntityName());
                lastTable = lastEntity.table();
                lastDatabase = DefaultRuntimeFlushAction.database(runtime, lastEntity.map());
            }
        }

        createPermanentId(dbRow);
        return null;
    }

    @Override
    public Void visitDelete(DeleteDbRowOp dbRow) {
        // flattened ids will be temporary for delete operation, replace it
        if (dbRow.getChangeId().isTemporary() && dbRow.getChangeId().isReplacementIdAttached()) {
            dbRow.setChangeId(dbRow.getChangeId().createReplacementId());
        }
        return null;
    }

    private void createPermanentId(InsertDbRowOp dbRow) {
        ObjectId id = dbRow.getChangeId();
        boolean supportsGeneratedKeys = lastDatabase.supportsGeneratedKeys();
        PkGenerator pkGenerator = lastDatabase.getPkGenerator();

        // modify replacement id directly...
        Map<String, Object> idMap = id.getReplacementIdMap();

        boolean autoPkDone = false;

        for (CompiledColumn column : lastTable.primaryKey()) {
            String dbAttrName = column.name();

            if (idMap.containsKey(dbAttrName)) {
                continue;
            }

            CompiledAttribute attribute = lastEntity != null ? lastEntity.attributeForColumn(column) : null;

            // handle meaningful PK
            if (attribute != null) {
                Object value = attribute.readPropertyDirectly(dbRow.getObject());
                if (value != null) {
                    // primitive 0 has to be treated as NULL, or otherwise we can't generate PK for POJO's
                    Class<?> javaClass = attribute.valueClass();
                    if (!javaClass.isPrimitive() || !(value instanceof Number number) || number.intValue() != 0) {
                        idMap.put(dbAttrName, value);
                        continue;
                    }
                }
            }

            // skip db-generated
            if (supportsGeneratedKeys && column.isGenerated()) {
                // mark that this attribute should be generated at insert time
                idMap.put(dbAttrName, IdGenerationMarker.marker());
                continue;
            }

            // only a single key can be generated from DB... if this is done already in this loop, we must bail out.
            if (autoPkDone) {
                throw new CayenneRuntimeException("Primary Key autogeneration only works for a single attribute.");
            }

            // finally, use database generation mechanism
            try {
                Object pkValue = pkGenerator.generatePk(lastDatabase, column);
                idMap.put(dbAttrName, attribute != null ? toAttributeType(pkValue, attribute.valueClass()) : pkValue);
                autoPkDone = true;
            } catch (Exception ex) {
                throw new CayenneRuntimeException("Error generating PK: %s", ex, ex.getMessage());
            }
        }
    }


    /**
     * Converts a generated key to the Java type of the ObjAttribute mapped to the PK, when that type is a value object
     * type. A key of any other Java type is returned as is.
     */
    @SuppressWarnings("unchecked")
    private Object toAttributeType(Object pkValue, Class<?> javaType) {
        if (valueObjectTypeRegistry == null) {
            return pkValue;
        }

        ValueObjectType<Object, Object> converter = (ValueObjectType<Object, Object>) valueObjectTypeRegistry.getValueType(javaType);
        if (converter == null) {
            return pkValue;
        }

        return converter.toJavaObject(toTargetType(pkValue, converter.getTargetType()));
    }

    // a generated numeric key is a Long or an Integer depending on the PK column type, while the value object type
    // converts from its own target type, so bring the number to that type before converting
    private static Object toTargetType(Object pkValue, Class<?> targetType) {
        if (pkValue instanceof Number number) {
            if (targetType == Long.class) {
                return number.longValue();
            }
            if (targetType == Integer.class) {
                return number.intValue();
            }
        }
        return pkValue;
    }
}
