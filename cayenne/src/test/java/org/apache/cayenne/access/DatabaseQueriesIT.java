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

package org.apache.cayenne.access;

import org.apache.cayenne.db.Database;
import org.apache.cayenne.DataRow;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.query.Query;
import org.apache.cayenne.query.CapsStrategy;
import org.apache.cayenne.query.SQLQuery;
import org.apache.cayenne.test.jdbc.TableHelper;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class DatabaseQueriesIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT);

    protected Database database;

    protected TableHelper tArtist;

    
    @BeforeEach
    public void setUp() throws Exception {
        database = env.database();
        tArtist = env.table("ARTIST", "ARTIST_ID", "ARTIST_NAME");
    }

    protected void createFourArtists() throws Exception {
        tArtist.insert(11, "artist2");
        tArtist.insert(101, "artist3");
        tArtist.insert(201, "artist4");
        tArtist.insert(3001, "artist5");
    }

    @Test
    public void createPkSupportForMapEntities() throws Exception {

        CompiledTable artistTable = env.mapping().schema().table("ARTIST");
        assertNotNull(database.getPkGenerator().generatePk(
                database,
                artistTable.primaryKey().iterator().next()));

        CompiledTable exhibitTable = env.mapping().schema().table("EXHIBIT");
        assertNotNull(database.getPkGenerator().generatePk(
                database,
                exhibitTable.primaryKey().iterator().next()));

    }

    @Test
    public void perfomQueriesSQLTemplate() throws Exception {
        String template = """
                INSERT INTO ARTIST (ARTIST_ID, ARTIST_NAME, DATE_OF_BIRTH)
                VALUES (#bind($id), #bind($name), #bind($dob 'DATE'))""";
        SQLQuery<DataRow> query = SQLQuery.of(template);

        Map<String, Object> bindings = new HashMap<>();
        bindings.put("id", 1L);
        bindings.put("name", "a1");
        bindings.put("dob", new Date(System.currentTimeMillis()));
        query.params(bindings);

        StatementContext statementContext = StatementContexts.run(database, env.mapping(), query);
        assertNotNull(StatementContexts.counts(statementContext));
        assertEquals(1, StatementContexts.counts(statementContext)[0]);

        // check the data

        assertEquals(1, tArtist.getRowCount());
        assertEquals(1L, tArtist.getLong("ARTIST_ID"));
        assertEquals("a1", tArtist.getString("ARTIST_NAME").trim());
    }

    @Test
    public void perfomQueriesSelectingSQLTemplate1() throws Exception {
        createFourArtists();

        String template = "SELECT #result('ARTIST_ID' 'int') FROM ARTIST ORDER BY ARTIST_ID";
        SQLQuery<DataRow> query = SQLQuery.of(template);

        StatementContext statementContext = StatementContexts.run(database, env.mapping(), query);

        List<DataRow> data = StatementContexts.rows(statementContext);
        assertEquals(4, data.size());
        DataRow row = data.get(2);
        assertEquals(1, row.size());
        assertEquals(201, row.get("ARTIST_ID"));
    }

    @Test
    public void perfomQueriesSelectingSQLTemplate2() throws Exception {
        createFourArtists();

        String template = "SELECT * FROM ARTIST ORDER BY ARTIST_ID";
        SQLQuery<DataRow> query = SQLQuery.of(template)
                .columnNameCaps(CapsStrategy.UPPER);

        StatementContext statementContext = StatementContexts.run(database, env.mapping(), query);

        List<DataRow> data = StatementContexts.rows(statementContext);
        assertEquals(4, data.size());
        DataRow row = data.get(2);
        assertEquals(3, row.size());

        Number id = (Number) row.get("ARTIST_ID");
        assertNotNull(id);
        assertEquals(201, id.intValue());
    }

    @Test
    public void perfomQueriesSelectingSQLTemplateAlias() throws Exception {
        createFourArtists();

        String template = "SELECT #result('ARTIST_ID' 'int' 'A') FROM ARTIST ORDER BY ARTIST_ID";
        Query<?> query = SQLQuery.of(template);

        StatementContext statementContext = StatementContexts.run(database, env.mapping(), query);

        List<DataRow> data = StatementContexts.rows(statementContext);
        assertEquals(4, data.size());
        DataRow row = data.get(2);
        assertEquals(1, row.size());
        assertEquals(201, row.get("A"));
    }

    @Test
    public void runMultiLineSQLTemplateUNIX() throws Exception {
        String templateString = "INSERT INTO ARTIST (ARTIST_ID, ARTIST_NAME)"
                + "\n"
                + "VALUES (1, 'A')";
        Query<?> template = SQLQuery.of(templateString);
        StatementContexts.run(database, env.mapping(), template);
    }

    @Test
    public void runMultiLineSQLTemplateWindows() throws Exception {
        String templateString = "INSERT INTO ARTIST (ARTIST_ID, ARTIST_NAME)"
                + "\r\n"
                + "VALUES (1, 'A')";
        Query<?> template = SQLQuery.of(templateString);
        StatementContexts.run(database, env.mapping(), template);
    }

    @Test
    public void runMultiLineSQLTemplateMac() throws Exception {
        String templateString = "INSERT INTO ARTIST (ARTIST_ID, ARTIST_NAME)"
                + "\r"
                + "VALUES (1, 'A')";
        Query<?> template = SQLQuery.of(templateString);
        StatementContexts.run(database, env.mapping(), template);
    }
}
