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
package org.apache.cayenne.db.postgres;

import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.Types;
import java.util.List;

import static org.apache.cayenne.db.AdhocTables.compile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PostgresDatabaseIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT);

    @Test
    public void createTableWithFloatAttributeWithScale() {
        PostgresDDLGenerator ddl = new PostgresDDLGenerator(new IdentifierQuotes("\"", "\""));
        DbEntity e = new DbEntity("Test");
        DbAttribute dblPrec = new DbAttribute("dbl1");
        dblPrec.setType(Types.FLOAT);
        dblPrec.setMaxLength(22);
        dblPrec.setScale(12);
        e.addAttribute(dblPrec);
        
        String sql = ddl.createTable(compile(e)).getFirst();

        // CAY-1363.
        // Postgress don't support notations float(a, b) 
        assertTrue(sql.indexOf("float(22)") > 0);
        assertEquals(-1, sql.indexOf("float(22, 12)"));
        assertEquals("CREATE TABLE Test (dbl1 float(22) NULL)", sql);
    }

    @Test
    public void createTableWithGeneratedColumnRendersSerial() {
        PostgresDDLGenerator ddl = new PostgresDDLGenerator(new IdentifierQuotes("\"", "\""));
        DbEntity e = new DbEntity("Test");
        DbAttribute id = new DbAttribute("id");
        id.setType(Types.INTEGER);
        id.setGenerated(true);
        id.setMandatory(true);
        e.addAttribute(id);

        String sql = ddl.createTable(compile(e)).getFirst();

        // the auto-increment variant is selected for generated columns
        assertTrue(sql.contains("id serial"), sql);
    }

    @Test
    public void generatedColumnType() {
        PostgresDDLGenerator ddl = new PostgresDDLGenerator(new IdentifierQuotes("\"", "\""));
        DbEntity e = new DbEntity("Test");
        DbAttribute plain = new DbAttribute("plain");
        plain.setType(Types.INTEGER);
        e.addAttribute(plain);
        DbAttribute generated = new DbAttribute("generated");
        generated.setType(Types.INTEGER);
        generated.setGenerated(true);
        e.addAttribute(generated);
        CompiledTable table = compile(e);

        // the auto-increment variant is selected for generated columns only
        assertEquals(List.of("ALTER TABLE Test ALTER plain TYPE integer"),
                ddl.modifyColumnType(table.column("plain"), table.column("plain")));
        assertEquals(List.of("ALTER TABLE Test ALTER generated TYPE serial"),
                ddl.modifyColumnType(table.column("generated"), table.column("generated")));
    }

    @Test
    public void createTableUnconstrainedVarcharRendersText() {
        PostgresDDLGenerator ddl = new PostgresDDLGenerator(new IdentifierQuotes("\"", "\""));
        DbEntity e = new DbEntity("Test");
        DbAttribute c = new DbAttribute("c");
        c.setType(Types.VARCHAR);   // no max length -> unconstrained
        e.addAttribute(c);

        assertEquals(List.of("CREATE TABLE Test (c text NULL)"), ddl.createTable(compile(e)));
    }

}
