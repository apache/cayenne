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

package org.apache.cayenne.modeler.ui.project.editor.datamap.cgen.templateeditor;

import org.apache.cayenne.validation.SimpleValidationFailure;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class ArtifactComboBoxTest {

    @Test
    public void firstValidSelected() {
        ArtifactComboBox comboBox = createComboBox("A", "C");
        assertEquals(4, comboBox.getItemCount());
        assertEquals("B", comboBox.getSelectedItem());
    }

    @Test
    public void invalidNotSelectable() {
        ArtifactComboBox comboBox = createComboBox("A", "C");
        comboBox.setSelectedItem("C");
        assertEquals("B", comboBox.getSelectedItem());
    }

    @Test
    public void invalidSteppedOver() {
        ArtifactComboBox comboBox = createComboBox("A", "C");
        comboBox.setSelectedIndex(2);
        assertEquals("D", comboBox.getSelectedItem());
        comboBox.setSelectedIndex(2);
        assertEquals("B", comboBox.getSelectedItem());
        comboBox.setSelectedIndex(0);
        assertEquals("B", comboBox.getSelectedItem());
    }

    @Test
    public void allInvalid() {
        assertNull(createComboBox("A", "B", "C", "D").getSelectedItem());
    }

    private static ArtifactComboBox createComboBox(String... invalidNames) {
        Set<String> invalid = Set.of(invalidNames);
        return new ArtifactComboBox(
                List.of("A", "B", "C", "D"),
                n -> invalid.contains(n) ? new SimpleValidationFailure(n, "invalid") : null);
    }
}
