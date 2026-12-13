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

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.map.compiled.CompiledKeySequence;
import org.apache.cayenne.map.compiled.CompiledTable;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * A common superclass for sequence-based primary key generators. Uses database
 * sequences to generate primary key values, which is generally faster than the
 * lookup table approach implemented by {@link JdbcPkGenerator}. Concrete
 * subclasses provide database-specific SQL for selecting the next sequence value
 * and for discovering existing sequences.
 * <p>
 * When using the Cayenne key caching mechanism, make sure that sequences in the
 * database have "INCREMENT BY" greater or equal to the generator "pkCacheSize"
 * property value. If this is not the case, you will need to adjust the
 * PkGenerator value accordingly. For example when a sequence is incremented by 1
 * each time, use the following code:
 * </p>
 *
 * <pre>
 * database.getPkGenerator().setPkCacheSize(1);
 * </pre>
 *
 * @since 5.0
 */
public abstract class SequencePkGenerator extends JdbcPkGenerator {

    private static final String _SEQUENCE_PREFIX = "pk_";

    protected SequencePkGenerator() {
    }

    @Override
    public void createAutoPk(Database database, List<CompiledTable> tables) {
        List<String> sequences = getExistingSequences(database);
        // create needed sequences
        for (CompiledTable table : tables) {
            if (!sequences.contains(sequenceName(table))) {
                runUpdate(database, createSequenceString(database, table));
            }
        }
    }

    /**
     * Creates a list of CREATE SEQUENCE statements for the list of DbEntities.
     */
    @Override
    public List<String> createAutoPkStatements(Database database, List<CompiledTable> tables) {
        List<String> list = new ArrayList<>(tables.size());
        for (CompiledTable table : tables) {
            list.add(createSequenceString(database, table));
        }

        return list;
    }

    /**
     * Drops PK sequences for all specified DbEntities.
     */
    @Override
    public void dropAutoPk(Database database, List<CompiledTable> tables) {
        List<String> sequences = getExistingSequences(database);

        // drop obsolete sequences
        for (CompiledTable table : tables) {
            if (sequences.contains(sequenceName(table))) {
                runUpdate(database, dropSequenceString(database, table));
            }
        }
    }

    /**
     * Creates a list of DROP SEQUENCE statements for the list of DbEntities.
     */
    @Override
    public List<String> dropAutoPkStatements(Database database, List<CompiledTable> tables) {
        List<String> list = new ArrayList<>(tables.size());
        for (CompiledTable table : tables) {
            list.add(dropSequenceString(database, table));
        }

        return list;
    }

    protected String createSequenceString(Database database, CompiledTable table) {
        String seqFQN = sequenceFQN(database, table);
        return "CREATE SEQUENCE " + seqFQN + " START WITH " + pkStartValue + " INCREMENT BY " + pkCacheSize(table);
    }

    /**
     * Returns a SQL string needed to drop any database objects associated with
     * automatic primary key generation process for a specific DbEntity.
     */
    protected String dropSequenceString(Database database, CompiledTable table) {
        String seqFQN = sequenceFQN(database, table);
        return "DROP SEQUENCE " + seqFQN;
    }

    /**
     * Returns a database-specific query to fetch the next value of the named
     * sequence.
     */
    protected abstract String selectNextValQuery(String pkGeneratingSequenceName);

    /**
     * Returns a database-specific query that lists the names of all existing
     * sequences.
     */
    protected abstract String selectAllSequencesQuery();

    /**
     * Generates a primary key by calling the database sequence corresponding to
     * the <code>dbEntity</code>.
     *
     * @since 3.0
     */
    @Override
    protected long longPkFromDatabase(Database database, CompiledTable table) {

        CompiledKeySequence keySequence = table.keySequence();
        String pkGeneratingSequenceName;
        if (keySequence != null && CompiledKeySequence.ORACLE_TYPE.equals(keySequence.type())
                && keySequence.name() != null) {
            pkGeneratingSequenceName = keySequence.name();
        } else {
            pkGeneratingSequenceName = sequenceFQN(database, table);
        }

        try (Connection con = database.getDataSource().getConnection()) {
            try (Statement st = con.createStatement()) {
                String sql = selectNextValQuery(pkGeneratingSequenceName);
                database.getSqlLogger().logMessage(sql);

                try (ResultSet rs = st.executeQuery(sql)) {
                    if (!rs.next()) {
                        throw new CayenneRuntimeException("Error generating pk for DbEntity %s", table.name());
                    }
                    return rs.getLong(1);
                }
            }
        } catch (SQLException e) {
            throw new CayenneRuntimeException("Error generating pk for DbEntity %s", e, table.name());
        }
    }

    protected int pkCacheSize(CompiledTable table) {
        // use custom generator if possible
        CompiledKeySequence keySequence = table.keySequence();
        if (keySequence != null && CompiledKeySequence.ORACLE_TYPE.equals(keySequence.type())
                && keySequence.name() != null) {

            Integer size = keySequence.cacheSize();
            return (size != null && size >= 1) ? size : getPkCacheSize();
        } else {
            return getPkCacheSize();
        }
    }

    /**
     * Returns the quoted fully qualified name of the PK sequence of the table.
     */
    protected String sequenceFQN(Database database, CompiledTable table) {
        IdentifierQuotes quotes = table.map().quotingSQLIdentifiers()
                ? database.getIdentifierQuotes()
                : IdentifierQuotes.NONE;
        return quotes.quotedFQN(table.catalog(), table.schema(), sequenceName(table));
    }

    protected String sequenceName(CompiledTable table) {

        // use custom generator if possible
        CompiledKeySequence keySequence = table.keySequence();
        if (keySequence != null
                && CompiledKeySequence.ORACLE_TYPE.equals(keySequence.type())
                && keySequence.name() != null) {

            return keySequence.name().toLowerCase();
        } else {
            return getSequencePrefix() + table.name().toLowerCase();
        }
    }

    protected String getSequencePrefix() {
        return _SEQUENCE_PREFIX;
    }

    /**
     * Fetches a list of existing sequences that might match Cayenne generated
     * ones.
     */
    protected List<String> getExistingSequences(Database database) {

        // check existing sequences
        try (Connection con = database.getDataSource().getConnection()) {
            try (Statement sel = con.createStatement()) {
                String sql = selectAllSequencesQuery();
                database.getSqlLogger().logMessage(sql);

                try (ResultSet rs = sel.executeQuery(sql)) {
                    List<String> sequenceList = new ArrayList<>();
                    while (rs.next()) {
                        String name = rs.getString(1);
                        if (name != null) {
                            sequenceList.add(name.trim());
                        }
                    }
                    return sequenceList;
                }
            }
        } catch (SQLException e) {
            throw new CayenneRuntimeException("Error fetching existing sequences", e);
        }
    }
}
