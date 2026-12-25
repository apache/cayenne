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
package org.apache.cayenne.db.db2;

import org.apache.cayenne.access.types.LocalDateType;

import java.sql.CallableStatement;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;

/**
 * DB2 JDBC driver either does not support {@code java.time} in {@code getObject} / {@code setObject}, or supports it
 * partially, depending on the version, so the value goes through {@link Date}. The conversion is done by the year,
 * month and day, so the date is preserved regardless of the default zone, including the dates before the Gregorian
 * calendar, such as "0001-01-01".
 *
 * @since 6.0
 */
class DB2LocalDateType extends LocalDateType {

    @Override
    public LocalDate materializeObject(ResultSet rs, int index, int type) throws Exception {
        return fromDate(rs.getDate(index));
    }

    @Override
    public LocalDate materializeObject(CallableStatement rs, int index, int type) throws Exception {
        return fromDate(rs.getDate(index));
    }

    @Override
    public void setJdbcObject(PreparedStatement statement, LocalDate value, int pos, int type, int scale)
            throws Exception {
        if (value == null) {
            statement.setNull(pos, type);
        } else {
            statement.setDate(pos, Date.valueOf(value));
        }
    }

    private static LocalDate fromDate(Date value) {
        return value == null ? null : value.toLocalDate();
    }
}
