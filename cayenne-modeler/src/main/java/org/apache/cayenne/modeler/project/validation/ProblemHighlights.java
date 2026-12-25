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
package org.apache.cayenne.modeler.project.validation;

import java.util.ArrayList;
import java.util.List;

import org.apache.cayenne.modeler.event.display.EditorHighlights;
import org.apache.cayenne.modeler.event.display.EditorPart;
import org.apache.cayenne.modeler.toolkit.ProblemTooltip;
import org.apache.cayenne.validation.ValidationFailure;

/**
 * Highlights all the validation problems of an object and its members, with their messages as the tooltips.
 */
public class ProblemHighlights implements EditorHighlights {

    private final ValidationState state;
    private final Object owner;

    /**
     * @param owner the object shown in the editor
     */
    public ProblemHighlights(ValidationState state, Object owner) {
        this.state = state;
        this.owner = owner;
    }

    @Override
    public String ofPart(EditorPart part) {
        List<ValidationFailure> failures = new ArrayList<>(1);
        for (ValidationFailure f : state.failuresFor(owner)) {
            if (InspectionParts.partOf(ValidationState.inspectionOf(f)) == part) {
                failures.add(f);
            }
        }
        return ProblemTooltip.of(ValidationState.messages(failures));
    }

    @Override
    public String ofMember(Object member) {
        return ProblemTooltip.of(ValidationState.messages(state.failuresFor(member)));
    }
}
