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


package org.apache.cayenne.unit.db;

import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.db.Database;

import java.sql.Connection;
import java.util.Collection;

public class DB2TestDatabase extends TestDatabase {

    public DB2TestDatabase(Database database) {
        super(database);
    }
    
    @Override
    public void willDropTables(Connection conn, CompiledMapping mapping, CompiledDataMap map, Collection<String> tablesToDrop)
            throws Exception {
        // avoid dropping constraints...  
    }

    @Override
    public boolean supportsBinaryPK() {
        return false;
    }

    @Override
    public boolean supportsLobs() {
        return true;
    }

    @Override
    public boolean supportsStoredProcedures() {
        return false;
    }

    @Override
    public boolean supportsGeneratedKeysDrop() {
        return true;
    }

    @Override
    public boolean supportsGeneratedKeysAdd() {
        return true;
    }

    @Override
    public boolean supportsExpressionInHaving() {
        return false;
    }

    @Override
    public boolean supportsSelectBooleanExpression() {
        return false;
    }

    @Override
    public boolean supportsPreciseTime() {
        return false;
    }

    @Override
    public String timestampAsString(String column) {
        // "getString" of the driver goes through java.sql.Timestamp, shifting the values in a DST gap of the JVM zone
        return "VARCHAR_FORMAT(" + column + ", 'YYYY-MM-DD HH24:MI:SS.NNNNNN')";
    }
}
