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

import org.apache.cayenne.db.IntrospectionHints;
import org.apache.cayenne.db.JdbcColumnType;

import java.util.List;

/**
 * Generic schema introspection hints, and the superclass of the database-specific ones.
 *
 * @since 6.0
 */
public class GenericIntrospectionHints implements IntrospectionHints {

    @Override
    public boolean supportsCrossCatalogAccess() {
        return true;
    }

    @Override
    public String tableType() {
        return "TABLE";
    }

    @Override
    public String viewType() {
        return "VIEW";
    }

    @Override
    public List<String> systemCatalogs() {
        return List.of();
    }

    @Override
    public List<String> systemSchemas() {
        return List.of();
    }

    @Override
    public JdbcColumnType translateColumnType(JdbcColumnType reported) {
        return reported;
    }
}
