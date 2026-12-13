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

import java.sql.Types;
import org.apache.cayenne.db.JdbcColumnType;
import org.apache.cayenne.db.generic.GenericIntrospectionHints;

import java.util.List;

/**
 * Schema introspection hints of Postgres.
 *
 * @since 6.0
 */
public class PostgresIntrospectionHints extends GenericIntrospectionHints {

    @Override
    public boolean supportsCrossCatalogAccess() {
        return false;
    }

    @Override
    public List<String> systemSchemas() {
        return List.of("information_schema", "pg_catalog");
    }

    @Override
    public JdbcColumnType translateColumnType(JdbcColumnType reported) {
        String typeName = reported.typeName() != null ? reported.typeName().toLowerCase() : "";
        return switch (typeName) {
            // "bytea" is reported as BINARY, but has no fixed length
            case PostgresDDLGenerator.BYTEA -> new JdbcColumnType(
                    reported.typeName(), Types.LONGVARBINARY, reported.columnSize(), reported.decimalDigits());
            // "oid" is reported as BIGINT, but is used as a large object reference
            case "oid" -> new JdbcColumnType(
                    reported.typeName(), Types.BLOB, reported.columnSize(), reported.decimalDigits());
            // "text" is an unconstrained VARCHAR, reported with a bogus huge length
            case "text" -> new JdbcColumnType(reported.typeName(), reported.dataType(), -1, reported.decimalDigits());
            default -> reported;
        };
    }
}
