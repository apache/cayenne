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

package org.apache.cayenne.db.oracle;

import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.Types;
import java.util.List;

import static org.apache.cayenne.db.AdhocTables.compile;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class OracleDatabaseIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.LOB_PROJECT);

    @Test
    public void timestampMapping() {
        OracleDDLGenerator ddl = new OracleDDLGenerator(new IdentifierQuotes("\"", "\""));
        DbEntity e = new DbEntity("Test");
        DbAttribute c = new DbAttribute("c");
        c.setType(Types.TIMESTAMP);
        e.addAttribute(c);

        CompiledColumn column = compile(e).column("c");
        assertEquals(List.of("ALTER TABLE Test MODIFY c TIMESTAMP"), ddl.modifyColumnType(column, column));
    }

    @Test
    public void createTableUnconstrainedVarcharUsesDefaultLength() {
        OracleDDLGenerator ddl = new OracleDDLGenerator(new IdentifierQuotes("\"", "\""));
        DbEntity e = new DbEntity("Test");
        DbAttribute c = new DbAttribute("c");
        c.setType(Types.VARCHAR);   // no max length -> Oracle default char length

        e.addAttribute(c);

        // Oracle has no length-free character type, so it falls back to VARCHAR2(4000)
        assertEquals(List.of("CREATE TABLE Test (c VARCHAR2(4000) NULL)"), ddl.createTable(compile(e)));
    }
}
