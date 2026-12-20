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

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.UIManager;

/**
 * Stands for the objects with the same single problem that the Problems panel doesn't list, past the first few. A
 * click lists them.
 */
class ProblemsSimilarRow extends ProblemsRow {

    private final String key;

    ProblemsSimilarRow(ProblemsPanel panel, int level, String key, int count) {
        super(panel, level);
        this.key = key;

        JLabel label = new JLabel(count + " similar problems");
        label.setForeground(UIManager.getColor("Label.disabledForeground"));
        label.setBorder(BorderFactory.createEmptyBorder(0, ProblemsGroupRow.TOGGLE_WIDTH, 0, 0));
        add(label);
    }

    @Override
    Object key() {
        return key;
    }

    @Override
    void activate() {
        panel().showSimilar(key);
    }
}
