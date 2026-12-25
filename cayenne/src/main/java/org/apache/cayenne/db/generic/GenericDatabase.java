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
import org.apache.cayenne.UpdateResult;
import org.apache.cayenne.CayenneSqlException;
import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.jdbc.CSParameter;
import org.apache.cayenne.access.jdbc.PSParameter;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.sqlbuilder.sqltree.SQLTreeProcessor;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.translator.TranslatedBatch;
import org.apache.cayenne.access.translator.TranslatedProcedure;
import org.apache.cayenne.access.translator.TranslatedSQL;
import org.apache.cayenne.access.translator.TranslatedSelect;
import org.apache.cayenne.access.translator.TranslatedStatement;
import org.apache.cayenne.access.translator.TranslatedUpdate;
import org.apache.cayenne.access.translator.objectquery.QualifiedUpdateTranslator;
import org.apache.cayenne.access.translator.objectquery.DefaultSelectTranslator;
import org.apache.cayenne.access.translator.procedure.DefaultProcedureTranslator;
import org.apache.cayenne.access.types.ExtendedType;
import org.apache.cayenne.access.types.ExtendedTypes;
import org.apache.cayenne.db.DDLGenerator;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.Dialects;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.IntrospectionHints;
import org.apache.cayenne.db.JdbcPkGenerator;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.log.NoopSQLLogger;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.query.resolved.DeleteBatch;
import org.apache.cayenne.query.resolved.InsertBatch;
import org.apache.cayenne.query.resolved.ResolvedProcedure;
import org.apache.cayenne.query.resolved.ResolvedQuery;
import org.apache.cayenne.query.resolved.ResolvedSQL;
import org.apache.cayenne.query.resolved.ResolvedDelete;
import org.apache.cayenne.query.resolved.ResolvedInsertSelect;
import org.apache.cayenne.query.resolved.ResolvedUpdate;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.apache.cayenne.query.resolved.UpdateBatch;
import org.apache.cayenne.tx.BaseTransaction;
import org.apache.cayenne.tx.Transaction;
import org.apache.cayenne.util.ToStringBuilder;
import org.apache.cayenne.util.Util;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * The generic {@link Database}, of the {@link Dialects#GENERIC} dialect, that relies on the standard JDBC and SQL only.
 * It is also the superclass of the database-specific implementations, e.g.
 * {@link org.apache.cayenne.db.postgres.PostgresDatabase}, that override the parts of its behavior that differ.
 *
 * @since 6.0
 */
public class GenericDatabase implements Database {

    private final String name;
    private final TransactionDataSource dataSource;
    private final PkGenerator pkGenerator;
    private final IdentifierQuotes identifierQuotes;

    private final SQLLogger sqlLogger;
    private final SelectTranslator selectTranslator;
    private final ProcedureTranslator procedureTranslator;
    private final SQLTranslator sqlTranslator;
    private final BatchTranslator<InsertBatch> insertBatchTranslator;
    private final BatchTranslator<UpdateBatch> updateBatchTranslator;
    private final BatchTranslator<DeleteBatch> deleteBatchTranslator;
    protected final RowReaderFactory rowReaderFactory;

    protected final ExtendedTypes extendedTypes;
    protected boolean supportsBatchUpdates;
    protected boolean supportsGeneratedKeys;

    /**
     * Creates a Database. Everything it needs is passed here, so the Database is ready to use once created. The
     * DataSource may be null for a Database that runs no queries.
     *
     * @param identifierQuotes the SQL identifier quotes of the database, e.g. those reported by the JDBC driver
     */
    public GenericDatabase(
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
            IdentifierQuotes identifierQuotes) {

        this.name = name;
        this.dataSource = dataSource != null ? new TransactionDataSource(name, dataSource) : null;
        this.identifierQuotes = Objects.requireNonNull(identifierQuotes, "Null identifierQuotes");

        this.sqlLogger = sqlLogger != null ? sqlLogger : NoopSQLLogger.getInstance();
        this.selectTranslator = selectTranslator;
        this.procedureTranslator = procedureTranslator;
        this.sqlTranslator = sqlTranslator;
        this.insertBatchTranslator = insertBatchTranslator;
        this.updateBatchTranslator = updateBatchTranslator;
        this.deleteBatchTranslator = deleteBatchTranslator;
        this.rowReaderFactory = rowReaderFactory;

        this.supportsBatchUpdates = false;

        this.extendedTypes = Objects.requireNonNull(extendedTypes, "Null extendedTypes");

        this.pkGenerator = pkGenerator != null ? pkGenerator : createPkGenerator();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getDialect() {
        return Dialects.GENERIC;
    }

    @Override
    public DataSource getDataSource() {
        return dataSource;
    }

    @Override
    public SQLLogger getSqlLogger() {
        return sqlLogger;
    }

    @Override
    public PkGenerator getPkGenerator() {
        return pkGenerator;
    }

    @Override
    public void execute(List<StatementContext> contexts) {
        if (contexts.isEmpty()) {
            return;
        }

        if (contexts.size() > 1 && contexts.getFirst().isIteratedResult()) {
            throw new CayenneRuntimeException(
                    "Iterated queries are not allowed in a batch. Batch size: %d", contexts.size());
        }

        Transaction tx = BaseTransaction.getThreadTransaction();

        Connection connection;
        try {
            connection = getDataSource().getConnection();
        } catch (Exception e) {
            if (tx != null) {
                tx.setRollbackOnly();
            }
            throw new CayenneRuntimeException("Global exception.", Util.unwindException(e));
        }

        SQLLogger logger = getSqlLogger();
        try {
            for (StatementContext context : contexts) {
                context.setLogger(logger);
                try {
                    TranslatedStatement translated = translate(context.getResolvedQuery(), context.getMapping());
                    context.setTranslatedStatement(translated);
                    execute(connection, context);
                    context.logComplete();
                } catch (Exception e) {
                    context.logError(e);

                    // preserve meaningful Cayenne exceptions, even when they wrap a lower-level cause; only wrap raw
                    // lower-level failures in a CayenneSqlException so they can be correlated with the failing
                    // statement
                    Throwable unwound = Util.unwindException(e, CayenneRuntimeException.class);
                    if (unwound instanceof CayenneRuntimeException cayenneException) {
                        throw cayenneException;
                    }
                    throw new CayenneSqlException("Query exception.", context, unwound);
                }
            }
        } finally {
            try {
                connection.close();
            } catch (SQLException e) {
                // ignore closing exceptions...
            }
        }
    }

    private void execute(Connection connection, StatementContext context) throws Exception {
        switch (context.getTranslatedStatement()) {
            case TranslatedSelect select -> executeSelect(select, connection, context);
            case TranslatedUpdate update -> executeUpdate(update, connection, context);
            case TranslatedSQL sql -> executeSQL(sql, connection, context);
            case TranslatedProcedure procedure -> executeProcedure(procedure, connection, context);
            case TranslatedBatch batch -> executeBatch(batch, connection, context);
        }
    }

    protected TranslatedStatement translate(ResolvedQuery query, CompiledMapping mapping) {
        return switch (query) {
            case ResolvedSelect select -> selectTranslator.translate(select, this, mapping);
            case ResolvedDelete delete -> new QualifiedUpdateTranslator(this, mapping).translate(delete);
            case ResolvedUpdate update -> new QualifiedUpdateTranslator(this, mapping).translate(update);
            case ResolvedInsertSelect insert -> new QualifiedUpdateTranslator(this, mapping).translate(insert);
            case ResolvedSQL sql -> sqlTranslator.translate(sql, this);
            case ResolvedProcedure procedure -> procedureTranslator.translate(procedure, this);
            case InsertBatch insert -> insertBatchTranslator.translate(insert, this);
            case UpdateBatch update -> updateBatchTranslator.translate(update, this);
            case DeleteBatch delete -> deleteBatchTranslator.translate(delete, this);
        };
    }

    /**
     * Runs a translated select on the connection, reporting the rows to the statement context.
     */
    protected void executeSelect(TranslatedSelect select, Connection connection, StatementContext context)
            throws Exception {
        new GenericSelectAction(select, this, rowReaderFactory).execute(connection, context);
    }

    /**
     * Runs a translated update or delete on the connection, reporting its update count to the statement context.
     */
    protected void executeUpdate(TranslatedUpdate update, Connection connection, StatementContext context)
            throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(update.sql())) {
            for (PSParameter<?> binding : update.bindings()) {
                bindParameter(statement, binding);
            }

            int queryTimeout = update.query().queryTimeout();
            if (queryTimeout != ResolvedQuery.QUERY_TIMEOUT_DEFAULT) {
                statement.setQueryTimeout(queryTimeout);
            }
            context.addResult(new UpdateResult(new int[]{statement.executeUpdate()}));
        }
    }

    /**
     * Runs a translated raw SQL statement on the connection, reporting its result sets and update counts to the
     * statement context.
     */
    protected void executeSQL(TranslatedSQL sql, Connection connection, StatementContext context) throws Exception {
        new GenericSQLAction(sql, this, rowReaderFactory).execute(connection, context);
    }

    /**
     * Runs a translated stored procedure call on the connection, reporting its OUT parameters, result sets and update
     * counts to the statement context.
     */
    protected void executeProcedure(TranslatedProcedure procedure, Connection connection, StatementContext context)
            throws Exception {
        new GenericProcedureAction(procedure, this, rowReaderFactory).execute(connection, context);
    }

    /**
     * Runs a translated batch on the connection, reporting the update counts and generated keys to the statement
     * context.
     */
    protected void executeBatch(TranslatedBatch batch, Connection connection, StatementContext context)
            throws Exception {
        new GenericBatchAction(batch, this, rowReaderFactory, runsAsBatch(batch)).execute(connection, context);
    }

    /**
     * Returns whether a batch should run as a JDBC batch. Optimistic locking is not supported in batches due to JDBC
     * driver limitations, as the per-row update counts are needed.
     */
    protected boolean runsAsBatch(TranslatedBatch batch) {
        return !batch.query().usingOptimisticLocking() && supportsBatchUpdates();
    }

    @Override
    public SelectTranslator getSelectTranslator(ResolvedSelect select, CompiledMapping mapping) {
        return new DefaultSelectTranslator();
    }

    @Override
    public ProcedureTranslator getProcedureTranslator(ResolvedProcedure procedure) {
        return new DefaultProcedureTranslator();
    }

    @Override
    public SQLTreeProcessor getSqlTreeProcessor() {
        return node -> node;
    }

    @Override
    public IdentifierQuotes getIdentifierQuotes() {
        return identifierQuotes;
    }

    @Override
    public DDLGenerator getDDLGenerator() {
        // The generator is lightweight, and the DDL is rarely needed, so it is not cached.
        return new GenericDDLGenerator(getIdentifierQuotes());
    }

    @Override
    public IntrospectionHints getIntrospectionHints() {
        return new GenericIntrospectionHints();
    }

    @Override
    public ExtendedTypes getExtendedTypes() {
        return extendedTypes;
    }

    @Override
    public int preferredBindingType(int jdbcType) {
        return jdbcType;
    }

    @Override
    public void bindParameter(PreparedStatement statement, PSParameter<?> parameter) throws Exception {
        bind(statement, parameter.value(), parameter.psPosition(), parameter.psType(), parameter.psScale(),
                parameter.binder());
    }

    @Override
    public void bindParameter(CallableStatement statement, CSParameter<?> parameter) throws Exception {
        bind(statement, parameter.value(), parameter.psPosition(), parameter.psType(), parameter.psScale(),
                parameter.binder());
    }

    /**
     * Binds a raw value to a statement parameter. This is the single extension point shared by both
     * {@code bindParameter} overloads; databases that need specific handling (e.g. of NULLs) should override this
     * method rather than the public overloads.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    protected void bind(PreparedStatement statement, Object value, int psPosition, int psType, int psScale,
                        ExtendedType binder) throws Exception {
        if (value == null) {
            statement.setNull(psPosition, psType);
        } else {
            binder.setJdbcObject(statement, value, psPosition, psType, psScale);
        }
    }

    @Override
    public boolean supportsGeneratedKeys() {
        return supportsGeneratedKeys;
    }

    @Override
    public boolean supportsGeneratedKeysForBatchInserts() {
        return supportsGeneratedKeys();
    }

    /**
     * Returns true if the database supports batch updates.
     */
    protected boolean supportsBatchUpdates() {
        return supportsBatchUpdates;
    }

    protected void setSupportsGeneratedKeys(boolean flag) {
        this.supportsGeneratedKeys = flag;
    }

    protected void setSupportsBatchUpdates(boolean flag) {
        this.supportsBatchUpdates = flag;
    }

    /**
     * Returns a new primary key generator of the default type of this database, that the database uses unless it
     * is created with a custom generator. Called once, when the database is created.
     */
    protected PkGenerator createPkGenerator() {
        return new JdbcPkGenerator();
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this).append("name", getName()).append("dialect", getDialect()).toString();
    }

    // a read-through DataSource that ensures returning the same connection within transaction.
    static class TransactionDataSource implements DataSource {

        static final String CONNECTION_RESOURCE_PREFIX = "DataNode.Connection.";

        private final String name;
        private final DataSource dataSource;

        TransactionDataSource(String name, DataSource dataSource) {
            this.name = name;
            this.dataSource = dataSource;
        }

        @Override
        public Connection getConnection() throws SQLException {
            Transaction t = BaseTransaction.getThreadTransaction();
            return (t != null)
                    ? t.getOrCreateConnection(CONNECTION_RESOURCE_PREFIX + name, dataSource)
                    : dataSource.getConnection();
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            Transaction t = BaseTransaction.getThreadTransaction();
            return (t != null)
                    ? t.getOrCreateConnection(CONNECTION_RESOURCE_PREFIX + name, dataSource)
                    : dataSource.getConnection(username, password);
        }

        @Override
        public int getLoginTimeout() throws SQLException {
            return dataSource.getLoginTimeout();
        }

        @Override
        public PrintWriter getLogWriter() throws SQLException {
            return dataSource.getLogWriter();
        }

        @Override
        public void setLoginTimeout(int seconds) throws SQLException {
            dataSource.setLoginTimeout(seconds);
        }

        @Override
        public void setLogWriter(PrintWriter out) throws SQLException {
            dataSource.setLogWriter(out);
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return iface.isAssignableFrom(dataSource.getClass());
        }

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            try {
                return iface.cast(dataSource);
            } catch (ClassCastException e) {
                throw new SQLException("Not a DataSource: " + e.getMessage());
            }
        }

        @Override
        public Logger getParentLogger() {
            throw new UnsupportedOperationException();
        }
    }
}
