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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.PreparedStatement;
import java.sql.SQLException;

import org.apache.cayenne.unit.jdbc.TestConnection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class PoolAwareConnectionTest {

	private TestConnection connection;
	private PoolAwareConnection paConnection;

	@BeforeEach
	public void before() {
		connection = new TestConnection();
		paConnection = new PoolAwareConnection(new StubPoolingDataSource(), connection, null);
	}

	@Test
	public void prepareStatement() throws SQLException {
		PreparedStatement st = paConnection.prepareStatement("SELECT 1");
		assertSame(connection.getPreparedStatements().get(0), st);
	}

	@Test
	public void prepareStatement_Fails_InTransaction() throws SQLException {
		paConnection.setAutoCommit(false);
		paConnection.prepareStatement("DELETE FROM T1").executeUpdate();

		SQLException original = new SQLException("E1");
		connection.failPrepareStatement(original);
		SQLException thrown = assertThrows(SQLException.class, () -> paConnection.prepareStatement("DELETE FROM"));
		assertSame(original, thrown);
		assertFalse(connection.isClosed());

		// must reach the connection that has the uncommitted changes
		paConnection.rollback();
		assertEquals(1, connection.getNumberRollbacks());
	}

	@Test
	public void setAutoCommit_NotSupported() {
		SQLException original = new SQLException("E1", "0A000");
		connection.failSetAutoCommit(original);

		SQLException thrown = assertThrows(SQLException.class, () -> paConnection.setAutoCommit(false));
		assertSame(original, thrown);

		// CayenneTransaction ignores this error (CAY-179), so the connection must stay usable
		assertFalse(connection.isClosed());
	}

}
