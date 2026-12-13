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
 
package org.apache.cayenne.dbsync.merge.factory;

import org.apache.cayenne.access.DataNode;
import org.apache.cayenne.dba.DbAdapter;
import org.apache.cayenne.dba.QuotingStrategy;
import org.apache.cayenne.dbsync.merge.token.MergerToken;
import org.apache.cayenne.dbsync.merge.token.db.CompiledModel;
import org.apache.cayenne.dbsync.merge.token.db.AddColumnToDb;
import org.apache.cayenne.dbsync.merge.token.db.DropColumnToDb;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;

import java.util.Collections;
import java.util.List;

public class FirebirdMergerTokenFactory extends DefaultMergerTokenFactory {

    @Override
    public MergerToken createDropColumnToDb(DbEntity entity, DbAttribute column) {
        return new DropColumnToDb(entity, column) {
            public List<String> createSql(DataNode node) {
                DbAdapter adapter = node.getAdapter();

                QuotingStrategy quotes = adapter.getQuotingStrategy(CompiledModel.table(getEntity()));
                StringBuilder sql = new StringBuilder("ALTER TABLE ");
                quotes.appendFQN(sql, getEntity().getCatalog(), getEntity().getSchema(), getEntity().getName());
                sql.append(" DROP ");
                quotes.appendStart(sql);
                sql.append(getColumn().getName());
                quotes.appendEnd(sql);
                return Collections.singletonList(sql.toString());
            }
        };
    }
    
    @Override
    public MergerToken createAddColumnToDb(DbEntity entity, DbAttribute column) {
        return new AddColumnToDb(entity, column) {
            protected void appendPrefix(StringBuffer sqlBuffer, QuotingStrategy quotes) {
                sqlBuffer.append("ALTER TABLE ");
                quotes.appendFQN(sqlBuffer, getEntity().getCatalog(), getEntity().getSchema(), getEntity().getName());
                sqlBuffer.append(" ADD ");
                quotes.appendStart(sqlBuffer);
                sqlBuffer.append(getColumn().getName());
                quotes.appendEnd(sqlBuffer);
                sqlBuffer.append(" ");
            }
        };
    }

}
