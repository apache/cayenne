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

import org.apache.cayenne.access.DataContext;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.query.SQLQuery;
import org.apache.cayenne.testdo.datetime.LocalDateTestEntity;
import org.apache.cayenne.testdo.datetime.LocalDateTimeTestEntity;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.apache.cayenne.unit.db.DB2TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Checks the java.time values at the limits of the DB2 types, comparing them with the DB string representation, so that
 * a symmetric shift on write and read can't hide.
 */
public class DB2JavaTimeTypesIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.DATE_TIME_PROJECT);

    private static final DateTimeFormatter DB_TIMESTAMP = DateTimeFormatter.ofPattern("uuuu-MM-dd-HH.mm.ss.SSSSSS");

    private DataContext context;

    @BeforeEach
    public void before() throws SQLException {
        assumeTrue(env.testDatabase() instanceof DB2TestDatabase);
        context = env.context();
        env.table("LOCAL_DATE_TEST").deleteAll();
        env.table("LOCAL_DATETIME_TEST").deleteAll();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0001-01-01", "1500-02-28", "9999-12-31"})
    public void localDate(String string) {
        LocalDate value = LocalDate.parse(string);
        LocalDateTestEntity o = context.newObject(LocalDateTestEntity.class);
        o.setDate(value);
        context.commitChanges();

        assertEquals(string, dbString("SELECT CHAR(DateField, ISO) FROM LOCAL_DATE_TEST"));
        assertEquals(value, ObjectSelect.of(LocalDateTestEntity.class)
                .column(LocalDateTestEntity.DATE)
                .selectOne(context));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0001-01-01-00.00.00.000000",
            "1500-02-28-01.02.03.000004",
            "9999-12-31-23.59.59.999999"})
    public void localDateTime(String string) {
        LocalDateTime value = LocalDateTime.parse(string, DB_TIMESTAMP);
        LocalDateTimeTestEntity o = context.newObject(LocalDateTimeTestEntity.class);
        o.setTimestamp(value);
        context.commitChanges();

        assertEquals(string, dbString("SELECT CHAR(TimestampField) FROM LOCAL_DATETIME_TEST"));
        assertEquals(value, ObjectSelect.of(LocalDateTimeTestEntity.class)
                .column(LocalDateTimeTestEntity.TIMESTAMP)
                .selectOne(context));
    }

    private String dbString(String sql) {
        return SQLQuery.of(sql).column(String.class).selectOne(context).trim();
    }
}
