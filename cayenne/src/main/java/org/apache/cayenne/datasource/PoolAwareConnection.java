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
package org.apache.cayenne.datasource;

import java.sql.Array;
import java.sql.Blob;
import java.sql.CallableStatement;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.NClob;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLClientInfoException;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.SQLXML;
import java.sql.Savepoint;
import java.sql.Statement;
import java.sql.Struct;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Executor;

/**
 * A Connection wrapper that interacts with the UnmanagedPoolingDataSource, allowing to recycle connections.
 * <p>The physical connection is never replaced. If it turns out to be dead while still in the pool, the pool discards
 * it and picks another one, without the caller noticing. After it is handed out to the caller, the errors are passed to
 * the caller as is, as there may be a transaction in progress that can't be continued over another connection. The pool
 * decides whether the connection is good for reuse when the caller closes it.
 *
 * @since 4.0
 */
public class PoolAwareConnection implements Connection {

    private final UnmanagedPoolingDataSource parent;
    private final Connection connection;
    private final String validationQuery;

    // True if there may be changes that are neither committed nor rolled back. Statements are not tracked past their
    // creation, so the changes made by a statement created before the last commit are not noticed
    private boolean inTransaction;

    public PoolAwareConnection(UnmanagedPoolingDataSource parent, Connection connection, String validationQuery) {
        this.parent = parent;
        this.connection = connection;
        this.validationQuery = validationQuery;
    }

    Connection getConnection() {
        return connection;
    }

    boolean validate() {
        return validationQuery != null ? validateWithQuery() : validateWithDriver();
    }

    private boolean validateWithQuery() {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(validationQuery)) {

            return rs.next();
        } catch (SQLException e) {
            return false;
        }
    }

    private boolean validateWithDriver() {
        try {
            // the timeout is in seconds. Without it, the call may hang for a long time if the DB server is unreachable
            return connection.isValid(5);
        } catch (SQLException e) {
            return false;
        } catch (AbstractMethodError e) {
            // the method is missing in the pre-JDBC 4.0 drivers, such as jTDS, so there's no way to tell
            return true;
        }
    }

    /**
     * Rolls back the transaction that the caller left unfinished. Does not go to the DB if there is none.
     */
    void rollbackUnfinished() throws SQLException {
        if (inTransaction && !connection.getAutoCommit()) {
            connection.rollback();
        }

        inTransaction = false;
    }

    @Override
    public void clearWarnings() throws SQLException {
        connection.clearWarnings();
    }

    @Override
    public void close() throws SQLException {
        parent.reclaim(this);
    }

    @Override
    public void commit() throws SQLException {
        connection.commit();
        inTransaction = false;
    }

    @Override
    public Statement createStatement() throws SQLException {
        inTransaction = true;
        return connection.createStatement();
    }

    @Override
    public Statement createStatement(int resultSetType, int resultSetConcurrency) throws SQLException {
        inTransaction = true;
        return connection.createStatement(resultSetType, resultSetConcurrency);
    }

    @Override
    public boolean getAutoCommit() throws SQLException {
        return connection.getAutoCommit();
    }

    @Override
    public String getCatalog() throws SQLException {
        return connection.getCatalog();
    }

    @Override
    public DatabaseMetaData getMetaData() throws SQLException {
        inTransaction = true;
        return connection.getMetaData();
    }

    @Override
    public int getTransactionIsolation() throws SQLException {
        return connection.getTransactionIsolation();
    }

    @Override
    public SQLWarning getWarnings() throws SQLException {
        return connection.getWarnings();
    }

    @Override
    public boolean isClosed() throws SQLException {
        return connection.isClosed();
    }

    @Override
    public boolean isReadOnly() throws SQLException {
        return connection.isReadOnly();
    }

    @Override
    public String nativeSQL(String sql) throws SQLException {
        return connection.nativeSQL(sql);
    }

    @Override
    public CallableStatement prepareCall(String sql) throws SQLException {
        inTransaction = true;
        return connection.prepareCall(sql);
    }

    @Override
    public CallableStatement prepareCall(String sql, int resultSetType, int resultSetConcurrency) throws SQLException {
        inTransaction = true;
        return connection.prepareCall(sql, resultSetType, resultSetConcurrency);
    }

    @Override
    public PreparedStatement prepareStatement(String sql) throws SQLException {
        inTransaction = true;
        return connection.prepareStatement(sql);
    }

    @Override
    public PreparedStatement prepareStatement(String sql, int resultSetType, int resultSetConcurrency)
            throws SQLException {
        inTransaction = true;
        return connection.prepareStatement(sql, resultSetType, resultSetConcurrency);
    }

    @Override
    public void rollback() throws SQLException {
        connection.rollback();
        inTransaction = false;
    }

    @Override
    public void setAutoCommit(boolean autoCommit) throws SQLException {
        try {
            connection.setAutoCommit(autoCommit);
        } catch (SQLException sqlEx) {

            try {
                UnmanagedPoolingDataSource.sybaseAutoCommitPatch(connection, sqlEx, autoCommit);
            } catch (SQLException patchEx) {
                throw sqlEx;
            }
        }
    }

    @Override
    public void setCatalog(String catalog) throws SQLException {
        connection.setCatalog(catalog);
    }

    @Override
    public void setReadOnly(boolean readOnly) throws SQLException {
        connection.setReadOnly(readOnly);
    }

    @Override
    public void setTransactionIsolation(int level) throws SQLException {
        connection.setTransactionIsolation(level);
    }

    @Override
    public Map<String, Class<?>> getTypeMap() throws SQLException {
        return connection.getTypeMap();
    }

    @Override
    public void setTypeMap(Map<String, Class<?>> map) throws SQLException {
        connection.setTypeMap(map);
    }

    @Override
    public void setHoldability(int holdability) {
        throw new java.lang.UnsupportedOperationException("Method setHoldability() not yet implemented.");
    }

    @Override
    public int getHoldability() {
        throw new java.lang.UnsupportedOperationException("Method getHoldability() not yet implemented.");
    }

    @Override
    public Savepoint setSavepoint() {
        throw new java.lang.UnsupportedOperationException("Method setSavepoint() not yet implemented.");
    }

    @Override
    public Savepoint setSavepoint(String name) {
        throw new java.lang.UnsupportedOperationException("Method setSavepoint() not yet implemented.");
    }

    @Override
    public void rollback(Savepoint savepoint) throws SQLException {
        throw new java.lang.UnsupportedOperationException("Method rollback() not yet implemented.");
    }

    @Override
    public void releaseSavepoint(Savepoint savepoint) {
        throw new java.lang.UnsupportedOperationException("Method releaseSavepoint() not yet implemented.");
    }

    @Override
    public Statement createStatement(int resultSetType, int resultSetConcurrency, int resultSetHoldability)
            throws SQLException {
        throw new java.lang.UnsupportedOperationException("Method createStatement() not yet implemented.");
    }

    @Override
    public PreparedStatement prepareStatement(String sql, int resultSetType, int resultSetConcurrency,
                                              int resultSetHoldability) throws SQLException {
        throw new java.lang.UnsupportedOperationException("Method prepareStatement() not yet implemented.");
    }

    @Override
    public CallableStatement prepareCall(String sql, int resultSetType, int resultSetConcurrency,
                                         int resultSetHoldability) throws SQLException {
        inTransaction = true;
        return connection.prepareCall(sql, resultSetType, resultSetConcurrency, resultSetHoldability);
    }

    @Override
    public PreparedStatement prepareStatement(String sql, int autoGeneratedKeys) throws SQLException {
        inTransaction = true;
        return connection.prepareStatement(sql, autoGeneratedKeys);
    }

    @Override
    public PreparedStatement prepareStatement(String sql, int[] columnIndexes) throws SQLException {
        inTransaction = true;
        return connection.prepareStatement(sql, columnIndexes);
    }

    @Override
    public PreparedStatement prepareStatement(String sql, String[] columnNames) throws SQLException {
        inTransaction = true;
        return connection.prepareStatement(sql, columnNames);
    }

    @Override
    public Array createArrayOf(String typeName, Object[] elements) throws SQLException {
        return connection.createArrayOf(typeName, elements);
    }

    @Override
    public Blob createBlob() throws SQLException {
        return connection.createBlob();
    }

    @Override
    public Clob createClob() throws SQLException {
        return connection.createClob();
    }

    @Override
    public Struct createStruct(String typeName, Object[] attributes) throws SQLException {
        return connection.createStruct(typeName, attributes);
    }

    @Override
    public Properties getClientInfo() throws SQLException {
        return connection.getClientInfo();
    }

    @Override
    public String getClientInfo(String name) throws SQLException {
        return connection.getClientInfo(name);
    }

    @Override
    public boolean isValid(int timeout) throws SQLException {
        return connection.isValid(timeout);
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) throws SQLException {
        return PoolAwareConnection.class.equals(iface) || connection.isWrapperFor(iface);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        return PoolAwareConnection.class.equals(iface) ? (T) this : connection.unwrap(iface);
    }

    @Override
    public NClob createNClob() throws SQLException {
        return connection.createNClob();
    }

    @Override
    public SQLXML createSQLXML() throws SQLException {
        return connection.createSQLXML();
    }

    @Override
    public void setClientInfo(Properties properties) throws SQLClientInfoException {
        connection.setClientInfo(properties);
    }

    @Override
    public void setClientInfo(String name, String value) throws SQLClientInfoException {
        connection.setClientInfo(name, value);
    }

    @Override
    public void setSchema(String schema) throws SQLException {
        connection.setSchema(schema);
    }

    @Override
    public String getSchema() throws SQLException {
        return connection.getSchema();
    }

    @Override
    public void abort(Executor executor) throws SQLException {
        connection.abort(executor);
    }

    @Override
    public void setNetworkTimeout(Executor executor, int milliseconds) throws SQLException {
        connection.setNetworkTimeout(executor, milliseconds);
    }

    @Override
    public int getNetworkTimeout() throws SQLException {
        return connection.getNetworkTimeout();
    }

}
