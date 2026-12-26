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
import org.apache.cayenne.query.SQLExec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks that the pool doesn't lose or commit unfinished transactions. In particular, that an SQL error in the middle
 * of a transaction leaves the transaction on its connection. PostgreSQL and MySQL report such errors when a statement
 * is executed. The embedded DBs (HSQLDB, H2, Derby) do it earlier, when a statement is prepared.
 */
public class PoolingDataSource_TransactionIT extends BasePoolingDataSourceIT {

    private static final String DELETE = "DELETE FROM ARTIST WHERE ARTIST_ID = 1";
    private static final String UPDATE = "UPDATE ARTIST SET ARTIST_NAME = 'b' WHERE ARTIST_ID = 1";
    private static final String BAD_SQL = "DELETE FROM ARTIST WHERE NO_SUCH_COLUMN = 1";

    @BeforeEach
    public void createArtist() throws SQLException {
        env.table("ARTIST", "ARTIST_ID", "ARTIST_NAME").insert(1, "a");
    }

    @Test
    public void rollback_AfterBadSQL() throws SQLException {
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            assertEquals(1, update(c, DELETE));
            assertThrows(SQLException.class, () -> update(c, BAD_SQL));
            c.rollback();
        }

        // would've failed on a lock timeout or a missing row if the rollback had not reached the right connection
        assertEquals(1, updateInNewConnection());
    }

    @Test
    public void rollback_AfterBadSQL_CayenneTransaction() throws SQLException {
        assertThrows(CayenneRuntimeException.class, () -> env.runtime().performInTransaction(() -> {
            SQLExec.query(DELETE).update(env.context());
            return SQLExec.query(BAD_SQL).update(env.context());
        }));

        assertEquals(1, updateInNewConnection());
    }

    @Test
    public void close_InTransaction() throws SQLException {
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            assertEquals(1, update(c, DELETE));
        }

        // go through all connections in the pool, resetting their state
        try (Connection c1 = dataSource.getConnection();
             Connection c2 = dataSource.getConnection();
             Connection c3 = dataSource.getConnection()) {
            assertEquals(1, update(c3, UPDATE));
        }
    }

    @Test
    public void retire_InTransaction() throws SQLException {
        Connection c = dataSource.getConnection();
        c.setAutoCommit(false);
        assertEquals(1, update(c, DELETE));
        dataSource.retire((PoolAwareConnection) c);

        assertEquals(1, updateInNewConnection());
    }

    private int updateInNewConnection() throws SQLException {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            return st.executeUpdate(UPDATE);
        }
    }

    private int update(Connection c, String sql) throws SQLException {
        try (PreparedStatement st = c.prepareStatement(sql)) {
            return st.executeUpdate();
        }
    }
}
