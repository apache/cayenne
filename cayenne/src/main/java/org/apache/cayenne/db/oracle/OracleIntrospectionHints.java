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

package org.apache.cayenne.db.oracle;

import java.sql.Types;
import org.apache.cayenne.db.JdbcColumnType;
import org.apache.cayenne.db.generic.GenericIntrospectionHints;

import java.util.List;

/**
 * Schema introspection hints of Oracle.
 *
 * @since 6.0
 */
public class OracleIntrospectionHints extends GenericIntrospectionHints {

    @Override
    public List<String> systemSchemas() {
        return List.of(
                "ANONYMOUS", "APPQOSSYS", "AUDSYS", "CTXSYS", "DBSFWUSER",
                "DBSNMP", "DIP", "DVF", "GGSYS", "DVSYS", "GSMADMIN_INTERNAL",
                "GSMCATUSER", "GSMUSER", "LBACSYS", "MDDATA", "MDSYS", "OJVMSYS",
                "OLAPSYS", "ORACLE_OCM", "ORDDATA", "ORDPLUGINS", "ORDSYS", "OUTLN",
                "REMOTE_SCHEDULER_AGENT", "SYSTEM", "WMSYS", "SI_INFORMTN_SCHEMA",
                "SYS", "SYSBACKUP", "SYSDG", "SYSKM", "SYSRAC", "SYS$UMF", "XDB", "XS$NULL");
    }

    /**
     * Imports the integer NUMBER columns that fit into a Java int or long as INTEGER or BIGINT. The driver reports all
     * NUMBER columns as NUMERIC, that would otherwise be imported as BigDecimal.
     */
    @Override
    public JdbcColumnType translateColumnType(JdbcColumnType reported) {

        // "columnSize" is the precision. A NUMBER without one is reported with a precision of 0 and holds decimals.
        // A negative scale rounds to the left of the decimal point, so it allows more digits than the precision.
        if (reported.dataType() == Types.NUMERIC
                && reported.decimalDigits() == 0
                && reported.columnSize() > 0
                && reported.columnSize() <= 18) {
            int intType = reported.columnSize() <= 9 ? Types.INTEGER : Types.BIGINT;
            return new JdbcColumnType(reported.typeName(), intType, -1, -1);
        }

        return reported;
    }
}
