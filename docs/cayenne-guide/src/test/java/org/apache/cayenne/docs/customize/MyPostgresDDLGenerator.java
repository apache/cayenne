/*****************************************************************
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 * <p/>
 * https://www.apache.org/licenses/LICENSE-2.0
 * <p/>
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 ****************************************************************/

package org.apache.cayenne.docs.customize;

import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.postgres.PostgresDDLGenerator;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.util.List;

// tag::content[]
public class MyPostgresDDLGenerator extends PostgresDDLGenerator {

    public MyPostgresDDLGenerator(IdentifierQuotes identifierQuotes) {
        super(identifierQuotes);
    }

    // drop the tables without CASCADE, so that a table still referenced by others is not dropped
    @Override
    public List<String> dropTable(CompiledTable table) {
        return List.of("DROP TABLE " + quotes(table).quotedFQN(table));
    }
}
// end::content[]
