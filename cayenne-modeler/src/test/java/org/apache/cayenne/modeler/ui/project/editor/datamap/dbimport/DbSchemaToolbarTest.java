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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class DbSchemaToolbarTest {

    @Test
    public void dbLabel() {
        assertEquals("localhost:9846", DbSchemaToolbar.dbLabel("jdbc:postgresql://localhost:9846/sku"));
        assertEquals("localhost", DbSchemaToolbar.dbLabel("jdbc:mysql://localhost/db?useSSL=false"));
        assertEquals("db.example.com", DbSchemaToolbar.dbLabel("jdbc:mysql://user@db.example.com/db"));
        assertEquals("localhost:1433", DbSchemaToolbar.dbLabel("jdbc:sqlserver://localhost:1433;databaseName=db"));
        assertEquals("localhost:1521", DbSchemaToolbar.dbLabel("jdbc:oracle:thin:@//localhost:1521/ORCL"));
        assertEquals("localhost:1521", DbSchemaToolbar.dbLabel("jdbc:oracle:thin:@localhost:1521:ORCL"));
        assertEquals("localhost", DbSchemaToolbar.dbLabel("jdbc:hsqldb:hsql://localhost/db"));
        assertEquals("h2", DbSchemaToolbar.dbLabel("jdbc:h2:mem:db;MODE=MySQL"));
        assertEquals("derby", DbSchemaToolbar.dbLabel("jdbc:derby:testdb;create=true"));
        assertEquals("sqlite", DbSchemaToolbar.dbLabel("jdbc:sqlite:/tmp/test.db"));
        assertEquals("postgresql", DbSchemaToolbar.dbLabel("jdbc:postgresql:///db"));
        assertEquals("...", DbSchemaToolbar.dbLabel("not a url"));
        assertEquals("...", DbSchemaToolbar.dbLabel(null));
    }
}
