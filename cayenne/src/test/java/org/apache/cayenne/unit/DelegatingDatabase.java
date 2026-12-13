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
package org.apache.cayenne.unit;

import org.apache.cayenne.access.StatementContext;
import org.apache.cayenne.access.jdbc.CSParameter;
import org.apache.cayenne.access.jdbc.PSParameter;
import org.apache.cayenne.access.sqlbuilder.sqltree.SQLTreeProcessor;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.access.types.ExtendedTypeMap;
import org.apache.cayenne.db.DDLGenerator;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.IntrospectionHints;
import org.apache.cayenne.db.IdentifierQuotes;
import org.apache.cayenne.db.PkGenerator;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.query.resolved.ResolvedProcedure;
import org.apache.cayenne.query.resolved.ResolvedSelect;

import javax.sql.DataSource;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.util.List;

/**
 * A Database that delegates to another Database. The tests subclass it to intercept the query execution of a
 * Database. It is not of the class of the delegate, so the tests check the database type by its dialect.
 */
public class DelegatingDatabase implements Database {

    protected final Database delegate;

    public DelegatingDatabase(Database delegate) {
        this.delegate = delegate;
    }

    @Override
    public String getName() {
        return delegate.getName();
    }

    @Override
    public String getDialect() {
        return delegate.getDialect();
    }

    @Override
    public DataSource getDataSource() {
        return delegate.getDataSource();
    }

    @Override
    public SQLLogger getSqlLogger() {
        return delegate.getSqlLogger();
    }

    @Override
    public PkGenerator getPkGenerator() {
        return delegate.getPkGenerator();
    }

    @Override
    public void execute(List<StatementContext> contexts) {
        delegate.execute(contexts);
    }

    @Override
    public SelectTranslator getSelectTranslator(ResolvedSelect select, CompiledMapping mapping) {
        return delegate.getSelectTranslator(select, mapping);
    }

    @Override
    public ProcedureTranslator getProcedureTranslator(ResolvedProcedure procedure) {
        return delegate.getProcedureTranslator(procedure);
    }

    @Override
    public SQLTreeProcessor getSqlTreeProcessor() {
        return delegate.getSqlTreeProcessor();
    }

    @Override
    public IdentifierQuotes getIdentifierQuotes() {
        return delegate.getIdentifierQuotes();
    }

    @Override
    public DDLGenerator getDDLGenerator() {
        return delegate.getDDLGenerator();
    }

    @Override
    public IntrospectionHints getIntrospectionHints() {
        return delegate.getIntrospectionHints();
    }

    @Override
    public ExtendedTypeMap getExtendedTypes() {
        return delegate.getExtendedTypes();
    }

    @Override
    public int preferredBindingType(int jdbcType) {
        return delegate.preferredBindingType(jdbcType);
    }

    @Override
    public void bindParameter(PreparedStatement statement, PSParameter<?> parameter) throws Exception {
        delegate.bindParameter(statement, parameter);
    }

    @Override
    public void bindParameter(CallableStatement statement, CSParameter<?> parameter) throws Exception {
        delegate.bindParameter(statement, parameter);
    }

    @Override
    public boolean supportsGeneratedKeys() {
        return delegate.supportsGeneratedKeys();
    }

    @Override
    public boolean supportsGeneratedKeysForBatchInserts() {
        return delegate.supportsGeneratedKeysForBatchInserts();
    }

    @Override
    public String toString() {
        return delegate.toString();
    }
}
