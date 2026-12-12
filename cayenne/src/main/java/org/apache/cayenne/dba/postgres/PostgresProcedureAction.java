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

package org.apache.cayenne.dba.postgres;

import org.apache.cayenne.access.jdbc.RSColumn;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.dba.DbAdapter;
import org.apache.cayenne.dba.sqlserver.SQLServerProcedureAction;
import org.apache.cayenne.access.translator.TranslatedProcedure;

import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Current implementation simply relies on SQLServerProcedureAction superclass behavior.
 * Namely that CallableStatement.execute() rewinds result set pointer so
 * CallableStatement.getMoreResults() shouldn't be invoked until the first result set is
 * processed. The no-param parenthesis quirk (CAY-750) is handled by
 * {@link PostgresProcedureTranslator}.
 *
 * @since 1.2
 */
class PostgresProcedureAction extends SQLServerProcedureAction {

    PostgresProcedureAction(TranslatedProcedure translated, DbAdapter adapter, RowReaderFactory rowReaderFactory) {
        super(translated, adapter, rowReaderFactory);
    }

    @Override
    protected RSColumn[] describeResultSet(ResultSet resultSet, int setIndex) throws SQLException {
        return PostgresTimestampTzType.optimizeTimestampColumns(super.describeResultSet(resultSet, setIndex), resultSet);
    }
}
