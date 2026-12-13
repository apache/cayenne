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
package org.apache.cayenne.project;

import org.apache.cayenne.db.Database;
import org.apache.cayenne.access.dbsync.CreateIfNoSchemaStrategy;
import org.apache.cayenne.access.dbsync.SchemaUpdateStrategy;
import org.apache.cayenne.access.dbsync.ThrowOnPartialSchemaStrategy;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.db.Dialects;

import javax.sql.DataSource;

/**
 * Contains {@link Database} configuration.
 *
 * @since 5.0
 */
public record DatabaseDescriptor(
        String name,
        DataSource dataSource,
        String dialect,
        Class<? extends SchemaUpdateStrategy> schemaUpdateStrategyType,
        PkGenerator pkGenerator) {

    /**
     * @since 5.0
     */
    public static Builder of(String name) {
        return new Builder(name);
    }

    /**
     * @since 5.0
     */
    public static class Builder {

        private final String name;
        private DataSource dataSource;
        private String dialect;
        private Class<? extends SchemaUpdateStrategy> schemaUpdateStrategyType;
        private PkGenerator pkGenerator;

        public Builder(String name) {
            this.name = name;
        }

        /**
         * Sets the SQL dialect of the node, e.g. {@link Dialects#POSTGRES}, selecting the Database registered for
         * it. If not set, the dialect is detected from the database on the first use of the node.
         *
         * @since 6.0
         */
        public Builder dialect(String dialect) {
            this.dialect = dialect != null ? Dialects.checkName(dialect) : null;
            return this;
        }

        public Builder dataSource(DataSource dataSource) {
            this.dataSource = dataSource;
            return this;
        }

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
         * Installs a custom primary key generator, replacing the default generator of the node's Database.
         *
         * @since 6.0
         */
        public Builder pkGenerator(PkGenerator pkGenerator) {
            this.pkGenerator = pkGenerator;
            return this;
        }

        public DatabaseDescriptor build() {
            return new DatabaseDescriptor(
                    name,
                    dataSource,
                    dialect,
                    schemaUpdateStrategyType,
                    pkGenerator);
        }
    }
}
