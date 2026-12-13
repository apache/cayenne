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
package org.apache.cayenne.db;

import org.apache.cayenne.map.compiled.CompiledTable;

/**
 * The SQL identifier quotes of a database, used to quote the table, column and other names in the generated SQL.
 * {@link #NONE} leaves the identifiers unquoted.
 *
 * @param start the start quote, e.g. {@code "}, {@code [} or {@code `}
 * @param end   the end quote, e.g. {@code "}, {@code ]} or {@code `}
 * @see Database#getIdentifierQuotes()
 * @since 6.0
 */
public record IdentifierQuotes(String start, String end) {

    /**
     * The quotes that append identifiers verbatim. Used wherever SQL identifier quoting is disabled.
     */
    public static final IdentifierQuotes NONE = new IdentifierQuotes("", "");

    /**
     * Appends the start-quote delimiter (e.g. {@code "}, {@code [} or {@code `}). A no-op when quoting is off.
     */
    public void appendStart(StringBuilder out) {
        out.append(start);
    }

    /**
     * Appends the end-quote delimiter (e.g. {@code "}, {@code ]} or {@code `}). A no-op when quoting is off.
     */
    public void appendEnd(StringBuilder out) {
        out.append(end);
    }

    /**
     * Appends a fully-qualified name, joining non-empty parts with {@code '.'} and wrapping each part in start/end
     * quotes. {@code null} and empty parts are skipped (e.g. an absent catalog reported as an empty string by JDBC
     * metadata).
     */
    public void appendFQN(StringBuilder out, String... parts) {
        boolean first = true;
        for (String part : parts) {
            if (part == null || part.isEmpty()) {
                continue;
            }
            if (!first) {
                out.append('.');
            }
            first = false;
            out.append(start).append(part).append(end);
        }
    }

    /**
     * Appends the fully-qualified name of the table ("catalog.schema.name"), as described in
     * {@link #appendFQN(StringBuilder, String...)}.
     */
    public void appendFQN(StringBuilder out, CompiledTable table) {
        appendFQN(out, table.catalog(), table.schema(), table.name());
    }

    /**
     * Returns a single quoted identifier.
     */
    public String quoted(String identifier) {
        return start + identifier + end;
    }

    /**
     * Returns a quoted fully-qualified name, joining non-empty parts with {@code '.'} and wrapping each part in
     * start/end quotes. {@code null} and empty parts are skipped.
     */
    public String quotedFQN(String... parts) {
        StringBuilder buffer = new StringBuilder();
        appendFQN(buffer, parts);
        return buffer.toString();
    }

    /**
     * Returns the quoted fully-qualified name of the table ("catalog.schema.name"), as described in
     * {@link #quotedFQN(String...)}.
     */
    public String quotedFQN(CompiledTable table) {
        return quotedFQN(table.catalog(), table.schema(), table.name());
    }
}
