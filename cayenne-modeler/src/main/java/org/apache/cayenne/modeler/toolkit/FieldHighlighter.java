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

import javax.swing.JComponent;

import com.formdev.flatlaf.FlatClientProperties;

/**
 * Highlights an editor field, such as a text field or a combo box, as having a problem.
 */
public final class FieldHighlighter {

    private FieldHighlighter() {
    }

    /**
     * Outlines a field and sets its tooltip, or clears both if the tooltip is null.
     */
    public static void highlight(JComponent field, String tooltip) {
        field.putClientProperty(FlatClientProperties.OUTLINE,
                tooltip != null ? FlatClientProperties.OUTLINE_ERROR : null);
        field.setToolTipText(tooltip);
        field.repaint();
    }
}
