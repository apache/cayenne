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

import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.jdbc.CSParameter;
import org.apache.cayenne.access.jdbc.PSParameter;
import org.apache.cayenne.access.sqlbuilder.sqltree.SQLTreeProcessor;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.types.ExtendedTypeMap;
import org.apache.cayenne.db.generic.GenericDatabase;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.query.resolved.ResolvedProcedure;
import org.apache.cayenne.query.resolved.ResolvedSelect;

import javax.sql.DataSource;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.util.List;

/**
 * A database that the runtime works with: a DataSource, together with the knowledge of how to talk to the DB
 * behind it. It is the boundary between the database-independent part of Cayenne (the mapping, the queries, the
 * commits) and JDBC. A Database turns the queries into the SQL of its dialect, runs them over its DataSource, and
 * converts the values between Java and JDBC. It also gives access to the DDL of the DB ({@link #getDDLGenerator()})
 * and to the specifics of reading its existing schema ({@link #getIntrospectionHints()}), used mostly by the tools.
 * <p>
 * A Database has a name, unique within a runtime, under which the DataMaps are linked to it, and a dialect
 * ({@link #getDialect()}), e.g. "postgres", that selects its behavior. The runtime creates a Database from a
 * {@link org.apache.cayenne.project.DatabaseDescriptor} or a bare DataSource, via {@link DatabaseFactories}, on the
 * first access to it. The {@link DatabaseFactory} of the configured dialect, or of the dialect detected from the
 * JDBC metadata, creates the Database instance.
 * <p>
 * {@link GenericDatabase} is the implementation of the "generic" dialect, and the superclass of the
 * database-specific ones, e.g. {@link org.apache.cayenne.db.postgres.PostgresDatabase}. A Database replaces the
 * DataNode and the DbAdapter of the earlier versions of Cayenne.
 *
 * @since 6.0
 */
public interface Database {

    /**
     * Returns the name of the database, that uniquely identifies it within a CayenneRuntime.
     */
    String getName();

    /**
     * Returns the name of the SQL dialect of the database, e.g. "postgres". It selects the database-specific SQL of
     * the queries, and must be the name the database factory of the Database is registered under.
     *
     * @see Dialects
     */
    String getDialect();

    /**
     * Returns the DataSource of this database. Within a transaction, it returns the same Connection to all the
     * callers.
     */
    DataSource getDataSource();

    /**
     * Returns the logger of the SQL statements run on this database.
     */
    SQLLogger getSqlLogger();

    /**
     * Returns the PkGenerator used to generate primary keys: the custom generator the database was created with, or
     * else the default generator of the database.
     */
    PkGenerator getPkGenerator();

    /**
     * Executes the statements, in order, on a single Connection obtained from the DataSource. The SQL action of each
     * statement fills its context with the translated statement and the results.
     */
    void execute(List<StatementContext> contexts);

    /**
     * Returns the {@link SelectTranslator} for the given select. The generic implementation ignores the select, but
     * the parameter is retained so that the databases can pick a translator based on it.
     */
    SelectTranslator getSelectTranslator(ResolvedSelect select, CompiledMapping mapping);

    /**
     * Returns the {@link ProcedureTranslator} for the given procedure call. The generic implementation ignores the
     * call, but the parameter is retained so that the databases can pick a translator based on it.
     */
    ProcedureTranslator getProcedureTranslator(ResolvedProcedure procedure);

    /**
     * Returns the {@link SQLTreeProcessor} that adjusts the SQL tree of the queries to the database.
     */
    SQLTreeProcessor getSqlTreeProcessor();

    /**
     * Returns the SQL identifier quotes of this database. They are used only for the names from the DataMaps that
     * enable SQL identifier quoting, the rest use {@link IdentifierQuotes#NONE}.
     */
    IdentifierQuotes getIdentifierQuotes();

    /**
     * Returns the generator of the DDL of this database, that is used by the schema generation and synchronization
     * tools. It is created on each call, as the runtime rarely needs it.
     */
    DDLGenerator getDDLGenerator();

    /**
     * Returns the hints for reading the existing schema of this database from its JDBC metadata.
     */
    IntrospectionHints getIntrospectionHints();

    /**
     * Returns a map of ExtendedTypes that is used to translate values between Java and JDBC layer.
     */
    ExtendedTypeMap getExtendedTypes();

    /**
     * Returns the JDBC type that this database prefers to bind for a given mapped JDBC type. The default
     * implementation is an identity function; databases whose drivers require a different type (e.g. remapping the
     * {@code N*} character types to their non-national counterparts) override this. The returned type is resolved
     * into the {@link PSParameter} at binding creation time, so it matches the type actually sent to the
     * PreparedStatement.
     */
    int preferredBindingType(int jdbcType);

    /**
     * Binds an object value to PreparedStatement's parameter.
     */
    void bindParameter(PreparedStatement statement, PSParameter<?> parameter) throws Exception;

    /**
     * Binds an object value to CallableStatement's parameter.
     */
    void bindParameter(CallableStatement statement, CSParameter<?> parameter) throws Exception;

    /**
     * Returns true if the database supports key autogeneration. This feature also requires a JDBC3-compliant driver.
     */
    boolean supportsGeneratedKeys();

    /**
     * Returns true if the database supports key autogeneration in a batch insert.
     *
     * @see #supportsGeneratedKeys()
     */
    boolean supportsGeneratedKeysForBatchInserts();
}
