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

/**
 * A "LIMIT .. OFFSET .." node for the databases that can't express an offset without a limit, and would treat
 * "LIMIT 0" literally, returning no rows. If there's an offset, but no limit, renders the maximum integer as the limit.
 *
 * @since 6.0
 */
public class MaxLimitOffsetNode extends LimitOffsetNode {

    public MaxLimitOffsetNode(int limit, int offset) {
        super(limit == 0 && offset > 0 ? Integer.MAX_VALUE : limit, offset);
    }

    @Override
    public Node copy() {
        return new MaxLimitOffsetNode(limit, offset);
    }
}
