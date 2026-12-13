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

package org.apache.cayenne.db.generic;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.DataRow;
import org.apache.cayenne.ObjectId;
import org.apache.cayenne.ResultIterator;
import org.apache.cayenne.UpdateResult;
import org.apache.cayenne.access.OptimisticLockException;
import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.jdbc.PSBatchParameter;
import org.apache.cayenne.access.jdbc.PSParameter;
import org.apache.cayenne.access.jdbc.RSColumn;
import org.apache.cayenne.access.jdbc.RSIterator;
import org.apache.cayenne.access.jdbc.reader.RowReader;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.translator.TranslatedBatch;
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypeMap;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.map.compiled.CompiledAttribute;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.map.compiled.CompiledJoin;
import org.apache.cayenne.query.resolved.BatchRow;
import org.apache.cayenne.query.resolved.InsertBatch;
import org.apache.cayenne.query.resolved.ResolvedBatch;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Runs a translated batch, as a JDBC batch or one row at a time, reporting the update counts and
 * the generated keys.
 *
 * @since 6.0
 */
public class GenericBatchAction {

    protected final Database database;
    protected final RowReaderFactory rowReaderFactory;
    protected final TranslatedBatch translated;
    protected final ResolvedBatch query;
    protected final boolean runningAsBatch;
    protected RSColumn[] keyColumns;

    public GenericBatchAction(
            TranslatedBatch translated,
            Database database,
            RowReaderFactory rowReaderFactory,
            boolean runningAsBatch) {
        this.database = database;
        this.rowReaderFactory = rowReaderFactory;
        this.translated = translated;
        this.query = translated.query();
        this.runningAsBatch = runningAsBatch;
    }

    /**
     * Returns the batch executed by this action.
     */
    public void execute(Connection connection, StatementContext context) throws Exception {

        boolean isBatch = canRunAsBatch();
        boolean generatesKeys = hasGeneratedKeys() && supportsGeneratedKeys(isBatch);

        if (isBatch) {
            runAsBatch(connection, context, generatesKeys);
        } else {
            runAsIndividualQueries(connection, context, generatesKeys);
        }
    }

    protected boolean canRunAsBatch() {
        if (!runningAsBatch || query.rows().size() <= 1) {
            return false;
        }

        if (hasGeneratedKeys()) {
            // turn off batch mode if we generate keys but can't do so in a batch
            return supportsGeneratedKeys(true)
                    && query.table().joins().stream().noneMatch(CompiledJoin::isReflexive);
        }

        return true;
    }

    protected void runAsBatch(Connection con, StatementContext context, boolean generatesKeys) throws Exception {


        try (PreparedStatement statement = prepareStatement(con, generatesKeys)) {
            for (int row = 0; row < query.rows().size(); row++) {
                PSParameter<?>[] bindings = rowBindings(row, database.getExtendedTypes());
                for (PSParameter<?> b : bindings) {
                    database.bindParameter(statement, b);
                }
                statement.addBatch();
            }

            // execute the whole batch
            int[] results = statement.executeBatch();
            context.addResult(new UpdateResult(results));

            if (generatesKeys) {
                processGeneratedKeys(statement, context, query.rows());
            }
        }
    }

    /**
     * Executes batch as individual queries over the same prepared statement.
     */
    protected void runAsIndividualQueries(Connection connection, StatementContext context, boolean generatesKeys)
            throws Exception {

        if (query.rows().isEmpty()) {
            return;
        }

        boolean useOptimisticLock = query.usingOptimisticLocking();

        try (PreparedStatement statement = prepareStatement(connection, generatesKeys)) {
            List<BatchRow> rows = query.rows();
            for (int i = 0; i < rows.size(); i++) {
                BatchRow row = rows.get(i);
                PSParameter<?>[] bindings = rowBindings(i, database.getExtendedTypes());
                for (PSParameter<?> b : bindings) {
                    database.bindParameter(statement, b);
                }

                int updated = statement.executeUpdate();
                if (useOptimisticLock && updated != 1) {
                    throw new OptimisticLockException(row.objectId(), query.table(), row.qualifier(), translated);
                }

                context.addResult(new UpdateResult(new int[]{updated}));

                if (generatesKeys) {
                    processGeneratedKeys(statement, context, row);
                }
            }
        }
    }

    /**
     * Resolves the bindings of a single row from the batch bindings, as an array of statement parameters with the
     * actual values and extended types.
     */
    protected PSParameter<?>[] rowBindings(int row, ExtendedTypeMap extendedTypes) {
        PSBatchParameter[] template = translated.bindings();
        PSParameter<?>[] bindings = new PSParameter[template.length];
        for (int j = 0; j < template.length; j++) {
            bindings[j] = bind(template[j], row, extendedTypes);
        }
        return bindings;
    }

    @SuppressWarnings("unchecked")
    private static <T> PSParameter<T> bind(PSBatchParameter parameter, int row, ExtendedTypeMap extendedTypes) {
        Object value = parameter.getValue(row);
        CompiledColumn column = parameter.attribute();

        if (value == null && column.isPrimaryKey()) {
            String entity = column.table() != null ? column.table().name() : "<null>";
            throw new CayenneRuntimeException("Failed to generate PK: %s.%s", entity, column.name());
        }

        ExtendedType<T> extendedType = value != null
                ? extendedTypes.getRegisteredType(value.getClass())
                : extendedTypes.getDefaultType();

        return new PSParameter<>((T) value, parameter.psPosition(), parameter.psType(), parameter.psScale(),
                extendedType, parameter.attribute());
    }

    protected PreparedStatement prepareStatement(Connection connection, boolean generatedKeys) throws SQLException {
        return generatedKeys
                ? connection.prepareStatement(translated.sql(), Statement.RETURN_GENERATED_KEYS)
                : connection.prepareStatement(translated.sql());
    }

    protected boolean supportsGeneratedKeys(boolean isBatch) {
        // see if we are configured to support generated keys
        return isBatch
                ? database.supportsGeneratedKeysForBatchInserts()
                : database.supportsGeneratedKeys();
    }

    /**
     * Returns whether the batch is an insert into an entity with a generated PK, i.e. whether the keys must be read
     * back from the statement.
     */
    protected boolean hasGeneratedKeys() {
        // see if the query needs them
        if (query instanceof InsertBatch) {
            // see if any of the generated attributes is PK
            for (CompiledColumn column : query.table().generatedColumns()) {
                if (column.isPrimaryKey()) {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Implements generated keys extraction supported in JDBC 3.0 specification for a single row.
     */
    protected void processGeneratedKeys(Statement statement, StatementContext context, BatchRow row)
            throws SQLException {
        processGeneratedKeys(statement, context, Collections.singletonList(row));
    }

    /**
     * Implements generated keys extraction supported in JDBC 3.0 specification for a batch of rows.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    protected void processGeneratedKeys(Statement statement, StatementContext context, List<BatchRow> rows)
            throws SQLException {

        ResultSet keysRS = statement.getGeneratedKeys();

        // TODO: andrus, 7/4/2007 - use a different form of Statement.execute -
        //  "execute(String,String[])" to be able to map generated column names
        // (this way we can support multiple columns..
        // although need to check how well this works with most common drivers)

        RSColumn.RowBuilder rowBuilder = RSColumn.rowBuilder();

        if (this.keyColumns == null) {

            // attempt to figure out the right descriptor from the mapping...
            Collection<CompiledColumn> generated = query.table().generatedColumns();
            if (generated.size() == 1 && keysRS.getMetaData().getColumnCount() == 1) {
                CompiledColumn key = generated.iterator().next();

                // use column name from result set, but type and Java class from DB attribute
                ResultSetMetaData md = keysRS.getMetaData();
                String columnName = md.getColumnLabel(1);
                if (columnName == null || columnName.isEmpty()) {
                    columnName = md.getColumnName(1);
                    if (columnName == null || columnName.isEmpty()) {
                        columnName = "column_1";
                    }
                }

                ExtendedType type = database.getExtendedTypes()
                        .getRegisteredType(typeForGeneratedPK(context, key));
                rowBuilder.columns(new RSColumn(columnName, key.jdbcType(), columnName, type, null));
            } else {
                rowBuilder.resultSet(keysRS);
            }

            this.keyColumns = rowBuilder.build(database.getExtendedTypes());
        }

        RowReader<?> rowReader = rowReaderFactory
                .rowReader(keyColumns, null, query, database);

        // generated keys are small (one row per inserted row), so materialize them here rather than keeping a live,
        // single-use iterator
        List<DataRow> keys;
        try (ResultIterator<?> iterator = new RSIterator(null, keysRS, rowReader)) {
            keys = (List<DataRow>) iterator.allRows();
        }

        applyGeneratedKeys(keys, rows);
        context.addGeneratedKeys(keys);
    }

    /**
     * Writes the generated keys into the replacement ids of the inserted objects, in the order of the rows.
     */
    protected void applyGeneratedKeys(List<DataRow> keys, List<BatchRow> rows) {
        if (keys.size() != rows.size()) {
            throw new CayenneRuntimeException("Mismatching number of generated PKs: expected %d, instead got %d",
                    rows.size(), keys.size());
        }

        for (int i = 0; i < keys.size(); i++) {
            DataRow key = keys.get(i);
            if (key.isEmpty()) {
                throw new CayenneRuntimeException("Empty key generated.");
            }

            ObjectId idToUpdate = rows.get(i).objectId();
            if (idToUpdate == null || !idToUpdate.isTemporary()) {
                // why would this happen?
                return;
            }

            for (CompiledColumn column : query.table().generatedColumns()) {
                // batch can have generated attributes that are not PKs, e.g. columns with DB DEFAULT values. Ignore
                // those.
                if (column.isPrimaryKey()) {

                    Object value = key.get(column.name());

                    // As of now (01/2005) many tested drivers don't provide decent descriptors of identity result
                    // sets, so a data row may contain garbage labels.
                    if (value == null) {
                        value = key.values().iterator().next();
                    }

                    // I guess we should override any existing value, as generated key is the latest thing that
                    // exists in the DB.
                    idToUpdate.getReplacementIdMap().put(column.name(), value);
                    break;
                }
            }
        }
    }

    private String typeForGeneratedPK(StatementContext context, CompiledColumn key) {
        String entityName = query.rows().getFirst().objectId().getEntityName();
        CompiledEntity entity = context.getMapping().entity(entityName);
        if (entity != null) {
            CompiledAttribute attributeForDbAttribute = entity.attributeForColumn(key);
            if (attributeForDbAttribute != null) {
                return attributeForDbAttribute.valueClassName();
            }
        }
        return key.valueClassName();
    }
}
