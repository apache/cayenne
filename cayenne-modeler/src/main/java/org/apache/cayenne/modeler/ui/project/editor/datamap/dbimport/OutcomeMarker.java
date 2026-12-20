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
package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport;

import java.awt.Color;

import org.apache.cayenne.dbsync.reverse.filters.FilterDecision.Outcome;
import org.apache.cayenne.modeler.toolkit.icon.StatusDot;

/**
 * The markers of the filter outcomes. Exclusion is a deliberate choice, not a problem, so it is not painted as one: a
 * filled green dot is an included object, and the objects left out are outlined, a ring with a "minus" when a rule
 * excluded them, and a plain ring when no rule matched.
 */
final class OutcomeMarker {

    static final Color INCLUDED_COLOR = new Color(0x2E9E44);
    static final Color EXCLUDED_COLOR = new Color(0x6E7A8A);

    private OutcomeMarker() {
    }

    static StatusDot of(Outcome outcome) {
        return switch (outcome) {
            case INCLUDED -> new StatusDot(StatusDot.Style.FILLED, INCLUDED_COLOR);
            case EXCLUDED -> new StatusDot(StatusDot.Style.RING_MINUS, EXCLUDED_COLOR);
            case IGNORED -> new StatusDot(StatusDot.Style.RING, PreviewTree.ignoredColor());
        };
    }
}
