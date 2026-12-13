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

import org.apache.cayenne.access.jdbc.DatabaseBatchAction;
import org.apache.cayenne.access.jdbc.reader.RowReaderFactory;
import org.apache.cayenne.access.translator.TranslatedBatch;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.map.compiled.CompiledColumn;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;

public class PostgresBatchAction extends DatabaseBatchAction {

    /**
     * @since 4.0
     */
    public PostgresBatchAction(
            TranslatedBatch translated,
            Database database,
            RowReaderFactory rowReaderFactory,
            boolean runningAsBatch) {
        super(translated, database, rowReaderFactory, runningAsBatch);
    }

    @Override
    protected PreparedStatement prepareStatement(Connection connection, boolean generatedKeys) throws SQLException {
        if (generatedKeys) {
            Collection<CompiledColumn> generatedColumns = query.table().generatedColumns();
            String[] generatedPKColumns = new String[generatedColumns.size()];

            int i = 0;
            for (CompiledColumn generatedColumn : generatedColumns) {
                if (generatedColumn.isPrimaryKey()) {
                    generatedPKColumns[i++] = generatedColumn.name().toLowerCase();
                }
            }

            return connection.prepareStatement(translated.sql(), Arrays.copyOf(generatedPKColumns, i));
        }

        return connection.prepareStatement(translated.sql());
    }

}
