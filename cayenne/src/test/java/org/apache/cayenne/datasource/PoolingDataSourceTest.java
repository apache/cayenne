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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.apache.cayenne.unit.jdbc.TestConnection;
import org.apache.cayenne.unit.jdbc.TestDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class PoolingDataSourceTest {

	private DataSource nonPooling;
	private PoolingDataSourceParameters params;

	@BeforeEach
	public void before() throws SQLException {
		// opens a new connection on every call
		nonPooling = new TestDataSource() {
			@Override
			public Connection getConnection() {
				return new TestConnection();
			}
		};
		params = new PoolingDataSourceParameters();
	}

	@Test
	public void managePool_High() throws SQLException {

		int max = 5;

		params.setMinConnections(1);
		params.setMaxConnections(max);
		UnmanagedPoolingDataSource ds = new UnmanagedPoolingDataSource(nonPooling, params);

		// opening and closing 'max' connections should fill the pool to the
		// top...
		Connection[] open = new Connection[max];
		for (int i = 0; i < max; i++) {
			open[i] = ds.getConnection();
		}

		for (Connection c : open) {
			c.close();
		}

		// now we can start calling 'managePool', and it would close connections
		// one at a time until we reach a threshold on idle
		assertEquals(max, ds.poolSize());
		ds.managePool();
		assertEquals(max - 1, ds.poolSize());
		ds.managePool();
		assertEquals(max - 2, ds.poolSize());

		// pool equilibrium was reached. subsequent calls should not open or
		// close connections
		ds.managePool();
		assertEquals(max - 2, ds.poolSize());
		ds.managePool();
		assertEquals(max - 2, ds.poolSize());
	}

	@Test
	public void managePool_Low() throws SQLException {

		int min = 2;

		params.setMinConnections(min);
		params.setMaxConnections(min + 5);
		UnmanagedPoolingDataSource ds = new UnmanagedPoolingDataSource(nonPooling, params);

		// we start with a min number of connections
		assertEquals(min, ds.poolSize());

		// now lets evict a bunch of connections before we can start growing the
		// pool again
		for (int i = 0; i < min; i++) {
			ds.retire(ds.uncheckNonBlocking(false));
		}

		// now we can start calling 'managePool', and it would open connections
		// one at a time
		assertEquals(0, ds.poolSize());
		ds.managePool();
		assertEquals(1, ds.poolSize());
		ds.managePool();
		assertEquals(2, ds.poolSize());

		// pool equilibrium was reached. subsequent calls should not open or
		// close connections
		ds.managePool();
		assertEquals(2, ds.poolSize());
		ds.managePool();
		assertEquals(2, ds.poolSize());
	}

	@Test
	public void managePool_Empty() throws SQLException {

		int max = 5;

		params.setMinConnections(1);
		params.setMaxConnections(max);
		UnmanagedPoolingDataSource ds = new UnmanagedPoolingDataSource(nonPooling, params);

		// opening and closing 'max' connections should fill the pool to the
		// top...
		Connection[] open = new Connection[max];
		for (int i = 0; i < max; i++) {
			open[i] = ds.getConnection();
		}

		// all connections are in use, so managePool should do nothing
		assertEquals(max, ds.poolSize());
		ds.managePool();
		assertEquals(max, ds.poolSize());
	}

	@Test
	public void validateUnchecked() {

		final ValidatedConnection[] connections = validConnections(4);

		params.setMinConnections(4);
		params.setMaxConnections(10);

		UnmanagedPoolingDataSource ds = new UnmanagedPoolingDataSource(nonPooling, params) {

			int i;

			@Override
			PoolAwareConnection createWrapped() throws SQLException {
				return connections[i++];
			}
		};

		// now that the pool is created, invalidate a few leading connections
		connections[0].valid = false;
		connections[1].valid = false;

		ValidatedConnection fakeHead = new ValidatedConnection(false);

		assertSame(connections[2], ds.validateUnchecked(fakeHead));
	}

	@Test
	public void getConnection_UpperCap() throws SQLException {
		int max = 5;
		params.setMaxConnections(max);
		params.setMaxQueueWaitTime(1000);
		UnmanagedPoolingDataSource ds = new UnmanagedPoolingDataSource(nonPooling, params);

		Connection[] unchecked = new Connection[max];

		for (int i = 0; i < max; i++) {
			unchecked[i] = ds.getConnection();
		}

		assertThrows(SQLException.class, ds::getConnection);

		// return one connection ... it should become immediately available
		unchecked[0].close();

		Connection c = ds.getConnection();
		assertNotNull(c);
	}

	@Test
	public void rollback_Fails() throws SQLException {
		TestConnection physical = new TestConnection();
		UnmanagedPoolingDataSource ds = poolOf(physical);

		Connection c = ds.getConnection();
		c.setAutoCommit(false);
		c.prepareStatement("DELETE FROM T1").executeUpdate();

		physical.failRollback(new SQLException("E1"));
		assertThrows(SQLException.class, c::rollback);
		assertFalse(physical.isClosed());
		c.close();

		assertTrue(physical.isClosed());
		assertEquals(0, ds.poolSize());
		assertEquals(0, ds.availableSize());
		assertEquals(1, ds.canExpandSize());
	}

	@Test
	public void rollback_Fails_CloseFails() throws SQLException {
		TestConnection physical = new TestConnection();
		UnmanagedPoolingDataSource ds = poolOf(physical);

		Connection c = ds.getConnection();
		c.setAutoCommit(false);
		c.prepareStatement("DELETE FROM T1").executeUpdate();

		physical.failRollback(new SQLException("E1")).failClose(new SQLException("E2"));
		assertThrows(SQLException.class, c::rollback);
		c.close();

		assertEquals("abort", physical.getCalls().getLast());
		assertTrue(physical.isClosed());
		assertEquals(0, ds.availableSize());
		assertEquals(1, ds.canExpandSize());
	}

	@Test
	public void retire_InTransaction() throws SQLException {
		TestConnection physical = new TestConnection();
		UnmanagedPoolingDataSource ds = poolOf(physical);

		PoolAwareConnection c = (PoolAwareConnection) ds.getConnection();
		c.setAutoCommit(false);
		c.prepareStatement("DELETE FROM T1").executeUpdate();
		ds.retire(c);

		// some DBs, e.g. Derby, refuse to close a connection with an active transaction
		assertEquals(List.of("setNetworkTimeout(15000)", "rollback", "close"), physical.getCalls().subList(
				physical.getCalls().size() - 3,
				physical.getCalls().size()));
	}

	@Test
	public void retire_Twice() throws SQLException {
		UnmanagedPoolingDataSource ds = poolOf(new TestConnection());

		PoolAwareConnection c = (PoolAwareConnection) ds.getConnection();
		ds.retire(c);
		ds.retire(c);

		assertEquals(1, ds.canExpandSize());
	}

	@Test
	public void commit_Fails() throws SQLException {
		TestConnection physical = new TestConnection();
		UnmanagedPoolingDataSource ds = poolOf(physical);

		Connection c = ds.getConnection();
		c.setAutoCommit(false);
		c.prepareStatement("DELETE FROM T1").executeUpdate();

		// e.g. a deferred constraint
		physical.failCommit(new SQLException("E1", "23503"));
		assertThrows(SQLException.class, c::commit);
		c.close();

		// the connection itself is fine, so should be reused
		assertFalse(physical.isClosed());
		assertEquals(1, physical.getNumberRollbacks());
		assertSame(c, ds.getConnection());
	}

	@Test
	public void close_AfterCommit() throws SQLException {
		TestConnection physical = new TestConnection();
		UnmanagedPoolingDataSource ds = poolOf(physical);

		Connection c = ds.getConnection();
		c.setAutoCommit(false);
		c.prepareStatement("DELETE FROM T1").executeUpdate();
		c.commit();
		c.close();

		assertEquals(0, physical.getNumberRollbacks());
	}

	@Test
	public void close_InTransaction_AfterCommit() throws SQLException {
		TestConnection physical = new TestConnection();
		UnmanagedPoolingDataSource ds = poolOf(physical);

		Connection c = ds.getConnection();
		c.setAutoCommit(false);
		c.prepareStatement("DELETE FROM T1").executeUpdate();
		c.commit();
		c.prepareStatement("DELETE FROM T2").executeUpdate();
		c.close();

		assertEquals(1, physical.getNumberRollbacks());
	}

	@Test
	public void close_ClosedByDriver() throws SQLException {
		TestConnection physical = new TestConnection();
		UnmanagedPoolingDataSource ds = poolOf(physical);

		Connection c = ds.getConnection();
		physical.close();
		c.close();

		assertEquals(0, ds.poolSize());
		assertEquals(0, ds.availableSize());
		assertEquals(1, ds.canExpandSize());
	}

	@Test
	public void getConnection_ResetFails() throws SQLException {
		TestConnection physical = new TestConnection();
		UnmanagedPoolingDataSource ds = poolOf(physical);

		Connection c1 = ds.getConnection();
		c1.setAutoCommit(false);
		c1.close();

		// went stale while in the pool
		physical.failSetAutoCommit(new SQLException("E1", "08006"));

		Connection c2 = ds.getConnection();
		assertNotSame(c1, c2);
		assertNotNull(c2.prepareStatement("SELECT 1"));
		assertTrue(physical.isClosed());
		assertEquals(1, ds.poolSize());
	}

	@Test
	public void getConnection_DiscardedWhileWaiting() throws Exception {
		params.setMaxQueueWaitTime(500);
		TestConnection physical = new TestConnection();
		UnmanagedPoolingDataSource ds = poolOf(physical);

		Connection c1 = ds.getConnection();

		CompletableFuture<Void> discard = CompletableFuture.runAsync(
				() -> ds.retire((PoolAwareConnection) c1),
				CompletableFuture.delayedExecutor(100, TimeUnit.MILLISECONDS));

		assertNotNull(ds.getConnection());
		discard.get();
		assertEquals(1, ds.poolSize());
	}

	@Test
	public void getConnection_IsValid() throws SQLException {
		LostConnection physical = new LostConnection();
		UnmanagedPoolingDataSource ds = poolOf(physical);

		PoolAwareConnection c = (PoolAwareConnection) ds.getConnection();
		assertNotSame(physical, c.getConnection());
		assertTrue(physical.isClosed());
		assertEquals(1, ds.poolSize());
	}

	@Test
	public void getConnection_IsValid_NotSupported() throws SQLException {
		TestConnection physical = new TestConnection() {
			@Override
			public boolean isValid(int timeout) {
				throw new AbstractMethodError();
			}
		};
		UnmanagedPoolingDataSource ds = poolOf(physical);

		PoolAwareConnection c = (PoolAwareConnection) ds.getConnection();
		assertSame(physical, c.getConnection());
	}

	@Test
	public void getConnection_NoValidation() throws SQLException {
		params.setValidateConnections(false);
		LostConnection physical = new LostConnection();
		UnmanagedPoolingDataSource ds = poolOf(physical);

		PoolAwareConnection c = (PoolAwareConnection) ds.getConnection();
		assertSame(physical, c.getConnection());
	}

	// a pool of a single connection, that is the given one at first, and a new one after it is discarded
	private UnmanagedPoolingDataSource poolOf(TestConnection physical) {
		params.setMinConnections(1);
		params.setMaxConnections(1);

		Queue<Connection> connections = new ArrayDeque<>();
		connections.add(physical);
		connections.add(new TestConnection());

		return new UnmanagedPoolingDataSource(new TestDataSource() {
			@Override
			public Connection getConnection() {
				return connections.remove();
			}
		}, params);
	}

	ValidatedConnection[] validConnections(int size) {
		ValidatedConnection[] connections = new ValidatedConnection[size];
		for (int i = 0; i < size; i++) {
			connections[i] = new ValidatedConnection(true);
		}
		return connections;
	}

	/**
	 * A connection that was lost, but the driver doesn't know about it until asked to check.
	 */
	static class LostConnection extends TestConnection {

		@Override
		public boolean isValid(int timeout) {
			return false;
		}
	}

	/**
	 * A pooled connection with a preset validation result.
	 */
	static class ValidatedConnection extends PoolAwareConnection {

		boolean valid;

		ValidatedConnection(boolean valid) {
			super(null, new TestConnection(), null);
			this.valid = valid;
		}

		@Override
		boolean validate() {
			return valid;
		}
	}

}
