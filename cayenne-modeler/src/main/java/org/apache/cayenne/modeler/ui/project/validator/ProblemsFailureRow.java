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
package org.apache.cayenne.modeler.ui.project.validator;

import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;

import org.apache.cayenne.modeler.toolkit.Fonts;
import org.apache.cayenne.validation.ValidationFailure;

/**
 * A problem in the Problems panel: the member that has the problem (or the object itself), and the message.
 */
class ProblemsFailureRow extends ProblemsRow {

    private final ValidationFailure failure;
    private final JLabel memberLabel;

    ProblemsFailureRow(ProblemsPanel panel, int level, ValidationFailure failure, String member) {
        this(panel, level, failure, member, null);
    }

    /**
     * @param memberIcon the icon of the member, for a row that stands for an object with a single problem, so that the
     *                   object lines up with the objects of the group rows
     */
    ProblemsFailureRow(ProblemsPanel panel, int level, ValidationFailure failure, String member, Icon memberIcon) {
        super(panel, level);
        this.failure = failure;
        this.memberLabel = new JLabel(member, memberIcon, JLabel.LEFT);

        memberLabel.setFont(Fonts.monospacedBeside(memberLabel, Font.PLAIN));
        if (memberIcon != null) {
            memberLabel.setBorder(BorderFactory.createEmptyBorder(0, ProblemsGroupRow.TOGGLE_WIDTH, 0, 0));
        }

        add(memberLabel);
        addMessage(failure);
    }

    @Override
    Object key() {
        return failure;
    }

    @Override
    void activate() {
        panel().goTo(failure);
    }

    @Override
    JComponent memberCell() {
        return memberLabel;
    }

    @Override
    String memberName() {
        return memberLabel.getText();
    }
}
