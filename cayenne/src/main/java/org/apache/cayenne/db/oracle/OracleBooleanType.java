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

import org.apache.cayenne.access.types.ExtendedType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Types;

/**
 * Stores booleans in the Oracle numeric columns as 1 and 0, as Oracle has no BOOLEAN type.
 *
 * @since 6.0
 */
public class OracleBooleanType implements ExtendedType<Boolean> {

    @Override
    public String getClassName() {
        return Boolean.class.getName();
    }

    @Override
    public void setJdbcObject(PreparedStatement st, Boolean val, int pos, int type, int precision) throws Exception {

        // Oracle does not support Types.BOOLEAN, so we have to override
        // user mapping
        // unconditionally
        if (val == null) {
            st.setNull(pos, Types.INTEGER);
        } else {
            boolean flag = Boolean.TRUE.equals(val);
            st.setInt(pos, flag ? 1 : 0);
        }
    }

    @Override
    public Boolean materializeObject(ResultSet rs, int index, int type) throws Exception {

        // Oracle does not support Types.BOOLEAN, so we have to override
        // user mapping
        // unconditionally
        int i = rs.getInt(index);
        return rs.wasNull() ? null : i == 0 ? Boolean.FALSE : Boolean.TRUE;
    }

    @Override
    public Boolean materializeObject(CallableStatement st, int index, int type) throws Exception {

        // Oracle does not support Types.BOOLEAN, so we have to override
        // user mapping
        // unconditionally
        int i = st.getInt(index);
        return st.wasNull() ? null : i == 0 ? Boolean.FALSE : Boolean.TRUE;
    }

    @Override
    public String toString(Boolean value) {
        if (value == null) {
            return "NULL";
        }

        return '\'' + value.toString() + '\'';
    }
}
