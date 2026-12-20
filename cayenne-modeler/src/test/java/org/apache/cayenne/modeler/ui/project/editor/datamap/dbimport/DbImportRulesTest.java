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

import java.util.List;
import java.util.regex.Pattern;

import org.apache.cayenne.project.dbimport.Catalog;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.project.dbimport.ExcludeTable;
import org.apache.cayenne.project.dbimport.FilterContainer;
import org.apache.cayenne.project.dbimport.IncludeColumn;
import org.apache.cayenne.project.dbimport.IncludeTable;
import org.apache.cayenne.project.dbimport.PatternParam;
import org.apache.cayenne.project.dbimport.Schema;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DbImportRulesTest {

    @Test
    public void addAndRemove() {
        DbImport dbImport = new DbImport();
        PatternParam a1 = DbImportRules.add(dbImport, RuleKind.INCLUDE_TABLE, "a");
        PatternParam a2 = DbImportRules.add(dbImport, RuleKind.INCLUDE_TABLE, "a");
        assertEquals(2, dbImport.getIncludeTables().size());

        // rules with the same pattern are told apart by identity
        DbImportRules.remove(dbImport, a2);
        assertEquals(1, dbImport.getIncludeTables().size());
        assertSame(a1, dbImport.getIncludeTables().get(0));
    }

    @Test
    public void nested() {
        DbImport dbImport = new DbImport();
        Schema schema = (Schema) DbImportRules.container(dbImport, null, "s1");
        IncludeTable table = (IncludeTable) DbImportRules.add(schema, RuleKind.INCLUDE_TABLE, "t.*");
        PatternParam column = DbImportRules.add(table, RuleKind.INCLUDE_COLUMN, "id");

        assertSame(column, table.getIncludeColumns().get(0));
        DbImportRules.Location location = DbImportRules.locate(dbImport, column);
        assertSame(table, location.owner());
        assertEquals(RuleKind.INCLUDE_COLUMN, location.kind());

        DbImportRules.remove(dbImport, column);
        assertTrue(table.getIncludeColumns().isEmpty());
    }

    @Test
    public void flip() {
        DbImport dbImport = new DbImport();
        PatternParam include = DbImportRules.add(dbImport, RuleKind.INCLUDE_TABLE, "a.*");

        PatternParam exclude = DbImportRules.flip(dbImport, include);
        assertInstanceOf(ExcludeTable.class, exclude);
        assertEquals("a.*", exclude.getPattern());
        assertTrue(dbImport.getIncludeTables().isEmpty());

        PatternParam back = DbImportRules.flip(dbImport, exclude);
        assertInstanceOf(IncludeTable.class, back);
        assertTrue(dbImport.getExcludeTables().isEmpty());
    }

    @Test
    public void noFlipWithNestedRules() {
        DbImport dbImport = new DbImport();
        IncludeTable include = (IncludeTable) DbImportRules.add(dbImport, RuleKind.INCLUDE_TABLE, "a.*");
        include.addIncludeColumn(new IncludeColumn("id"));

        assertFalse(DbImportRules.canFlip(include));
        assertSame(include, DbImportRules.flip(dbImport, include));
        assertSame(include, dbImport.getIncludeTables().get(0));
    }

    @Test
    public void containers() {
        DbImport dbImport = new DbImport();
        assertSame(dbImport, DbImportRules.container(dbImport, null, null));
        assertFalse(DbImportRules.isListed(dbImport, "c1", null));

        FilterContainer s1 = DbImportRules.container(dbImport, "c1", "s1");
        assertSame(s1, DbImportRules.container(dbImport, "c1", "s1"));
        assertTrue(DbImportRules.isListed(dbImport, "c1", null));
        assertTrue(DbImportRules.isListed(dbImport, "c1", "s1"));
        assertFalse(DbImportRules.isListed(dbImport, "c1", "s2"));

        Catalog c1 = dbImport.getCatalogs().get(0);
        DbImportRules.removeContainer(dbImport, s1);
        assertTrue(c1.getSchemas().isEmpty());
        DbImportRules.removeContainer(dbImport, c1);
        assertTrue(dbImport.getCatalogs().isEmpty());
    }

    @Test
    public void narrowestContainer() {
        DbImport dbImport = new DbImport();
        assertSame(dbImport, DbImportRules.narrowestContainer(dbImport, "c1", "s1"));

        FilterContainer c1 = DbImportRules.container(dbImport, "c1", null);
        assertSame(c1, DbImportRules.narrowestContainer(dbImport, "c1", "s1"));
        assertSame(dbImport, DbImportRules.narrowestContainer(dbImport, "c2", "s1"));

        FilterContainer s1 = DbImportRules.container(dbImport, "c1", "s1");
        assertSame(s1, DbImportRules.narrowestContainer(dbImport, "c1", "s1"));
        assertSame(c1, DbImportRules.narrowestContainer(dbImport, "c1", "s2"));

        FilterContainer topLevel = DbImportRules.container(dbImport, null, "s3");
        assertSame(topLevel, DbImportRules.narrowestContainer(dbImport, "c2", "s3"));
    }

    @Test
    public void sort() {
        DbImport dbImport = new DbImport();
        DbImportRules.add(dbImport, RuleKind.INCLUDE_TABLE, "b");
        assertFalse(DbImportRules.canSort(dbImport));

        DbImportRules.add(dbImport, RuleKind.INCLUDE_TABLE, "C");
        DbImportRules.add(dbImport, RuleKind.INCLUDE_TABLE, "a");
        DbImportRules.add(dbImport, RuleKind.EXCLUDE_TABLE, "z");
        assertTrue(DbImportRules.canSort(dbImport));

        DbImportRules.sort(dbImport);
        List<String> patterns = dbImport.getIncludeTables().stream().map(PatternParam::getPattern).toList();
        assertEquals(List.of("a", "b", "C"), patterns);
        assertEquals("z", dbImport.getExcludeTables().get(0).getPattern());

        // sorted already, so sorted the other way
        DbImportRules.sort(dbImport);
        patterns = dbImport.getIncludeTables().stream().map(PatternParam::getPattern).toList();
        assertEquals(List.of("C", "b", "a"), patterns);
    }

    @Test
    public void sortContainers() {
        DbImport dbImport = new DbImport();
        dbImport.getCatalogs().add(new Catalog("nhldb"));
        dbImport.getCatalogs().add(new Catalog("ARCHIVE"));
        dbImport.getSchemas().add(new Schema("s1"));
        assertTrue(DbImportRules.canSort(dbImport));

        DbImportRules.sort(dbImport);
        List<String> names = dbImport.getCatalogs().stream().map(Catalog::getName).toList();
        assertEquals(List.of("ARCHIVE", "nhldb"), names);

        DbImportRules.sort(dbImport);
        names = dbImport.getCatalogs().stream().map(Catalog::getName).toList();
        assertEquals(List.of("nhldb", "ARCHIVE"), names);
    }

    @Test
    public void sortNested() {
        IncludeTable table = new IncludeTable("t");
        DbImportRules.add(table, RuleKind.EXCLUDE_COLUMN, "y");
        DbImportRules.add(table, RuleKind.EXCLUDE_COLUMN, "x");
        assertTrue(DbImportRules.canSort(table));

        DbImportRules.sort(table);
        assertEquals(List.of("x", "y"), table.getExcludeColumns().stream().map(PatternParam::getPattern).toList());
    }

    @Test
    public void locateMissing() {
        assertNull(DbImportRules.locate(new DbImport(), new IncludeTable("a")));
    }

    @Test
    public void literal() {
        assertEquals("ARTIST", DbImportTab.literal("ARTIST"));
        assertEquals("A_B\\$C\\.D", DbImportTab.literal("A_B$C.D"));
        assertTrue(Pattern.compile(DbImportTab.literal("X(1)+[2]")).matcher("X(1)+[2]").matches());
    }
}
