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

import java.sql.Types;
import org.apache.cayenne.db.JdbcColumnType;
import org.apache.cayenne.db.generic.GenericIntrospectionHints;

import java.util.List;

/**
 * Schema introspection hints of MySQL.
 *
 * @since 6.0
 */
public class MySQLIntrospectionHints extends GenericIntrospectionHints {

    @Override
    public List<String> systemCatalogs() {
        return List.of("sys", "information_schema", "mysql", "performance_schema");
    }

    @Override
    public JdbcColumnType translateColumnType(JdbcColumnType reported) {
        String typeName = reported.typeName() != null ? reported.typeName().toLowerCase() : "";
        return switch (reported.dataType()) {
            // JSON is reported as CHAR by the 5.x drivers
            case Types.CHAR -> "json".equals(typeName)
                    ? new JdbcColumnType(
                            reported.typeName(), Types.LONGVARCHAR, reported.columnSize(), reported.decimalDigits())
                    : reported;
            // the size of a TIME / TIMESTAMP is the length of its String form, that includes the fractional seconds
            // (see CAY-2694)
            case Types.TIME -> new JdbcColumnType(
                    reported.typeName(), Types.TIME, -1, Math.max(0, reported.columnSize() - 9));
            case Types.TIMESTAMP -> new JdbcColumnType(
                    reported.typeName(), Types.TIMESTAMP, -1, Math.max(0, reported.columnSize() - 20));
            // unsigned INT values may not fit into an int. BIGINT UNSIGNED may not fit into a long either, but there
            // is no JDBC type for BigInteger
            default -> switch (typeName) {
                case "int unsigned", "integer unsigned", "mediumint unsigned" -> new JdbcColumnType(
                        reported.typeName(), Types.BIGINT, reported.columnSize(), reported.decimalDigits());
                default -> reported;
            };
        };
    }
}
