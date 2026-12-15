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

package org.apache.cayenne.access.sqlbuilder.sqltree;

import org.apache.cayenne.access.sqlbuilder.SQLAppendable;
import org.apache.cayenne.access.sqlbuilder.SQLGenerationContext;
import org.apache.cayenne.map.compiled.CompiledColumn;

import java.sql.Types;

/**
 * A value node for the databases that can't always infer the type of String parameter from its context, or compare it
 * with a CLOB. Renders String values as "CAST(? AS VARCHAR(n))" if there's no column to take the type from, or if the
 * column is a CLOB.
 *
 * @since 6.0
 */
public class CastingValueNode extends ValueNode {

    public CastingValueNode(Object value, boolean isArray, CompiledColumn column, boolean needBinding) {
        super(value, isArray, column, needBinding);
    }

    @Override
    protected void appendStringValue(SQLAppendable buffer, SQLGenerationContext context, CharSequence value) {
        if(getAttribute() == null || (getAttribute() != null && getAttribute().jdbcType() == Types.CLOB)) {
            buffer.append(" CAST(? AS VARCHAR(").append(Math.max(1,value.length())).append("))");
        } else {
            buffer.append(" ?");
        }
        addValueBinding(context, value);
    }

    @Override
    public Node copy() {
        return new CastingValueNode(getValue(), isArray(), getAttribute(), isNeedBinding());
    }
}
