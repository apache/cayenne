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

import org.apache.cayenne.unit.db.MySQLTestDatabase;
import org.apache.cayenne.unit.db.PostgresTestDatabase;
import org.apache.cayenne.unit.db.TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Checks what happens to the pooled connections closed by the DB server. The drivers notice it only when they talk to
 * the server. For both PostgreSQL and MySQL that is when a statement is executed, not when it is prepared.
 */
public class PoolingDataSource_LostConnectionIT extends BasePoolingDataSourceIT {

    @BeforeEach
    public void createArtist() throws SQLException {
        TestDatabase db = env.testDatabase();
        assumeTrue(db instanceof PostgresTestDatabase || db instanceof MySQLTestDatabase);

        env.table("ARTIST", "ARTIST_ID", "ARTIST_NAME").insert(1, "a");
    }

    @Test
    public void lostInTransaction_NotReplaced() throws SQLException {
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            rename(c, "b");
            try (Connection killer = dataSource.getConnection()) {
                killSession(killer, sessionId(c));
            }

            assertThrows(SQLException.class, () -> rename(c, "c"));

            // by now the driver knows that the connection is closed, and fails to prepare a statement
            assertThrows(SQLException.class, () -> rename(c, "d"));
        }

        assertEquals("a", artistName());
        assertPoolRecovers();
    }

    @Test
    public void lostInPool_NoValidation_NothingCommitted() throws SQLException {
        PoolingDataSourceParameters parameters = createParameters();
        parameters.setValidateConnections(false);

        dataSource.close();
        dataSource = new UnmanagedPoolingDataSource(nonPooling, parameters);
        killPooledSessions();

        try (Connection c = dataSource.getConnection()) {

            // CayenneTransaction ignores the errors here. MySQL goes to the server and fails, PostgreSQL doesn't
            try {
                c.setAutoCommit(false);
            } catch (SQLException e) {
                // ignore
            }

            assertThrows(SQLException.class, () -> rename(c, "b"));
        }

        assertEquals("a", artistName());
        assertPoolRecovers();
    }

    @Test
    public void lostInPool_IsValid() throws SQLException {
        killPooledSessions();

        // the caller must not notice anything
        assertAllConnectionsWork();
    }

    @Test
    public void lostInPool_ValidationQuery() throws SQLException {
        PoolingDataSourceParameters parameters = createParameters();
        parameters.setValidationQuery("SELECT 1");

        dataSource.close();
        dataSource = new UnmanagedPoolingDataSource(nonPooling, parameters);
        killPooledSessions();

        // the caller must not notice anything
        assertAllConnectionsWork();
    }

    // A lost connection must be discarded as soon as it is returned to the pool. There can be two of them at most, the
    // connections are taken from the pool in the order they were returned
    private void assertPoolRecovers() throws SQLException {
        for (int i = 0; i < 2; i++) {
            try (Connection c = dataSource.getConnection()) {
                sessionId(c);
            } catch (SQLException e) {
                // expected for the lost connections
            }
        }

        assertAllConnectionsWork();
    }

    private void assertAllConnectionsWork() throws SQLException {
        try (Connection c1 = dataSource.getConnection();
             Connection c2 = dataSource.getConnection();
             Connection c3 = dataSource.getConnection()) {

            sessionId(c1);
            sessionId(c2);
            sessionId(c3);
        }

        assertEquals(3, dataSource.poolSize());
    }

    // Leaves two dead connections at the head of the pool, followed by a good one
    private void killPooledSessions() throws SQLException {
        try (Connection killer = dataSource.getConnection();
             Connection c2 = dataSource.getConnection();
             Connection c1 = dataSource.getConnection()) {

            killSession(killer, sessionId(c1));
            killSession(killer, sessionId(c2));
        }
    }

    private long sessionId(Connection c) throws SQLException {
        String sql = env.testDatabase() instanceof MySQLTestDatabase
                ? "SELECT CONNECTION_ID()"
                : "SELECT pg_backend_pid()";

        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            assertTrue(rs.next());
            return rs.getLong(1);
        }
    }

    private void killSession(Connection killer, long id) throws SQLException {
        try (Statement st = killer.createStatement()) {

            if (env.testDatabase() instanceof PostgresTestDatabase) {
                // waits for the session to end
                st.execute("SELECT pg_terminate_backend(" + id + ", 5000)");
                return;
            }

            st.execute("KILL " + id);

            boolean alive = true;
            for (int i = 0; i < 100 && alive; i++) {
                try (ResultSet rs = st.executeQuery("SELECT ID FROM INFORMATION_SCHEMA.PROCESSLIST WHERE ID = " + id)) {
                    alive = rs.next();
                }
            }

            assertFalse(alive);
        }
    }

    private void rename(Connection c, String name) throws SQLException {
        try (PreparedStatement st = c.prepareStatement("UPDATE ARTIST SET ARTIST_NAME = ? WHERE ARTIST_ID = 1")) {
            st.setString(1, name);
            assertEquals(1, st.executeUpdate());
        }
    }

    // reads the committed value bypassing the tested pool
    private static String artistName() throws SQLException {
        return env.table("ARTIST", "ARTIST_ID", "ARTIST_NAME").getString("ARTIST_NAME").trim();
    }
}
