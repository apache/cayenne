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

import com.formdev.flatlaf.FlatLightLaf;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ToastTest {

    private static LookAndFeel originalLookAndFeel;

    private JLayeredPane layeredPane;
    private JPanel anchor;
    private Toast toast;

    @BeforeAll
    public static void installLookAndFeel() throws UnsupportedLookAndFeelException {
        originalLookAndFeel = UIManager.getLookAndFeel();
        UIManager.setLookAndFeel(new FlatLightLaf());
    }

    @AfterAll
    public static void restoreLookAndFeel() throws UnsupportedLookAndFeelException {
        UIManager.setLookAndFeel(originalLookAndFeel);
    }

    @BeforeEach
    public void before() {
        layeredPane = new JLayeredPane();
        layeredPane.setSize(800, 600);
        anchor = new JPanel();
        anchor.setBounds(0, 40, 800, 560);
        layeredPane.add(anchor);
        toast = new Toast(layeredPane);
    }

    @Test
    public void showSuccess() throws Exception {
        SwingUtilities.invokeAndWait(() -> toast.showSuccess(anchor, "Done", "“map”"));

        assertTrue(toast.isShowingMessage());
        assertSame(layeredPane, toast.getParent());
        assertCorner(800, 600);
    }

    @Test
    public void showSuccess_AnchorResized() throws Exception {
        SwingUtilities.invokeAndWait(() -> toast.showSuccess(anchor, "Done", "“map”"));

        // same as opening the dock
        SwingUtilities.invokeAndWait(() -> anchor.setSize(800, 300));
        SwingUtilities.invokeAndWait(() -> {
        });

        assertCorner(800, 340);
    }

    @Test
    public void showSuccess_LongDetail() throws Exception {
        SwingUtilities.invokeAndWait(() -> toast.showSuccess(anchor, "Done", "a long name ".repeat(100)));

        assertEquals(Toast.MARGIN, toast.getX());
        assertCorner(800, 600);
    }

    @Test
    public void closeButton() throws Exception {
        SwingUtilities.invokeAndWait(() -> toast.showSuccess(anchor, "Done", "“map”"));
        SwingUtilities.invokeAndWait(() -> toast.closeButton().doClick(0));

        assertFalse(toast.isShowingMessage());
        assertEquals(1, layeredPane.getComponentCount());
        assertEquals(0, anchor.getComponentListeners().length);
    }

    private void assertCorner(int x, int y) {
        assertEquals(x - Toast.MARGIN, toast.getX() + toast.getWidth());
        assertEquals(y - Toast.MARGIN, toast.getY() + toast.getHeight());
    }
}
