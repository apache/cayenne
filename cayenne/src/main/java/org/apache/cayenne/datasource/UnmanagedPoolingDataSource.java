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

import org.apache.cayenne.CayenneRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * A non-blocking {@link DataSource} with a pool of connections.
 *
 * @since 4.0
 */
public class UnmanagedPoolingDataSource implements DataSource, AutoCloseable {

    // An old hack that fixes Sybase problems with autocommit. Used idea from
    // Jonas org.objectweb.jonas.jdbc_xa.ConnectionImpl
    // (http://www.objectweb.org/jonas/).
    //
    // If problem is not the one that can be fixed by this patch, original
    // exception is rethrown. If exception occurs when fixing the problem, new
    // exception is thrown.
    //
    static void sybaseAutoCommitPatch(Connection c, SQLException e, boolean autoCommit) throws SQLException {

        String s = e.getMessage().toLowerCase();
        if (s.contains("set chained command not allowed")) {

            // TODO: doing 'commit' here is extremely dangerous... we need to
            // get a hold of Sybase instance and verify whether this issue is
            // still there, and fix it differently (and perhaps generically) by
            // calling 'rollback' on connections (can we do it when getting
            // connection from the pool? returning it to the pool?)

            c.commit();
            c.setAutoCommit(autoCommit); // Shouldn't fail now.
        } else {
            throw e;
        }
    }

    /**
     * An exception indicating that a connection request waiting in the queue
     * timed out and was unable to obtain a connection.
     */
    public static class ConnectionUnavailableException extends SQLException {
        public ConnectionUnavailableException(String message) {
            super(message);
        }
    }

    /**
     * Defines a maximum time in milliseconds that a connection request could
     * wait in the connection queue. After this period expires, an exception
     * will be thrown in the calling method.
     */
    public static final int MAX_QUEUE_WAIT_DEFAULT = 20000;

    private static final Logger LOGGER = LoggerFactory.getLogger(UnmanagedPoolingDataSource.class);

    private final DataSource nonPoolingDataSource;
    private final long maxQueueWaitTime;

    private final Semaphore poolCap;
    private final BlockingQueue<PoolAwareConnection> available;

    private final int maxIdleConnections;
    private final int minConnections;
    private final int maxConnections;
    private final boolean validateConnections;
    private final String validationQuery;

    private final Map<PoolAwareConnection, Object> pool;

    static int maxIdleConnections(int min, int max) {
        return min == max ? min : min + (int) Math.ceil((max - min) / 2d);
    }

    /**
     * @param validateConnections whether to check connection health before handing a connection to the caller
     * @param validationQuery     a SQL query to check connection health. If null, the connections are checked with
     *                            {@link Connection#isValid(int)}.
     */
    UnmanagedPoolingDataSource(
            DataSource nonPoolingDataSource,
            int minConnections,
            int maxConnections,
            long maxQueueWaitTime,
            boolean validateConnections,
            String validationQuery) {

        // sanity check
        if (minConnections < 0) {
            throw new IllegalArgumentException("Negative min connections: " + minConnections);
        }

        if (maxConnections < 0) {
            throw new IllegalArgumentException("Negative max connections: " + maxConnections);
        }

        if (minConnections > maxConnections) {
            throw new IllegalArgumentException("Min connections (" + minConnections
                    + ") is greater than max connections (" + maxConnections + ")");
        }

        this.nonPoolingDataSource = nonPoolingDataSource;
        this.maxQueueWaitTime = maxQueueWaitTime;
        this.validateConnections = validateConnections;
        this.validationQuery = validationQuery;
        this.minConnections = minConnections;
        this.maxConnections = maxConnections;
        this.pool = new ConcurrentHashMap<>((int) (maxConnections / 0.75));
        this.available = new ArrayBlockingQueue<>(maxConnections);
        this.poolCap = new Semaphore(maxConnections);
        this.maxIdleConnections = maxIdleConnections(minConnections, maxConnections);

        // grow pool to min connections
        try {
            for (int i = 0; i < minConnections; i++) {
                PoolAwareConnection c = createUnchecked();
                reclaim(c);
            }
        } catch (BadValidationQueryException e) {
            throw new CayenneRuntimeException("Bad validation query: " + validationQuery, e);
        } catch (SQLException e) {
            LOGGER.info("Error creating new connection when starting connection pool, ignoring", e);
        }
    }

    int poolSize() {
        return pool.size();
    }

    int availableSize() {
        return available.size();
    }

    int canExpandSize() {
        return poolCap.availablePermits();
    }

    @Override
    public void close() {

        // expecting surrounding environment to block new requests for
        // connections before calling this method. Still previously unchecked
        // connections may be returned. I.e. "pool" will not grow during
        // shutdown, which is the only thing that we need

        for (PoolAwareConnection c : pool.keySet()) {
            retire(c);
        }

        available.clear();
        pool.clear();
    }

    void managePool() {

        // do not grow or shrink abruptly ... open or close 1 connection on
        // each call

        if (available.size() < minConnections) {

            try {
                PoolAwareConnection c = createUnchecked();
                if (c != null) {
                    reclaim(c);
                }
            } catch (SQLException e) {
                LOGGER.info("Error creating new connection when managing connection pool, ignoring", e);
            }

        } else if (available.size() > maxIdleConnections) {

            PoolAwareConnection c = uncheckNonBlocking(false);
            if (c != null) {
                retire(c);
            }
        }

    }

    /**
     * Closes the connection and removes it from the pool. The connection must be an unchecked connection. Does nothing
     * if the connection was already retired.
     */
    void retire(PoolAwareConnection connection) {

        if (pool.remove(connection) == null) {
            return;
        }

        poolCap.release();

        Connection physical = connection.getConnection();

        // without a timeout, "rollback" and "close" may hang for a long time if the DB server is unreachable
        try {
            physical.setNetworkTimeout(Runnable::run, 15_000);
        } catch (SQLException | AbstractMethodError e) {
            // the method is optional, and is missing in the pre-JDBC 4.1 drivers, such as jTDS
            LOGGER.debug("Error setting network timeout on a connection being closed, ignoring", e);
        }

        // PostgreSQL and MySQL roll back an active transaction when its connection is closed, but this is not the case
        // for all DBs: Oracle would commit it, and Derby would refuse to close the connection
        try {
            connection.rollbackUnfinished();
        } catch (SQLException e) {
            LOGGER.debug("Error rolling back a connection being closed, ignoring", e);
        }

        try {
            physical.close();
        } catch (SQLException e) {
            LOGGER.info("Error closing connection, aborting it", e);

            try {
                physical.abort(Runnable::run);
            } catch (SQLException | AbstractMethodError abortEx) {
                LOGGER.info("Error aborting connection, ignoring", abortEx);
            }
        }
    }

    /**
     * Returns connection back to the pool, rolling back an unfinished transaction, or retires it if it can't be reused.
     * The connection must be an unchecked connection. Does nothing if the connection was already retired.
     */
    void reclaim(PoolAwareConnection connection) {

        if (!pool.containsKey(connection)) {
            return;
        }

        try {
            // the drivers close their connections after fatal errors
            if (connection.getConnection().isClosed()) {
                retire(connection);
                return;
            }

            // an unfinished transaction would otherwise be committed when auto-commit is turned on for the next caller
            connection.rollbackUnfinished();
        } catch (SQLException e) {
            LOGGER.debug("Error preparing a connection for reuse, discarding it", e);
            retire(connection);
            return;
        }

        // the queue may overflow potentially and we won't be able to add the
        // object
        if (!available.offer(connection)) {
            retire(connection);
        }
    }

    PoolAwareConnection uncheckNonBlocking(boolean validate) {
        PoolAwareConnection c = available.poll();
        return validate ? validateUnchecked(c) : c;
    }

    private PoolAwareConnection uncheckBlocking() {
        PoolAwareConnection c;
        try {
            c = available.poll(maxQueueWaitTime, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            return null;
        }

        return validateUnchecked(c);
    }

    PoolAwareConnection validateUnchecked(PoolAwareConnection c) {

        if (c == null || ((!validateConnections || c.validate()) && tryReset(c))) {
            return c;
        }

        // this will recursively validate all connections that exist in the pool
        // until a valid one is found or a pool is exhausted
        retire(c);
        return validateUnchecked(available.poll());
    }

    PoolAwareConnection createUnchecked() throws SQLException {

        if (!poolCap.tryAcquire()) {
            return null;
        }

        PoolAwareConnection c;
        try {
            c = createWrapped();
        } catch (SQLException e) {
            poolCap.release();
            throw e;
        }

        pool.put(c, 1);

        // there's no need to check the health of a fresh connection, but if there's a validation query, let's still run
        // it. This will provide consistent behavior between cached and uncached connections in respect to invalid
        // validation queries
        if (validateConnections && validationQuery != null && !c.validate()) {
            throw new BadValidationQueryException(
                    "Can't validate a fresh connection. Likely validation query is wrong: " + validationQuery);
        }

        try {
            resetState(c);
        } catch (SQLException e) {
            retire(c);
            throw e;
        }

        return c;
    }

    PoolAwareConnection createWrapped() throws SQLException {
        return new PoolAwareConnection(this, createUnwrapped(), validationQuery);
    }

    /**
     * Creates a new connection.
     */
    Connection createUnwrapped() throws SQLException {
        return nonPoolingDataSource.getConnection();
    }

    private boolean tryReset(PoolAwareConnection c) {
        try {
            resetState(c);
            return true;
        } catch (SQLException e) {
            LOGGER.debug("Error resetting a pooled connection, discarding it", e);
            return false;
        }
    }

    /**
     * Updates connection state to a default state.
     */
    Connection resetState(Connection c) throws SQLException {

        // TODO: tx isolation level?

        if (!c.getAutoCommit()) {

            try {
                c.setAutoCommit(true);
            } catch (SQLException e) {
                UnmanagedPoolingDataSource.sybaseAutoCommitPatch(c, e, true);
            }
        }

        c.clearWarnings();
        return c;
    }

    @Override
    public Connection getConnection() throws SQLException {

        // strategy for getting a connection -
        // 1. quick peek for available connections
        // 2. create new one
        // 3. wait for a user to return connection

        PoolAwareConnection c;

        c = uncheckNonBlocking(true);
        if (c != null) {
            return c;
        }

        c = createUnchecked();
        if (c != null) {
            return c;
        }

        c = uncheckBlocking();
        if (c != null) {
            return c;
        }

        // the connections in use may have been discarded while we were waiting, leaving the room for a new one
        c = createUnchecked();
        if (c != null) {
            return c;
        }

        int poolSize = poolSize();
        int canGrow = poolCap.availablePermits();

        throw new ConnectionUnavailableException("Can't obtain connection. Request to pool timed out. Total pool size: "
                + poolSize + ", can expand by: " + canGrow);
    }

    @Override
    public Connection getConnection(String userName, String password) throws SQLException {
        throw new UnsupportedOperationException(
                "Connections for a specific user are not supported by the pooled DataSource");
    }

    @Override
    public int getLoginTimeout() throws java.sql.SQLException {
        return nonPoolingDataSource.getLoginTimeout();
    }

    @Override
    public void setLoginTimeout(int seconds) throws java.sql.SQLException {
        nonPoolingDataSource.setLoginTimeout(seconds);
    }

    @Override
    public PrintWriter getLogWriter() throws java.sql.SQLException {
        return nonPoolingDataSource.getLogWriter();
    }

    @Override
    public void setLogWriter(PrintWriter out) throws java.sql.SQLException {
        nonPoolingDataSource.setLogWriter(out);
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) throws SQLException {
        return UnmanagedPoolingDataSource.class.equals(iface) || nonPoolingDataSource.isWrapperFor(iface);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        return UnmanagedPoolingDataSource.class.equals(iface) ? (T) this : nonPoolingDataSource.unwrap(iface);
    }

    @Override
    public java.util.logging.Logger getParentLogger() throws SQLFeatureNotSupportedException {
        return nonPoolingDataSource.getParentLogger();
    }

    int getMaxConnections() {
        return maxConnections;
    }
}
