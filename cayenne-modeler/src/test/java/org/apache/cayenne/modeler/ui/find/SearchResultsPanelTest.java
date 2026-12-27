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

package org.apache.cayenne.modeler.ui.find;

import com.formdev.flatlaf.FlatLightLaf;
import org.apache.cayenne.di.DIBootstrap;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.CliArgs;
import org.apache.cayenne.modeler.EventDispatchThreadExtension;
import org.apache.cayenne.modeler.platform.UIInitializer;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.rows.ObjectRow;
import org.apache.cayenne.modeler.toolkit.rows.ObjectRowList;
import org.apache.cayenne.modeler.toolkit.rows.RowListMouse;
import org.apache.cayenne.project.Project;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(EventDispatchThreadExtension.class)
public class SearchResultsPanelTest {

    private static LookAndFeel originalLookAndFeel;

    private Project project;
    private DbEntity artistTable;
    private List<Object> visited;
    private SearchResultsPanel panel;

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
        project = new Project();

        DataMap map = new DataMap("gallery");
        project.getDataMaps().add(map);

        artistTable = new DbEntity("ARTIST");
        artistTable.setSchema("museum");
        DbAttribute tableName = new DbAttribute("NAME", Types.VARCHAR, artistTable);
        tableName.setMaxLength(100);
        artistTable.addAttribute(tableName);
        map.addDbEntity(artistTable);

        DbEntity painting = new DbEntity("PAINTING");
        DbRelationship toArtist = new DbRelationship("artist");
        toArtist.setSourceEntity(painting);
        toArtist.setTargetEntityName("ARTIST");
        painting.addRelationship(toArtist);
        map.addDbEntity(painting);

        ObjEntity artist = new ObjEntity("Artist");
        artist.setDbEntityName("ARTIST");
        ObjAttribute name = new ObjAttribute("name", "java.lang.String", artist);
        name.setDbAttributePath("NAME");
        artist.addAttribute(name);
        map.addObjEntity(artist);

        DataMap other = new DataMap("archive");
        other.addEmbeddable(new Embeddable("org.example.ArtistInfo"));
        project.getDataMaps().add(other);

        visited = new ArrayList<>();
        Application app = new Application(DIBootstrap.createInjector(binder -> {
        }), new UIInitializer() {
        }, CliArgs.parse(new String[0]));
        panel = new SearchResultsPanel(app, new ProjectSession(app)) {
            @Override
            void navigateTo(Object object) {
                visited.add(object);
            }
        };
    }

    @Test
    public void showResults() {
        search("artist");
        assertEquals("4 results for “artist”", panel.status());
        assertEquals(List.of(
                "archive -",
                "  org.example.ArtistInfo",
                "gallery -",
                "  Artist ARTIST",
                "  ARTIST museum",
                "  PAINTING -",
                "    artist → ARTIST"), rows());
    }

    @Test
    public void showResults_Members() {
        search("name");
        assertEquals(List.of(
                "gallery -",
                "  Artist -",
                "    name String  NAME",
                "  ARTIST -",
                "    NAME VARCHAR(100)"), rows());
    }

    @Test
    public void showResults_Schema() {
        search("museum");
        assertEquals("1 result for “museum”", panel.status());
        assertEquals(List.of("gallery -", "  ARTIST museum"), rows());
    }

    @Test
    public void showResults_InvalidRegex() {
        search("(art");
        assertEquals("", panel.status());
        assertEquals(List.of(), rows());
    }

    @Test
    public void click() {
        search("museum");
        press(100, 1);
        press(390, 1);
        assertEquals(List.of(artistTable, artistTable), visited);

        // below the last row
        press(100, 5);
        assertEquals(2, visited.size());
    }

    @Test
    public void clickOnArrow() {
        search("name");
        press(12, 0);
        assertEquals(List.of("gallery -"), rows());
        press(12, 0);
        assertEquals(5, rows().size());
        assertEquals(List.of(), visited);
    }

    @Test
    public void collapse() {
        search("name");
        panel.rowList().setSelectedIndex(0);
        press("collapse");
        assertEquals(List.of("gallery -"), rows());
        press("expand");
        assertEquals(5, rows().size());
    }

    private void search(String text) {
        panel.showResults(text, new ProjectSearch(text).find(project));
    }

    // the rows, indented by the level. The parents that are not found themselves are marked with "-"
    private List<String> rows() {
        List<String> rows = new ArrayList<>();
        for (ObjectRow row : panel.rowList().getRows()) {
            rows.add("  ".repeat(row.level())
                    + (row.name() + " " + (row.text() != null ? row.text() : "-")).stripTrailing());
        }
        return rows;
    }

    private void press(int x, int row) {
        ObjectRowList list = panel.rowList();
        list.setSize(400, 200);
        RowListMouse.press(list, row, x);
    }

    private void press(String action) {
        panel.rowList().getActionMap().get(action).actionPerformed(null);
    }
}
