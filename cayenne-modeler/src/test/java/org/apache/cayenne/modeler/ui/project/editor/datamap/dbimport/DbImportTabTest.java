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

public class DbImportTabTest {

    @Test
    public void dbLabel() {
        assertEquals("localhost:9846", DbImportTab.dbLabel("jdbc:postgresql://localhost:9846/sku"));
        assertEquals("localhost", DbImportTab.dbLabel("jdbc:mysql://localhost/db?useSSL=false"));
        assertEquals("db.example.com", DbImportTab.dbLabel("jdbc:mysql://user@db.example.com/db"));
        assertEquals("localhost:1433", DbImportTab.dbLabel("jdbc:sqlserver://localhost:1433;databaseName=db"));
        assertEquals("localhost:1521", DbImportTab.dbLabel("jdbc:oracle:thin:@//localhost:1521/ORCL"));
        assertEquals("localhost:1521", DbImportTab.dbLabel("jdbc:oracle:thin:@localhost:1521:ORCL"));
        assertEquals("localhost", DbImportTab.dbLabel("jdbc:hsqldb:hsql://localhost/db"));
        assertEquals("h2", DbImportTab.dbLabel("jdbc:h2:mem:db;MODE=MySQL"));
        assertEquals("derby", DbImportTab.dbLabel("jdbc:derby:testdb;create=true"));
        assertEquals("sqlite", DbImportTab.dbLabel("jdbc:sqlite:/tmp/test.db"));
        assertEquals("postgresql", DbImportTab.dbLabel("jdbc:postgresql:///db"));
        assertEquals("...", DbImportTab.dbLabel("not a url"));
        assertEquals("...", DbImportTab.dbLabel(null));
    }
}
