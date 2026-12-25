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

import org.apache.cayenne.access.types.LocalDateTimeType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

/**
 * DB2 JDBC driver either does not support {@code java.time} in {@code getObject} / {@code setObject}, or supports it
 * partially, depending on the version, so the value goes through {@link Timestamp}. Its fields are computed in a UTC
 * calendar rather than in the JVM default zone, so the wall-clock value is preserved even when it falls into a DST gap
 * of the default zone. The conversion is done by the calendar fields and not by the epoch millis, as the calendar
 * switches to Julian for the dates before 1582, and those would be shifted.
 *
 * @since 6.0
 */
class DB2LocalDateTimeType extends LocalDateTimeType {

    @Override
    public LocalDateTime materializeObject(ResultSet rs, int index, int type) throws Exception {
        Calendar calendar = utcCalendar();
        return fromTimestamp(rs.getTimestamp(index, calendar), calendar);
    }

    @Override
    public LocalDateTime materializeObject(CallableStatement rs, int index, int type) throws Exception {
        Calendar calendar = utcCalendar();
        return fromTimestamp(rs.getTimestamp(index, calendar), calendar);
    }

    @Override
    public void setJdbcObject(PreparedStatement statement, LocalDateTime value, int pos, int type, int scale)
            throws Exception {
        if (value == null) {
            statement.setNull(pos, type);
        } else {
            Calendar calendar = utcCalendar();
            statement.setTimestamp(pos, toTimestamp(value, calendar), calendar);
        }
    }

    private static Calendar utcCalendar() {
        return new GregorianCalendar(TimeZone.getTimeZone("UTC"));
    }

    private static Timestamp toTimestamp(LocalDateTime value, Calendar calendar) {
        calendar.clear();
        calendar.set(
                value.getYear(),
                value.getMonthValue() - 1,
                value.getDayOfMonth(),
                value.getHour(),
                value.getMinute(),
                value.getSecond());

        Timestamp timestamp = new Timestamp(calendar.getTimeInMillis());
        timestamp.setNanos(value.getNano());
        return timestamp;
    }

    private static LocalDateTime fromTimestamp(Timestamp value, Calendar calendar) {
        if (value == null) {
            return null;
        }

        calendar.setTimeInMillis(value.getTime());
        return LocalDateTime.of(
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH),
                calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE),
                calendar.get(Calendar.SECOND),
                value.getNanos());
    }
}
