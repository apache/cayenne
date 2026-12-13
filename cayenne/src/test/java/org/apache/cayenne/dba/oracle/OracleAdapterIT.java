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

package org.apache.cayenne.dba.oracle;

import org.apache.cayenne.dba.NativeColumnType;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.Types;

import static org.apache.cayenne.dba.AdhocTables.compile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class OracleAdapterIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.LOB_PROJECT);

    @Test
    public void integerNumberImport() {
        OracleAdapter adapter = env.adhocObjectFactory().newInstance(
                OracleAdapter.class,
                OracleAdapter.class.getName());

        // the metadata the Oracle driver reports for NUMBER(9), NUMBER(10), NUMBER(18)
        assertImported(Types.INTEGER, -1, -1, adapter.buildAttribute("c", "NUMBER", Types.NUMERIC, 9, 0, true));
        assertImported(Types.BIGINT, -1, -1, adapter.buildAttribute("c", "NUMBER", Types.NUMERIC, 10, 0, true));
        assertImported(Types.BIGINT, -1, -1, adapter.buildAttribute("c", "NUMBER", Types.NUMERIC, 18, 0, true));

        // NUMBER(19) may overflow a long, NUMBER(5, 2) and NUMBER(9, -2) are not ints, NUMBER holds decimals
        assertImported(Types.NUMERIC, 19, 0, adapter.buildAttribute("c", "NUMBER", Types.NUMERIC, 19, 0, true));
        assertImported(Types.NUMERIC, 5, 2, adapter.buildAttribute("c", "NUMBER", Types.NUMERIC, 5, 2, true));
        assertImported(Types.NUMERIC, 9, -1, adapter.buildAttribute("c", "NUMBER", Types.NUMERIC, 9, -2, true));
        assertImported(Types.NUMERIC, 0, -1, adapter.buildAttribute("c", "NUMBER", Types.NUMERIC, 0, -127, true));
    }

    private static void assertImported(int type, int maxLength, int scale, DbAttribute attribute) {
        assertEquals(type, attribute.getType());
        assertEquals(maxLength, attribute.getMaxLength());
        assertEquals(scale, attribute.getScale());
    }

    @Test
    public void timestampMapping() throws Exception {
        
        OracleAdapter adapter = env.adhocObjectFactory().newInstance(
                OracleAdapter.class, 
                OracleAdapter.class.getName());

        NativeColumnType[] types = adapter.nativeColumnTypes(Types.TIMESTAMP);
        assertNotNull(types);
        assertEquals(1, types.length);
        assertEquals("TIMESTAMP", types[0].nativeType());
    }

    @Test
    public void createTableUnconstrainedVarcharUsesDefaultLength() {
        OracleAdapter adapter = env.adhocObjectFactory().newInstance(
                OracleAdapter.class,
                OracleAdapter.class.getName());
        DbEntity e = new DbEntity("Test");
        DbAttribute c = new DbAttribute("c");
        c.setType(Types.VARCHAR);   // no max length -> Oracle default char length

        e.addAttribute(c);

        // Oracle has no length-free character type, so it falls back to VARCHAR2(4000)
        assertEquals("CREATE TABLE Test (c VARCHAR2(4000) NULL)", adapter.createTable(compile(e)));
    }
}
