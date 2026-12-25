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

import org.apache.cayenne.access.types.LocalTimeType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Time;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

/**
 * DB2 JDBC driver either does not support {@code java.time} in {@code getObject} / {@code setObject}, or supports it
 * partially, depending on the version, so the value goes through {@link Time}. Its fields are computed in a UTC
 * calendar rather than in the JVM default zone, so the wall-clock time is preserved regardless of the default zone.
 *
 * @since 6.0
 */
class DB2LocalTimeType extends LocalTimeType {

    @Override
    public LocalTime materializeObject(ResultSet rs, int index, int type) throws Exception {
        return fromTime(rs.getTime(index, utcCalendar()));
    }

    @Override
    public LocalTime materializeObject(CallableStatement rs, int index, int type) throws Exception {
        return fromTime(rs.getTime(index, utcCalendar()));
    }

    @Override
    public void setJdbcObject(PreparedStatement statement, LocalTime value, int pos, int type, int scale)
            throws Exception {
        if (value == null) {
            statement.setNull(pos, type);
        } else {
            long millis = value.atDate(LocalDate.EPOCH).toInstant(ZoneOffset.UTC).toEpochMilli();
            statement.setTime(pos, new Time(millis), utcCalendar());
        }
    }

    private static Calendar utcCalendar() {
        return new GregorianCalendar(TimeZone.getTimeZone("UTC"));
    }

    private static LocalTime fromTime(Time value) {
        // java.sql.Time.toInstant() is unsupported, so go via millis
        return value == null ? null : LocalTime.ofInstant(Instant.ofEpochMilli(value.getTime()), ZoneOffset.UTC);
    }
}
