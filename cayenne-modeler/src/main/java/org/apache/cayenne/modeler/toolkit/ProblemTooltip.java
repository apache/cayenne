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
package org.apache.cayenne.modeler.toolkit;

import java.util.List;

/**
 * The tooltip of something marked with validation problems: their messages, one per line.
 */
public final class ProblemTooltip {

    // a tooltip can't scroll, so a long list is cut
    private static final int MAX_LINES = 10;

    private ProblemTooltip() {
    }

    /**
     * Returns the tooltip listing the messages, or null if there are none.
     */
    public static String of(List<String> messages) {
        if (messages.isEmpty()) {
            return null;
        }

        StringBuilder html = new StringBuilder("<html>");
        int shown = Math.min(messages.size(), MAX_LINES);
        for (int i = 0; i < shown; i++) {
            if (i > 0) {
                html.append("<br>");
            }
            html.append(escape(messages.get(i)));
        }

        if (messages.size() > shown) {
            html.append("<br><i>and ").append(messages.size() - shown).append(" more</i>");
        }
        return html.append("</html>").toString();
    }

    private static String escape(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
