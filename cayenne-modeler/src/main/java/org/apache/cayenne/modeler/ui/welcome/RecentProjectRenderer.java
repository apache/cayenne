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
package org.apache.cayenne.modeler.ui.welcome;

import com.formdev.flatlaf.ui.FlatUIUtils;
import org.apache.cayenne.modeler.toolkit.Fonts;
import org.apache.cayenne.modeler.toolkit.RowBackgrounds;
import org.apache.cayenne.modeler.toolkit.buttons.GlyphButtons;

import javax.swing.*;
import java.awt.*;

/**
 * Paints a row of the recent projects list: a tile with the first letter of the project name, the name over the file
 * path, and the "×" button. The projects that are no longer on disk are gray.
 */
class RecentProjectRenderer extends JPanel implements ListCellRenderer<RecentProject> {

    private static final Color[] TILES = {
            new Color(0xFBE0DD),
            new Color(0xDCE8F7),
            new Color(0xDDF0E6),
            new Color(0xF3E8CF),
            new Color(0xE7E0F5),
            new Color(0xD9EEF2)
    };
    private static final Color MISSING_TILE = new Color(0xECECEC);
    private static final Color MISSING_TEXT = new Color(0x707070);

    private static final int PADDING = 10;
    private static final int GAP = 12;
    private static final int TILE_SIZE = 34;
    private static final int ARC = 14;

    private RecentProject project;
    private Color rowBackground;
    private boolean hover;
    private boolean hoverRemove;

    RecentProjectRenderer() {
        setOpaque(false);
    }

    @Override
    public Component getListCellRendererComponent(
            JList<? extends RecentProject> list,
            RecentProject project,
            int index,
            boolean isSelected,
            boolean cellHasFocus) {

        RecentProjectList projects = (RecentProjectList) list;
        this.project = project;
        this.hover = projects.isHover(index);
        this.hoverRemove = projects.isHoverRemove(index);
        this.rowBackground = isSelected ? RowBackgrounds.tinted(0.15) : hover ? RowBackgrounds.tinted(0.06) : null;

        setFont(list.getFont());
        getAccessibleContext().setAccessibleName(
                project.exists() ? project.name() : project.name() + ", not found");
        return this;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            FlatUIUtils.setRenderingHints(g2);

            if (rowBackground != null) {
                g2.setColor(rowBackground);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), ARC, ARC);
            }

            Rectangle remove = RecentProjectList.removeBounds(getWidth());
            int textX = PADDING + TILE_SIZE + GAP;

            paintTile(g2);
            paintText(g2, textX, remove.x - GAP - textX);
            paintRemove(g2, remove);
        } finally {
            g2.dispose();
        }
    }

    private void paintTile(Graphics2D g2) {
        int y = (getHeight() - TILE_SIZE) / 2;

        // the color goes by the path, so that a project keeps it when the order of the list changes
        g2.setColor(project.exists() ? tileColor(project) : MISSING_TILE);
        g2.fillRoundRect(PADDING, y, TILE_SIZE, TILE_SIZE, ARC, ARC);

        String letter = project.name().substring(0, project.name().offsetByCodePoints(0, 1)).toUpperCase();
        g2.setColor(project.exists() ? getForeground() : MISSING_TEXT);
        g2.setFont(getFont().deriveFont(Font.BOLD, getFont().getSize2D() + 3));
        FontMetrics fm = g2.getFontMetrics();
        FlatUIUtils.drawString(this, g2, letter,
                PADDING + (TILE_SIZE - fm.stringWidth(letter)) / 2,
                y + (TILE_SIZE - fm.getHeight()) / 2 + fm.getAscent());
    }

    private static Color tileColor(RecentProject project) {
        // String hash codes of similar paths have similar remainders, so mix the bits first to get all the colors
        int hash = project.file().getPath().hashCode() * 0x9E3779B9;
        return TILES[(hash >>> 16) % TILES.length];
    }

    private void paintText(Graphics2D g2, int x, int width) {
        Font nameFont = getFont().deriveFont(Font.BOLD, getFont().getSize2D() + 1);
        Font pathFont = Fonts.monospacedBeside(this, Font.PLAIN);
        FontMetrics nameMetrics = g2.getFontMetrics(nameFont);
        FontMetrics pathMetrics = g2.getFontMetrics(pathFont);

        int y = (getHeight() - nameMetrics.getHeight() - pathMetrics.getHeight()) / 2;
        int nameY = y + nameMetrics.getAscent();

        g2.setFont(nameFont);
        g2.setColor(project.exists() ? getForeground() : MISSING_TEXT);
        String name = truncateStart(project.name(), nameMetrics, width);
        FlatUIUtils.drawString(this, g2, name, x, nameY);

        if (!project.exists()) {
            g2.setFont(getFont().deriveFont(getFont().getSize2D() - 1));
            FlatUIUtils.drawString(this, g2, "not found", x + nameMetrics.stringWidth(name) + 8, nameY);
        }

        g2.setFont(pathFont);
        g2.setColor(project.exists() ? WelcomeScreen.SECONDARY_TEXT : MISSING_TEXT);
        FlatUIUtils.drawString(this, g2,
                truncateStart(project.displayPath(), pathMetrics, width),
                x,
                y + nameMetrics.getHeight() + pathMetrics.getAscent());
    }

    private void paintRemove(Graphics2D g2, Rectangle bounds) {
        if (hoverRemove) {
            g2.setColor(RowBackgrounds.tinted(0.2));
            g2.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, 8, 8);
        }

        g2.setColor(hoverRemove ? getForeground() : hover ? new Color(0x4A4A4A) : new Color(0x8A8A8A));
        g2.setFont(getFont().deriveFont(getFont().getSize2D() + 3));
        FontMetrics fm = g2.getFontMetrics();
        FlatUIUtils.drawString(this, g2, GlyphButtons.CLOSE,
                bounds.x + (bounds.width - fm.stringWidth(GlyphButtons.CLOSE)) / 2,
                bounds.y + (bounds.height - fm.getHeight()) / 2 + fm.getAscent());
    }

    // the end of a path tells more than its start
    private static String truncateStart(String text, FontMetrics fm, int width) {
        if (fm.stringWidth(text) <= width) {
            return text;
        }

        int start = 1;
        while (start < text.length() && fm.stringWidth("…" + text.substring(start)) > width) {
            start++;
        }
        return "…" + text.substring(start);
    }
}
