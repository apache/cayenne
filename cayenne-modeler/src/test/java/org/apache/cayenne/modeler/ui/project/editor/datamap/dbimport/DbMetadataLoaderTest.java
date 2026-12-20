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
package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import org.apache.cayenne.db.generic.GenericIntrospectionHints;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbMetadata.MetaCatalog;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.DbMetadata.MetaSchema;
import org.hsqldb.jdbc.JDBCDataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DbMetadataLoaderTest {

    private static JDBCDataSource dataSource;
    private static DbMetadataLoader loader;

    @BeforeAll
    public static void createSchema() throws SQLException {
        dataSource = new JDBCDataSource();
        dataSource.setUrl("jdbc:hsqldb:mem:DbMetadataLoaderTest");
        dataSource.setUser("sa");

        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE SCHEMA S1");
            st.execute("CREATE SCHEMA S_2");
            st.execute("CREATE TABLE S1.B_TABLE (ID INT, NAME VARCHAR(10))");
            st.execute("CREATE TABLE S1.A_TABLE (ID INT, B_ID INT, X INT)");
            st.execute("CREATE VIEW S1.A_VIEW AS SELECT ID FROM S1.A_TABLE");
            st.execute("CREATE TABLE S_2.C_TABLE (ID INT)");
            st.execute("""
                    CREATE PROCEDURE S1.P1() MODIFIES SQL DATA
                    BEGIN ATOMIC
                        DELETE FROM S1.A_TABLE;
                    END""");
        }

        loader = new DbMetadataLoader(dataSource, new GenericIntrospectionHints() {
            @Override
            public List<String> systemSchemas() {
                return List.of("INFORMATION_SCHEMA", "SYSTEM_LOBS");
            }
        });
    }

    @AfterAll
    public static void dropSchema() throws SQLException {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("SHUTDOWN");
        }
    }

    @Test
    public void load() throws SQLException {
        DbMetadata metadata = loader.load(new String[]{"TABLE", "VIEW"});

        assertEquals(1, metadata.catalogs().size());
        MetaCatalog catalog = metadata.catalogs().get(0);
        assertEquals("PUBLIC", catalog.name());
        assertTrue(metadata.hasCatalogs());

        assertEquals(List.of("PUBLIC", "S1", "S_2"), catalog.schemas().stream().map(MetaSchema::name).toList());

        MetaSchema s1 = catalog.schemas().get(1);
        assertEquals("PUBLIC", s1.catalog());
        assertEquals(List.of("A_TABLE", "A_VIEW", "B_TABLE"), s1.tables());
        assertEquals(List.of("P1"), s1.procedures());
        assertFalse(s1.columnsLoaded());

        MetaSchema s2 = catalog.schemas().get(2);
        assertEquals(List.of("C_TABLE"), s2.tables());
        assertEquals(List.of(), s2.procedures());
    }

    @Test
    public void loadTableTypes() throws SQLException {
        DbMetadata metadata = loader.load(new String[]{"VIEW"});
        assertEquals(List.of("A_VIEW"), metadata.catalogs().get(0).schemas().get(1).tables());
    }

    @Test
    public void loadColumns() throws SQLException {
        DbMetadata metadata = loader.load(new String[]{"TABLE", "VIEW"});
        MetaSchema s1 = metadata.catalogs().get(0).schemas().get(1);
        MetaSchema s2 = metadata.catalogs().get(0).schemas().get(2);

        loader.loadColumns(s1);
        assertTrue(s1.columnsLoaded());
        assertEquals(List.of("ID", "B_ID", "X"), s1.columns("A_TABLE"));
        assertEquals(List.of("ID", "NAME"), s1.columns("B_TABLE"));
        assertEquals(List.of("ID"), s1.columns("A_VIEW"));
        assertEquals(List.of(), s1.columns("NO_SUCH_TABLE"));

        // "_" in the schema name is a pattern wildcard, that must not match "S12" or alike
        loader.loadColumns(s2);
        assertEquals(List.of("ID"), s2.columns("C_TABLE"));
        assertEquals(List.of(), s2.columns("A_TABLE"));
    }
}
