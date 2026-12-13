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

import org.apache.cayenne.CayenneRuntime.DatabaseHolder;
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.RuntimeProperties;
import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.dbsync.CreateIfNoSchemaStrategy;
import org.apache.cayenne.access.dbsync.SchemaUpdateStrategy;
import org.apache.cayenne.access.dbsync.SkipSchemaUpdateStrategy;
import org.apache.cayenne.access.dbsync.ThrowOnPartialSchemaStrategy;
import org.apache.cayenne.access.jdbc.CSParameter;
import org.apache.cayenne.access.jdbc.PSParameter;
import org.apache.cayenne.access.sqlbuilder.sqltree.SQLTreeProcessor;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.types.ExtendedTypes;
import org.apache.cayenne.datasource.CayenneDataSource;
import org.apache.cayenne.db.generic.GenericDatabase;
import org.apache.cayenne.di.AdhocObjectFactory;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledSchema;
import org.apache.cayenne.query.resolved.ResolvedProcedure;
import org.apache.cayenne.query.resolved.ResolvedSelect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * A database that the runtime works with: a DataSource, together with the knowledge of how to talk to the DB
 * behind it. It is the boundary between the database-independent part of Cayenne (the mapping, the queries, the
 * commits) and JDBC. A Database turns the queries into the SQL of its dialect, runs them over its DataSource, and
 * converts the values between Java and JDBC. It also gives access to the DDL of the DB ({@link #getDDLGenerator()})
 * and to the specifics of reading its existing schema ({@link #getIntrospectionHints()}), used mostly by the tools.
 * <p>
 * A Database has a name, unique within a runtime, under which the DataMaps are linked to it, and a dialect
 * ({@link #getDialect()}), e.g. "postgres", that selects its behavior. A Database is configured with a
 * {@link Builder} ({@link #of(String)}), that the runtime calls on the first access to the Database. The
 * {@link DatabaseFactory} of the configured dialect, or of the dialect detected from the JDBC metadata, creates the
 * Database instance.
 * <p>
 * {@link GenericDatabase} is the implementation of the "generic" dialect, and the superclass of the
 * database-specific ones, e.g. {@link org.apache.cayenne.db.postgres.PostgresDatabase}. A Database replaces the
 * DataNode and the DbAdapter of the earlier versions of Cayenne.
 *
 * @since 6.0
 */
public interface Database {

    /**
     * Starts configuring a Database with the given name, to be passed to
     * {@link org.apache.cayenne.CayenneRuntimeBuilder#addDatabase(Database.Builder, String...)} or
     * {@link org.apache.cayenne.CayenneRuntimeBuilder#defaultDatabase(Database.Builder)}.
     */
    static Builder of(String name) {
        return new Builder(name);
    }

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
    ExtendedTypes getExtendedTypes();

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

    /**
     * Configures and creates a {@link Database}. Normally passed to
     * {@link org.apache.cayenne.CayenneRuntimeBuilder#addDatabase(Database.Builder, String...)}, that
     * {@link #build(Injector, CompiledSchema, List) builds} a holder of the Database, as the Database itself is created
     * on the first access to it.
     *
     * @see Database#of(String)
     */
    class Builder {

        private static final Logger LOGGER = LoggerFactory.getLogger(Builder.class);

        private final String name;
        private DataSource dataSource;
        private String dialect;
        private Class<? extends SchemaUpdateStrategy> schemaUpdateStrategyType;
        private PkGenerator pkGenerator;

        protected Builder(String name) {
            this.name = Objects.requireNonNull(name, "Null 'name'");
        }

        /**
         * Sets the DataSource of the Database. If not set, the DataSource is created from the "cayenne.jdbc.*" runtime
         * properties, suffixed with the Database name (e.g. "cayenne.jdbc.url.mydb"), or, if those are missing,
         * unsuffixed.
         */
        public Builder dataSource(DataSource dataSource) {
            this.dataSource = dataSource;
            return this;
        }

        /**
         * Sets the SQL dialect of the Database, e.g. {@link Dialects#POSTGRES}, selecting the {@link DatabaseFactory}
         * registered for it. If not set, the dialect is detected from the database metadata.
         */
        public Builder dialect(String dialect) {
            this.dialect = dialect != null ? Dialects.checkName(dialect) : null;
            return this;
        }

        /**
         * Sets the strategy to update the DB schema of the DataMaps linked to the Database, run by the runtime when
         * it creates the Database.
         */
        public Builder schemaUpdateStrategy(Class<? extends SchemaUpdateStrategy> schemaUpdateStrategyType) {
            this.schemaUpdateStrategyType = schemaUpdateStrategyType;
            return this;
        }

        public Builder createSchemaIfNeeded() {
            return schemaUpdateStrategy(CreateIfNoSchemaStrategy.class);
        }

        public Builder throwOnPartialSchema() {
            return schemaUpdateStrategy(ThrowOnPartialSchemaStrategy.class);
        }

        /**
         * Installs a custom primary key generator, replacing the default generator of the Database.
         */
        public Builder pkGenerator(PkGenerator pkGenerator) {
            this.pkGenerator = pkGenerator;
            return this;
        }

        /**
         * Creates a holder of the Database for the runtime, that creates the Database on the first access to it, and
         * then updates the DB schema of the DataMaps linked to the Database with the configured
         * {@link #schemaUpdateStrategy(Class) strategy}. Doesn't connect to the DB, but fails on an unknown explicit
         * dialect right away. The later changes to this builder don't affect the holder. Called by
         * {@link org.apache.cayenne.CayenneRuntimeBuilder}.
         *
         * @param schema   the schema of the runtime mapping
         * @param mapNames the names of the DataMaps linked to the Database
         */
        public DatabaseHolder build(Injector injector, CompiledSchema schema, List<String> mapNames) {

            String dialect = this.dialect;
            if (dialect != null) {
                injector.getInstance(DatabaseFactories.class).checkRegistered(dialect);
            }

            DataSource dataSource = this.dataSource;
            PkGenerator pkGenerator = this.pkGenerator;
            SchemaUpdateStrategy schemaUpdateStrategy = schemaUpdateStrategy(injector);
            String[] maps = mapNames.toArray(String[]::new);

            // a DataSource created from the properties is owned by the runtime, and is closed on its shutdown
            AtomicReference<DataSource> ownedDataSource = new AtomicReference<>();

            Supplier<Database> supplier = () -> {
                DataSource owned = dataSource == null ? dataSourceFromProperties(injector) : null;
                DataSource resolved = owned != null ? owned : dataSource;

                try {
                    Database database = create(injector, dialect, resolved, pkGenerator);

                    // the DataSource itself, and not the transaction-bound one of the Database, as the schema update
                    // must not join the transaction that may have triggered the Database creation
                    schemaUpdateStrategy.updateSchema(database, resolved, schema, maps);

                    ownedDataSource.set(owned);
                    return database;
                } catch (SQLException e) {
                    close(owned);
                    throw new CayenneRuntimeException("Error updating the schema of Database '%s': %s", e, name,
                            e.getLocalizedMessage());
                } catch (RuntimeException e) {
                    close(owned);
                    throw e;
                }
            };

            return new DatabaseHolder(name, supplier, () -> close(ownedDataSource.get()));
        }

        private Database create(Injector injector, String dialect, DataSource dataSource, PkGenerator pkGenerator) {
            try {
                return injector.getInstance(DatabaseFactories.class).database(dialect, name, dataSource, pkGenerator);
            } catch (CayenneRuntimeException e) {
                throw new CayenneRuntimeException("Error creating Database '%s': %s", e, name,
                        e.getUnlabeledMessage());
            }
        }

        private SchemaUpdateStrategy schemaUpdateStrategy(Injector injector) {
            return schemaUpdateStrategyType != null
                    ? injector.getInstance(AdhocObjectFactory.class)
                            .newInstance(SchemaUpdateStrategy.class, schemaUpdateStrategyType, false)
                    : new SkipSchemaUpdateStrategy();
        }

        private DataSource dataSourceFromProperties(Injector injector) {
            Map<String, String> props = injector.getInstance(RuntimeProperties.class).toMap();
            warnOnLegacyProperties(props);
            return CayenneDataSource.fromProperties(props, name).build();
        }

        private void close(DataSource dataSource) {
            if (dataSource instanceof AutoCloseable closeable) {
                try {
                    closeable.close();
                } catch (Exception e) {
                    LOGGER.warn("Error closing the DataSource of Database '{}'", name, e);
                }
            }
        }

        // Before 6.0 the node properties were keyed by the runtime and the node names
        // ("cayenne.jdbc.url.myruntime.mynode"). Such keys are no longer supported
        @Deprecated
        private void warnOnLegacyProperties(Map<String, String> props) {
            List<String> jdbcProperties = List.of(
                    RuntimeProperties.JDBC_DRIVER_PROPERTY,
                    RuntimeProperties.JDBC_URL_PROPERTY,
                    RuntimeProperties.JDBC_USERNAME_PROPERTY,
                    RuntimeProperties.JDBC_PASSWORD_PROPERTY,
                    RuntimeProperties.JDBC_MIN_CONNECTIONS_PROPERTY,
                    RuntimeProperties.JDBC_MAX_CONNECTIONS_PROPERTY);

            String end = "." + name;
            for (String key : props.keySet()) {

                // the map includes all the system properties, so skip the unrelated ones early
                if (!key.startsWith("cayenne.jdbc.")) {
                    continue;
                }

                for (String property : jdbcProperties) {
                    String prefix = property + ".";
                    if (key.startsWith(prefix) && key.endsWith(end)
                            && key.length() > prefix.length() + end.length()) {
                        LOGGER.warn("Ignoring property '{}' with an unsupported '<runtime name>.<node name>' "
                                + "suffix. Use '{}{}' instead", key, prefix, name);
                    }
                }
            }
        }
    }
}
