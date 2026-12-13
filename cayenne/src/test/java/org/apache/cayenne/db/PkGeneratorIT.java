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

package org.apache.cayenne.db;

import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.unit.db.TestDatabase;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PkGeneratorIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT);

    private TestDatabase testDatabase;
    private Database database;

    private PkGenerator pkGenerator;
    private CompiledTable paintingTable;

    @BeforeEach
    public void setUp() throws Exception {
        testDatabase = env.testDatabase();
        database = env.database();
        pkGenerator = database.getPkGenerator();
        paintingTable = env.mapping().schema().table("PAINTING");

        List<CompiledTable> list = new ArrayList<>();
        list.add(paintingTable);
        pkGenerator.createAutoPk(database, list);
        pkGenerator.reset();
    }

    @Test
    public void generatePkForDbEntity() throws Exception {
        List<Object> pkList = new ArrayList<Object>();

        int testSize = (pkGenerator instanceof JdbcPkGenerator)
                ? ((JdbcPkGenerator) pkGenerator).getPkCacheSize() * 2
                : 25;
        if (testSize < 25) {
            testSize = 25;
        }

        for (int i = 0; i < testSize; i++) {
            Object pk = pkGenerator.generatePk(
                    database,
                    paintingTable.primaryKey().getFirst());
            assertNotNull(pk);
            assertTrue(pk instanceof Number);

            // check that the number is continuous
            // of course this assumes a single-threaded test
            if (testDatabase.supportsBatchPK() && pkList.size() > 0) {
                Number last = (Number) pkList.get(pkList.size() - 1);
                assertEquals(last.intValue() + 1, ((Number) pk).intValue());
            }

            pkList.add(pk);
        }
    }
}
