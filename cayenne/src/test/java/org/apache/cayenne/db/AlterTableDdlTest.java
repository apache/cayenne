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

package org.apache.cayenne.db;

import org.apache.cayenne.db.db2.DB2DDLGenerator;
import org.apache.cayenne.db.derby.DerbyDDLGenerator;
import org.apache.cayenne.db.firebird.FirebirdDDLGenerator;
import org.apache.cayenne.db.generic.GenericDDLGenerator;
import org.apache.cayenne.db.mysql.MySQLDDLGenerator;
import org.apache.cayenne.db.postgres.PostgresDDLGenerator;
import org.apache.cayenne.db.sybase.SybaseDDLGenerator;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.unit.CompiledTables;
import org.junit.jupiter.api.Test;

import java.sql.Types;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class AlterTableDdlTest {

    private static final GenericDDLGenerator GENERIC = new GenericDDLGenerator(new IdentifierQuotes("\"", "\""));

    // a table "T" with an INTEGER PK "ID", a mandatory "NAME" VARCHAR(100) and a generated INTEGER "G"
    private static CompiledTable table(boolean quoting) {
        DbAttribute id = new DbAttribute("ID", Types.INTEGER, null);
        id.setPrimaryKey(true);
        id.setMandatory(true);

        DbAttribute name = new DbAttribute("NAME", Types.VARCHAR, null);
        name.setMaxLength(100);
        name.setMandatory(true);

        DbAttribute g = new DbAttribute("G", Types.INTEGER, null);
        g.setGenerated(true);

        DbEntity entity = new DbEntity("T");
        entity.addAttribute(id);
        entity.addAttribute(name);
        entity.addAttribute(g);

        DataMap map = new DataMap("M");
        map.setQuotingSQLIdentifiers(quoting);
        map.addDbEntity(entity);
        return CompiledTables.compile(map).table("T");
    }

    private static CompiledColumn varchar(int maxLength) {
        DbAttribute name = new DbAttribute("NAME", Types.VARCHAR, null);
        name.setMaxLength(maxLength);

        DbEntity entity = new DbEntity("T");
        entity.addAttribute(name);
        return AdhocTables.compile(entity).column("NAME");
    }

    @Test
    public void generic() {
        CompiledTable t = table(false);

        assertEquals(List.of("ALTER TABLE T ADD COLUMN NAME VARCHAR(100)"),
                GENERIC.modifyTableAddColumn(t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T DROP COLUMN X"), GENERIC.modifyTableDropColumn(t, "X"));
        assertEquals(List.of("ALTER TABLE T ALTER NAME TYPE VARCHAR(100)"),
                GENERIC.modifyColumnType(t.column("G"), t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN NAME SET NOT NULL"),
                GENERIC.modifyColumnNullable(t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN G DROP NOT NULL"),
                GENERIC.modifyColumnNullable(t.column("G")));
        assertEquals(List.of("ALTER TABLE T ADD PRIMARY KEY (ID)"), GENERIC.modifyTableAddPrimaryKey(t));
        assertEquals(List.of("ALTER TABLE T DROP CONSTRAINT PK1"), GENERIC.modifyTableDropPrimaryKey(t, "PK1"));
        assertEquals(List.of(), GENERIC.modifyTableDropPrimaryKey(t, null));
        assertEquals(List.of("ALTER TABLE T DROP CONSTRAINT FK1"), GENERIC.modifyTableDropFkConstraint(t, "FK1"));
        assertEquals(List.of(), GENERIC.modifyColumnGenerated(t.column("G")));
        assertEquals(List.of(), GENERIC.modifyColumnGenerated(t.column("ID")));
    }

    @Test
    public void genericQuoted() {
        CompiledTable t = table(true);

        assertEquals(List.of("ALTER TABLE \"T\" DROP COLUMN \"X\""), GENERIC.modifyTableDropColumn(t, "X"));
        assertEquals(List.of("ALTER TABLE \"T\" ADD PRIMARY KEY (\"ID\")"), GENERIC.modifyTableAddPrimaryKey(t));
    }

    @Test
    public void mySQL() {
        MySQLDDLGenerator ddl = new MySQLDDLGenerator(new IdentifierQuotes("`", "`"));
        CompiledTable t = table(false);

        assertEquals(List.of("ALTER TABLE T MODIFY NAME VARCHAR(100)"),
                ddl.modifyColumnType(t.column("G"), t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T CHANGE NAME NAME VARCHAR(100) NOT NULL"),
                ddl.modifyColumnNullable(t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T DROP FOREIGN KEY FK1"), ddl.modifyTableDropFkConstraint(t, "FK1"));
        assertEquals(List.of("ALTER TABLE T DROP PRIMARY KEY"), ddl.modifyTableDropPrimaryKey(t, null));
        assertEquals(List.of("ALTER TABLE T MODIFY G INT NULL AUTO_INCREMENT"),
                ddl.modifyColumnGenerated(t.column("G")));
        assertEquals(List.of("ALTER TABLE T MODIFY ID INT NOT NULL"), ddl.modifyColumnGenerated(t.column("ID")));
    }

    @Test
    public void derby() {
        DerbyDDLGenerator ddl = new DerbyDDLGenerator(new IdentifierQuotes("\"", "\""));
        CompiledTable t = table(false);

        assertEquals(List.of("ALTER TABLE T ALTER COLUMN NAME NOT NULL"), ddl.modifyColumnNullable(t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN G NULL"), ddl.modifyColumnNullable(t.column("G")));
        assertEquals(List.of("ALTER TABLE T DROP CONSTRAINT \"FK1\""), ddl.modifyTableDropFkConstraint(t, "FK1"));
        assertEquals(List.of(), ddl.modifyTableDropPrimaryKey(t, null));
        assertEquals(List.of(), ddl.modifyColumnGenerated(t.column("G")));
    }

    @Test
    public void postgres() {
        PostgresDDLGenerator ddl = new PostgresDDLGenerator(new IdentifierQuotes("\"", "\""));
        CompiledTable t = table(false);

        assertEquals(List.of("ALTER TABLE T ALTER COLUMN ID SET DEFAULT NULL"),
                ddl.modifyColumnGenerated(t.column("ID")));
        assertEquals(List.of(), ddl.modifyColumnGenerated(t.column("G")));
    }

    @Test
    public void db2() {
        DB2DDLGenerator ddl = new DB2DDLGenerator(new IdentifierQuotes("\"", "\""), true);
        CompiledTable t = table(false);

        assertEquals(List.of("ALTER TABLE T ALTER COLUMN G SET GENERATED BY DEFAULT AS IDENTITY"),
                ddl.modifyColumnGenerated(t.column("G")));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN ID DROP IDENTITY"), ddl.modifyColumnGenerated(t.column("ID")));
    }

    @Test
    public void db2Reorg() {
        DB2DDLGenerator ddl = new DB2DDLGenerator(new IdentifierQuotes("\"", "\""), true);
        CompiledTable t = table(false);
        String reorg = "CALL SYSPROC.ADMIN_CMD('REORG TABLE T')";

        assertEquals(List.of("ALTER TABLE T DROP COLUMN X", reorg), ddl.modifyTableDropColumn(t, "X"));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN NAME SET DATA TYPE VARCHAR(100)", reorg),
                ddl.modifyColumnType(t.column("G"), t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN NAME SET NOT NULL", reorg),
                ddl.modifyColumnNullable(t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN G DROP NOT NULL", reorg),
                ddl.modifyColumnNullable(t.column("G")));

        // making a VARCHAR shorter requires a reorg, making it longer doesn't
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN NAME SET DATA TYPE VARCHAR(100)", reorg),
                ddl.modifyColumnType(varchar(101), t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN NAME SET DATA TYPE VARCHAR(100)"),
                ddl.modifyColumnType(varchar(99), t.column("NAME")));

        // the original length is unknown
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN NAME SET DATA TYPE VARCHAR(100)", reorg),
                ddl.modifyColumnType(varchar(-1), t.column("NAME")));

        // adding a column doesn't require a reorg
        assertEquals(List.of("ALTER TABLE T ADD COLUMN NAME VARCHAR(100)"),
                ddl.modifyTableAddColumn(t.column("NAME")));

        assertEquals(List.of("ALTER TABLE \"T\" DROP COLUMN \"X\"", "CALL SYSPROC.ADMIN_CMD('REORG TABLE \"T\"')"),
                ddl.modifyTableDropColumn(table(true), "X"));
    }

    @Test
    public void db2NoReorg() {
        DB2DDLGenerator ddl = new DB2DDLGenerator(new IdentifierQuotes("\"", "\""), false);
        CompiledTable t = table(false);

        assertEquals(List.of("ALTER TABLE T DROP COLUMN X"), ddl.modifyTableDropColumn(t, "X"));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN NAME SET DATA TYPE VARCHAR(100)"),
                ddl.modifyColumnType(t.column("G"), t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN NAME SET NOT NULL"),
                ddl.modifyColumnNullable(t.column("NAME")));
    }

    @Test
    public void db2UniqueConstraint() {
        DB2DDLGenerator ddl = new DB2DDLGenerator(new IdentifierQuotes("\"", "\""), true);
        CompiledTable t = table(false);

        assertEquals(List.of("ALTER TABLE T ADD UNIQUE (NAME)"),
                ddl.modifyTableAddUniqueConstraint(t, List.of(t.column("NAME"))));
        assertEquals(List.of("CREATE UNIQUE INDEX U_T_G ON T (G) EXCLUDE NULL KEYS"),
                ddl.modifyTableAddUniqueConstraint(t, List.of(t.column("G"))));

        CompiledTable quoted = table(true);
        assertEquals(List.of("CREATE UNIQUE INDEX \"U_T_NAME_G\" ON \"T\" (\"NAME\", \"G\") EXCLUDE NULL KEYS"),
                ddl.modifyTableAddUniqueConstraint(quoted, List.of(quoted.column("NAME"), quoted.column("G"))));
    }

    @Test
    public void firebird() {
        FirebirdDDLGenerator ddl = new FirebirdDDLGenerator(new IdentifierQuotes("\"", "\""));
        CompiledTable t = table(false);

        assertEquals(List.of("ALTER TABLE T ADD NAME VARCHAR(100)"), ddl.modifyTableAddColumn(t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T DROP X"), ddl.modifyTableDropColumn(t, "X"));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN NAME SET NOT NULL"),
                ddl.modifyColumnNullable(t.column("NAME")));
        assertEquals(List.of("ALTER TABLE T ALTER COLUMN G DROP NOT NULL"), ddl.modifyColumnNullable(t.column("G")));
    }

    @Test
    public void sybaseAddsColumnAsNullable() {
        SybaseDDLGenerator ddl = new SybaseDDLGenerator(new IdentifierQuotes("[", "]"));
        CompiledTable t = table(false);

        assertEquals(List.of("ALTER TABLE T ADD NAME varchar(100) NULL"), ddl.modifyTableAddColumn(t.column("NAME")));
    }
}
