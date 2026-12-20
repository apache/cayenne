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
package org.apache.cayenne.dbsync.reverse.filters;

import java.util.List;

import org.apache.cayenne.dbsync.reverse.filters.FilterDecision.Outcome;
import org.apache.cayenne.dbsync.reverse.filters.FilterDecision.Reason;
import org.apache.cayenne.project.dbimport.Catalog;
import org.apache.cayenne.project.dbimport.DbImport;
import org.apache.cayenne.project.dbimport.ExcludeColumn;
import org.apache.cayenne.project.dbimport.ExcludeTable;
import org.apache.cayenne.project.dbimport.IncludeColumn;
import org.apache.cayenne.project.dbimport.IncludeProcedure;
import org.apache.cayenne.project.dbimport.IncludeTable;
import org.apache.cayenne.project.dbimport.PatternParam;
import org.apache.cayenne.project.dbimport.Schema;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class FiltersConfigDecideTest {

    private static void assertDecision(Outcome outcome, Reason reason, FilterDecision decision) {
        assertEquals(outcome, decision.outcome());
        assertEquals(reason, decision.reason());
    }

    @Test
    public void buildLeavesConfigUnchanged() throws Exception {
        DbImport dbImport = new DbImport();
        dbImport.addExcludeTable(new ExcludeTable("TMP_.*"));
        dbImport.addExcludeColumn(new ExcludeColumn(".*_OLD"));
        Catalog catalog = new Catalog("C1");
        catalog.addIncludeTable(new IncludeTable("A"));
        catalog.addSchema(new Schema("S1"));
        dbImport.addCatalog(catalog);

        String before = dbImport.toString();
        new FiltersConfigBuilder(dbImport).build();
        assertEquals(before, dbImport.toString());
    }

    @Test
    public void catalogsAndSchemas() throws Exception {
        DbImport dbImport = new DbImport();
        Catalog c1 = new Catalog("C1");
        c1.addSchema(new Schema("S1"));
        dbImport.addCatalog(c1);
        dbImport.addCatalog(new Catalog("C2"));

        FiltersConfig config = new FiltersConfigBuilder(dbImport).build();

        assertDecision(Outcome.INCLUDED, Reason.LISTED, config.decideCatalog("C1"));
        assertDecision(Outcome.IGNORED, Reason.CATALOG_NOT_LISTED, config.decideCatalog("C3"));

        assertDecision(Outcome.INCLUDED, Reason.LISTED, config.decideSchema("C1", "S1"));
        assertDecision(Outcome.IGNORED, Reason.SCHEMA_NOT_LISTED, config.decideSchema("C1", "S2"));
        assertDecision(Outcome.IGNORED, Reason.CATALOG_NOT_LISTED, config.decideSchema("C3", "S1"));

        // C2 lists no schemas, so all of them are in scope
        assertDecision(Outcome.INCLUDED, Reason.DEFAULT, config.decideSchema("C2", "ANY"));

        // the tables of a schema out of scope get the schema's decision
        assertDecision(Outcome.IGNORED, Reason.SCHEMA_NOT_LISTED, config.decideTable("C1", "S2", "T"));
    }

    @Test
    public void tablesAtEachLevel() throws Exception {
        DbImport dbImport = new DbImport();
        ExcludeTable tmp = new ExcludeTable("TMP_.*");
        dbImport.addExcludeTable(tmp);

        Catalog c1 = new Catalog("C1");
        Schema s1 = new Schema("S1");
        IncludeTable orders = new IncludeTable("ORDER.*");
        s1.addIncludeTable(orders);
        s1.addIncludeTable(new IncludeTable("CUSTOMER"));
        c1.addSchema(s1);
        c1.addSchema(new Schema("S2"));
        dbImport.addCatalog(c1);

        Catalog c2 = new Catalog("C2");
        IncludeTable employee = new IncludeTable("EMPLOYEE");
        c2.addIncludeTable(employee);
        dbImport.addCatalog(c2);

        FiltersConfig config = new FiltersConfigBuilder(dbImport).build();

        FilterDecision ordersDecision = config.decideTable("C1", "S1", "ORDERS");
        assertDecision(Outcome.INCLUDED, Reason.RULE, ordersDecision);
        assertSame(orders, ordersDecision.rule().rule());
        assertSame(s1, ordersDecision.rule().container());
        assertNull(ordersDecision.rule().parent());

        // full-name, case-insensitive matching
        assertDecision(Outcome.INCLUDED, Reason.RULE, config.decideTable("C1", "S1", "order_line"));
        assertDecision(Outcome.IGNORED, Reason.NO_INCLUDE_MATCHED, config.decideTable("C1", "S1", "MY_ORDERS"));

        // no table includes in S2: all tables, minus the global exclude
        assertDecision(Outcome.INCLUDED, Reason.DEFAULT, config.decideTable("C1", "S2", "ORDERS_2019"));
        FilterDecision tmpDecision = config.decideTable("C1", "S2", "TMP_ARCHIVE");
        assertDecision(Outcome.EXCLUDED, Reason.RULE, tmpDecision);
        assertSame(tmp, tmpDecision.rule().rule());
        assertSame(dbImport, tmpDecision.rule().container());

        FilterDecision employeeDecision = config.decideTable("C2", null, "EMPLOYEE");
        assertDecision(Outcome.INCLUDED, Reason.RULE, employeeDecision);
        assertSame(employee, employeeDecision.rule().rule());
        assertSame(c2, employeeDecision.rule().container());
        assertDecision(Outcome.IGNORED, Reason.NO_INCLUDE_MATCHED, config.decideTable("C2", null, "SALARY"));
    }

    @Test
    public void decisionsAgreeWithTheImport() throws Exception {
        DbImport dbImport = new DbImport();
        dbImport.addExcludeTable(new ExcludeTable("TMP_.*"));
        Schema schema = new Schema("S1");
        schema.addIncludeTable(new IncludeTable("A.*"));
        schema.addIncludeTable(new IncludeTable("TMP_A"));
        schema.addExcludeColumn(new ExcludeColumn("X"));
        dbImport.addSchema(schema);

        FiltersConfig config = new FiltersConfigBuilder(dbImport).build();
        TableFilter tableFilter = config.tableFilter(null, "S1");

        for (String table : List.of("A", "AB", "B", "TMP_A", "tmp_x", "a")) {
            assertEquals(tableFilter.isIncludeTable(table),
                    config.decideTable(null, "S1", table).outcome() == Outcome.INCLUDED, table);
        }

        PatternFilter columnFilter = tableFilter.getIncludeTableColumnFilter("AB");
        for (String column : List.of("X", "x", "Y")) {
            assertEquals(columnFilter.isIncluded(column),
                    config.decideColumn(null, "S1", "AB", column).outcome() == Outcome.INCLUDED, column);
        }
    }

    @Test
    public void columns() throws Exception {
        DbImport dbImport = new DbImport();
        Catalog catalog = new Catalog("C1");
        ExcludeColumn rowVersion = new ExcludeColumn("ROWVERSION");
        catalog.addExcludeColumn(rowVersion);

        Schema schema = new Schema("S1");
        IncludeTable customer = new IncludeTable("CUSTOMER");
        ExcludeColumn legacyId = new ExcludeColumn("LEGACY_ID");
        customer.addExcludeColumn(legacyId);
        schema.addIncludeTable(customer);
        catalog.addSchema(schema);
        dbImport.addCatalog(catalog);

        FiltersConfig config = new FiltersConfigBuilder(dbImport).build();

        FilterDecision nested = config.decideColumn("C1", "S1", "CUSTOMER", "LEGACY_ID");
        assertDecision(Outcome.EXCLUDED, Reason.RULE, nested);
        assertSame(legacyId, nested.rule().rule());
        assertSame(customer, nested.rule().parent());
        assertSame(schema, nested.rule().container());

        FilterDecision fromCatalog = config.decideColumn("C1", "S1", "CUSTOMER", "ROWVERSION");
        assertDecision(Outcome.EXCLUDED, Reason.RULE, fromCatalog);
        assertSame(rowVersion, fromCatalog.rule().rule());
        assertSame(catalog, fromCatalog.rule().container());
        assertNull(fromCatalog.rule().parent());

        assertDecision(Outcome.INCLUDED, Reason.DEFAULT, config.decideColumn("C1", "S1", "CUSTOMER", "ID"));
        assertDecision(Outcome.IGNORED, Reason.TABLE_NOT_INCLUDED, config.decideColumn("C1", "S1", "INVOICE", "ID"));
    }

    @Test
    public void columnRules() throws Exception {
        DbImport dbImport = new DbImport();
        Catalog catalog = new Catalog("C1");
        ExcludeColumn rowVersion = new ExcludeColumn("ROWVERSION");
        catalog.addExcludeColumn(rowVersion);

        Schema schema = new Schema("S1");
        IncludeTable customer = new IncludeTable("CUSTOMER");
        IncludeColumn name = new IncludeColumn("NAME");
        customer.addIncludeColumn(name);
        schema.addIncludeTable(customer);
        schema.addIncludeTable(new IncludeTable("INVOICE"));
        catalog.addSchema(schema);
        dbImport.addCatalog(catalog);

        FiltersConfig config = new FiltersConfigBuilder(dbImport).build();

        List<PatternParam> customerRules = config.columnRules("C1", "S1", "CUSTOMER").stream()
                .map(FilterRule::rule)
                .toList();
        assertEquals(2, customerRules.size());
        assertTrue(customerRules.contains(name));
        assertTrue(customerRules.contains(rowVersion));

        List<FilterRule> invoiceRules = config.columnRules("C1", "S1", "INVOICE");
        assertEquals(1, invoiceRules.size());
        assertSame(rowVersion, invoiceRules.get(0).rule());

        assertTrue(config.columnRules("C1", "S1", "ORDERS").isEmpty());
    }

    @Test
    public void procedureIncludesTurnOffTables() throws Exception {
        DbImport dbImport = new DbImport();
        Schema schema = new Schema("S1");
        IncludeProcedure cancel = new IncludeProcedure("CANCEL_.*");
        schema.addIncludeProcedure(cancel);
        dbImport.addSchema(schema);

        FiltersConfig config = new FiltersConfigBuilder(dbImport).build();

        assertDecision(Outcome.IGNORED, Reason.PROCEDURES_ONLY, config.decideTable(null, "S1", "ORDERS"));

        FilterDecision procedure = config.decideProcedure(null, "S1", "CANCEL_ORDER");
        assertDecision(Outcome.INCLUDED, Reason.RULE, procedure);
        assertSame(cancel, procedure.rule().rule());
        assertDecision(Outcome.IGNORED, Reason.NO_INCLUDE_MATCHED, config.decideProcedure(null, "S1", "RECALC"));
    }

    @Test
    public void matchesListEveryMatchingRule() throws Exception {
        DbImport dbImport = new DbImport();
        Schema schema = new Schema("S1");
        IncludeTable a1 = new IncludeTable("A.*");
        IncludeTable a2 = new IncludeTable("AB");
        ExcludeTable exclude = new ExcludeTable(".*B");
        schema.addIncludeTable(a1);
        schema.addIncludeTable(a2);
        schema.addExcludeTable(exclude);
        dbImport.addSchema(schema);

        FilterDecision decision = new FiltersConfigBuilder(dbImport).build().decideTable(null, "S1", "AB");

        assertDecision(Outcome.EXCLUDED, Reason.RULE, decision);
        assertSame(exclude, decision.rule().rule());
        assertEquals(3, decision.matches().size());
        assertSame(a1, decision.matches().get(0).rule());
        assertSame(a2, decision.matches().get(1).rule());
        assertSame(exclude, decision.matches().get(2).rule());
    }

    @Test
    public void rulesWithTheSameTextStayApart() throws Exception {
        DbImport dbImport = new DbImport();
        ExcludeColumn global = new ExcludeColumn("X");
        dbImport.addExcludeColumn(global);
        Schema schema = new Schema("S1");
        ExcludeColumn local = new ExcludeColumn("X");
        schema.addExcludeColumn(local);
        dbImport.addSchema(schema);

        FilterDecision decision = new FiltersConfigBuilder(dbImport).build().decideColumn(null, "S1", "T", "X");

        assertDecision(Outcome.EXCLUDED, Reason.RULE, decision);
        assertSame(global, decision.rule().rule());
        assertEquals(2, decision.matches().size());
        assertSame(global, decision.matches().get(0).rule());
        assertSame(local, decision.matches().get(1).rule());
    }

    @Test
    public void schemaColumnRulesSkipInheritedTableIncludes() throws Exception {
        DbImport dbImport = new DbImport();
        Catalog catalog = new Catalog("C1");
        catalog.addIncludeTable(new IncludeTable("T"));
        Schema schema = new Schema("S1");
        schema.addExcludeColumn(new ExcludeColumn("X"));
        catalog.addSchema(schema);
        dbImport.addCatalog(catalog);

        // existing behavior: a schema-level column rule only applies to the schema's own table includes
        FiltersConfig config = new FiltersConfigBuilder(dbImport).build();
        assertDecision(Outcome.INCLUDED, Reason.DEFAULT, config.decideColumn("C1", "S1", "T", "X"));
    }

    @Test
    public void topLevelSchemasSkipCatalogRules() throws Exception {
        DbImport dbImport = new DbImport();
        Catalog catalog = new Catalog("C1");
        catalog.addExcludeTable(new ExcludeTable("T"));
        dbImport.addCatalog(catalog);
        dbImport.addSchema(new Schema("S1"));

        // existing behavior: a schema listed at the top level doesn't get the rules of the catalogs
        FiltersConfig config = new FiltersConfigBuilder(dbImport).build();
        assertDecision(Outcome.INCLUDED, Reason.DEFAULT, config.decideTable("C1", "S1", "T"));
    }

    @Test
    public void filtersBuiltInCode() {
        FiltersConfig config = FiltersConfig.create(null, null, TableFilter.include("A.*"),
                PatternFilter.INCLUDE_NOTHING);

        FilterDecision table = config.decideTable("X", "Y", "AB");
        assertDecision(Outcome.INCLUDED, Reason.RULE, table);
        assertNull(table.rule());
        assertEquals(0, table.matches().size());

        assertDecision(Outcome.IGNORED, Reason.NO_INCLUDE_MATCHED, config.decideProcedure("X", "Y", "P"));
    }
}
