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

package org.apache.cayenne.db.sqlserver;

import org.apache.cayenne.db.generic.GenericIntrospectionHints;

import java.util.List;

/**
 * Schema introspection hints of SQLServer.
 *
 * @since 6.0
 */
public class SQLServerIntrospectionHints extends GenericIntrospectionHints {

    @Override
    public List<String> systemCatalogs() {
        return List.of("model", "msdb", "tempdb");
    }

    @Override
    public List<String> systemSchemas() {
        return List.of(
                "db_accessadmin", "db_backupoperator",
                "db_datareader", "db_datawriter", "db_ddladmin", "db_denydatareader",
                "db_denydatawriter", "sys", "db_owner", "db_securityadmin", "INFORMATION_SCHEMA");
    }
}
