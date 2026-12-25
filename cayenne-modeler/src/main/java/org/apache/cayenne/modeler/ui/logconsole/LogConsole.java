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
package org.apache.cayenne.modeler.ui.logconsole;

import org.apache.cayenne.modeler.toolkit.Fonts;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.log.LogStore;
import org.apache.cayenne.modeler.toolkit.icon.IconFactory;
import org.apache.cayenne.modeler.toolkit.AppPanel;
import org.apache.cayenne.modeler.ui.dock.DockTool;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.JTextComponent;
import javax.swing.text.MutableAttributeSet;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.awt.geom.Rectangle2D;

/**
 * Modeler log console — a panel with a text area that shows the log messages collected in the {@link LogStore}. Shown
 * as the "Logs" tool of the main frame dock.
 */
public class LogConsole extends AppPanel implements DockTool {

    public static final String ID = "log";

    private static final MutableAttributeSet ERROR_STYLE;
    private static final MutableAttributeSet FATAL_STYLE;
    private static final MutableAttributeSet WARN_STYLE;
    private static final MutableAttributeSet INFO_STYLE;
    private static final MutableAttributeSet DEBUG_STYLE;

    static {
        ERROR_STYLE = new SimpleAttributeSet();
        StyleConstants.setForeground(ERROR_STYLE, Color.RED);

        FATAL_STYLE = new SimpleAttributeSet();
        StyleConstants.setForeground(FATAL_STYLE, Color.RED);
        StyleConstants.setBold(FATAL_STYLE, true);

        WARN_STYLE = new SimpleAttributeSet();
        StyleConstants.setForeground(WARN_STYLE, Color.RED.darker());

        INFO_STYLE = new SimpleAttributeSet();
        StyleConstants.setForeground(INFO_STYLE, new Color(32, 65, 150));

        DEBUG_STYLE = new SimpleAttributeSet();
        StyleConstants.setForeground(DEBUG_STYLE, Color.GRAY);
    }

    private final LogStore log;
    private final LogStore.Listener logListener;
    private final JTextComponent logView;
    private final JPanel toolbar;
    private final JButton clearButton;
    private final JMenuItem copyItem;
    private final JMenuItem clearItem;

    public LogConsole(Application app) {
        super(app);
        this.log = app.getLog();
        this.logListener = new LogListener();
        this.logView = new JTextPane();
        this.toolbar = new JPanel();
        this.clearButton = new JButton("Clear All");
        this.copyItem = new JMenuItem("Copy", IconFactory.buildIcon("icon-copy.png"));
        this.clearItem = new JMenuItem("Clear All");

        initLayout();
        initBindings();
    }

    private void initLayout() {
        setLayout(new BorderLayout());

        // shown by the dock in its header. Not a JToolBar, as FlatLaf draws the buttons of a toolbar flat, and the
        // Clear All button should look like a button
        toolbar.setOpaque(false);
        toolbar.setLayout(new BoxLayout(toolbar, BoxLayout.X_AXIS));

        clearButton.setToolTipText("Clear the log");
        clearButton.setFocusable(false);
        toolbar.add(clearButton);

        logView.setFont(Fonts.monospaced(Font.PLAIN, 12));
        logView.setEditable(false);

        // the shortcut itself is handled by the text component, here it is only a hint
        copyItem.setAccelerator(
                KeyStroke.getKeyStroke(KeyEvent.VK_C, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()));
        copyItem.setEnabled(false);

        JPopupMenu popup = new JPopupMenu();
        popup.add(copyItem);
        popup.addSeparator();
        popup.add(clearItem);
        logView.setComponentPopupMenu(popup);

        JScrollPane scrollPane = new JScrollPane(logView);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        add(scrollPane, BorderLayout.CENTER);
    }

    private void initBindings() {
        clearButton.addActionListener(e -> log.clear());
        clearItem.addActionListener(e -> log.clear());
        copyItem.addActionListener(e -> logView.copy());
        logView.addCaretListener(e -> copyItem.setEnabled(e.getDot() != e.getMark()));

        log.addListener(logListener).forEach(this::append);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Logs";
    }

    @Override
    public JComponent component() {
        return this;
    }

    @Override
    public JComponent toolbar() {
        return toolbar;
    }

    @Override
    public void closed() {
        log.removeListener(logListener);
    }

    /**
     * Opens the console in the main frame dock and scrolls it to the last message.
     */
    public static void showLatest(Application app) {
        LogConsole console = (LogConsole) app.getFrame().getDock().show(ID);

        // the text has no size until the dock is laid out
        SwingUtilities.invokeLater(console::scrollToEnd);
    }

    private void scrollToEnd() {
        try {
            Rectangle2D end = logView.modelToView2D(logView.getDocument().getLength());
            if (end != null) {
                logView.scrollRectToVisible(end.getBounds());
            }
        } catch (BadLocationException ignored) {
        }
    }

    private void append(LogStore.Message message) {
        Document doc = logView.getDocument();

        try {
            doc.insertString(doc.getLength(), message.text(), styleFor(message.level()));

            // moving the caret would drop the selection before the user has a chance to copy it
            if (logView.getSelectionStart() == logView.getSelectionEnd()) {
                logView.setCaretPosition(doc.getLength() - 1);
            }
        } catch (BadLocationException ignored) {
        }
    }

    private static AttributeSet styleFor(String level) {
        return switch (level) {
            case "ERROR" -> ERROR_STYLE;
            case "FATAL" -> FATAL_STYLE;
            case "WARN" -> WARN_STYLE;
            case "INFO" -> INFO_STYLE;
            default -> DEBUG_STYLE;
        };
    }

    // the messages may be logged in any thread
    private class LogListener implements LogStore.Listener {

        @Override
        public void messageAppended(LogStore.Message message) {
            SwingUtilities.invokeLater(() -> append(message));
        }

        @Override
        public void cleared() {
            SwingUtilities.invokeLater(() -> logView.setText(""));
        }
    }
}
