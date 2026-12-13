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
package org.apache.cayenne.db.generic;

import org.apache.cayenne.access.jdbc.reader.DefaultRowReaderFactory;
import org.apache.cayenne.access.types.DefaultValueObjectTypeRegistry;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.IdentifierQuotes;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

public class GenericDetectorTest {

    @Test
    public void identifierQuotesFromMetaData() throws SQLException {
        IdentifierQuotes quotes = database("`").getIdentifierQuotes();
        assertEquals("`a`", quotes.quoted("a"));
    }

    @Test
    public void noIdentifierQuotesIfUnsupported() throws SQLException {
        assertSame(IdentifierQuotes.NONE, database(" ").getIdentifierQuotes());
    }

    private static Database database(String identifierQuoteString) throws SQLException {
        GenericDetector detector = new GenericDetector(
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                new DefaultValueObjectTypeRegistry(List.of()),
                new DefaultRowReaderFactory());

        return detector.database("test", null, null, metaData(identifierQuoteString));
    }

    private static DatabaseMetaData metaData(String identifierQuoteString) {
        return (DatabaseMetaData) Proxy.newProxyInstance(
                GenericDetectorTest.class.getClassLoader(),
                new Class<?>[]{DatabaseMetaData.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getIdentifierQuoteString")) {
                        return identifierQuoteString;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }
}
