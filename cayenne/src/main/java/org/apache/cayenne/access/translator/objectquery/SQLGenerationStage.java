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

package org.apache.cayenne.access.translator.objectquery;

import org.apache.cayenne.access.sqlbuilder.DefaultSQLAppendable;
import org.apache.cayenne.access.sqlbuilder.SQLGenerationVisitor;
import org.apache.cayenne.access.sqlbuilder.sqltree.Node;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.map.compiled.CompiledDataMap;

/**
 * @since 4.2
 */
class SQLGenerationStage implements TranslationStage {

    @Override
    public void perform(SelectTranslatorContext context) {
        if(context.isSkipSQLGeneration()) {
            return;
        }
        // Build final SQL tree
        Node node = context.getSelectBuilder().build();
        // convert to database flavour
        node = context.getDatabase().getSqlTreeProcessor().process(node);
        // generate SQL
        CompiledDataMap dataMap = context.getSelect().dataMap();
        IdentifierQuotes quotes = dataMap != null && dataMap.quotingSQLIdentifiers()
                ? context.getDatabase().getIdentifierQuotes()
                : IdentifierQuotes.NONE;
        DefaultSQLAppendable buffer = new DefaultSQLAppendable(quotes);
        SQLGenerationVisitor visitor = new SQLGenerationVisitor(buffer, context);
        node.visit(visitor);
        context.setFinalSQL(visitor.getSQLString());
    }
}
