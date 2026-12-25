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
package org.apache.cayenne.db.mysql;

import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.translator.TranslatedSelect;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.generic.GenericSelectAction;

/**
 * @since 3.0
 */
class MySQLSelectAction extends GenericSelectAction {

    private final int streamingFetchSize;

    MySQLSelectAction(
            TranslatedSelect translated,
            Database database,
            RowReaderFactory rowReaderFactory,
            int streamingFetchSize) {

        super(translated, database, rowReaderFactory);
        this.streamingFetchSize = streamingFetchSize;
    }

    /**
     * Streams an iterated result when the iterator has the connection to itself.
     */
    @Override
    protected int statementFetchSize(StatementContext context) {
        int fetchSize = super.statementFetchSize(context);
        if (fetchSize != 0) {
            return fetchSize;
        }

        // Streaming saves memory, as the driver does not read the entire result upfront. But it also speeds up large
        // queries (> ~ 2-3K rows; up to 40% faster in our benchmarks with the MySQL driver). It makes small queries
        // slower, so can't use it as a default.
        return context.isIteratedResult() && context.isExclusiveConnection() ? streamingFetchSize : 0;
    }
}
