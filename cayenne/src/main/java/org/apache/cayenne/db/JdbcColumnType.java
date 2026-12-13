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

import java.sql.DatabaseMetaData;

/**
 * The type of a table column, as described by the JDBC metadata of the database: the "TYPE_NAME", "DATA_TYPE",
 * "COLUMN_SIZE" and "DECIMAL_DIGITS" of {@link DatabaseMetaData#getColumns(String, String, String, String)}.
 *
 * @param typeName      the database-specific type name
 * @param dataType      the JDBC type (see {@link java.sql.Types})
 * @param columnSize    the length of a character or binary column, the precision of a numeric column, the length
 *                      of the String form of a date / time column; -1 if not reported
 * @param decimalDigits the scale of a numeric column; -1 if not reported
 * @see IntrospectionHints#translateColumnType(JdbcColumnType)
 * @since 6.0
 */
public record JdbcColumnType(String typeName, int dataType, int columnSize, int decimalDigits) {
}
