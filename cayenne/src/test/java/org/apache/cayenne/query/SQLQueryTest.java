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
package org.apache.cayenne.query;

import org.apache.cayenne.DataRow;
import org.apache.cayenne.access.types.ValueObjectTypes;
import org.apache.cayenne.db.Dialects;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.TestMappings;
import org.apache.cayenne.query.resolved.ResolvedQuery;
import org.apache.cayenne.query.resolved.ResolvedSQL;
import org.apache.cayenne.unit.db.TestDatabase;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class SQLQueryTest {

	private static ResolvedSQL resolved(SQLQuery<?> query) {
		return query.resolve(TestMappings.empty());
	}

	@Test
	public void cacheStrategy() {
		SQLQuery<DataRow> q = SQLQuery.of("bla");

		assertSame(QueryCacheStrategy.NO_CACHE, resolved(q).cacheStrategy());
		assertNull(resolved(q).cacheGroup());

		q.cacheStrategy(QueryCacheStrategy.LOCAL_CACHE, "a");
		assertSame(QueryCacheStrategy.LOCAL_CACHE, resolved(q).cacheStrategy());
		assertEquals("a", resolved(q).cacheGroup());

		q.cacheStrategy(QueryCacheStrategy.SHARED_CACHE);
		assertSame(QueryCacheStrategy.SHARED_CACHE, resolved(q).cacheStrategy());
		assertNull(resolved(q).cacheGroup());
	}

	@Test
	public void localCache() {
		SQLQuery<DataRow> q = SQLQuery.of("bla");

		assertSame(QueryCacheStrategy.NO_CACHE, resolved(q).cacheStrategy());
		assertNull(resolved(q).cacheGroup());

		q.localCache("a");
		assertSame(QueryCacheStrategy.LOCAL_CACHE, resolved(q).cacheStrategy());
		assertEquals("a", resolved(q).cacheGroup());

		q.localCache();
		assertSame(QueryCacheStrategy.LOCAL_CACHE, resolved(q).cacheStrategy());
		assertNull(resolved(q).cacheGroup());
	}

	@Test
	public void sharedCache() {
		SQLQuery<DataRow> q = SQLQuery.of("bla");

		assertSame(QueryCacheStrategy.NO_CACHE, resolved(q).cacheStrategy());
		assertNull(resolved(q).cacheGroup());

		q.sharedCache("a");
		assertSame(QueryCacheStrategy.SHARED_CACHE, resolved(q).cacheStrategy());
		assertEquals("a", resolved(q).cacheGroup());

		q.sharedCache();
		assertSame(QueryCacheStrategy.SHARED_CACHE, resolved(q).cacheStrategy());
		assertNull(resolved(q).cacheGroup());
	}

	@Test
	public void resolve() {
		SQLQuery<DataRow> q = SQLQuery.of("bla");
		ResolvedSQL resolved = q.resolve(TestMappings.empty());
		assertSame(q, resolved.source());
		assertEquals("bla", resolved.defaultTemplate());
		assertTrue(resolved.fetchingDataRows());
		assertNull(resolved.dataMap());
	}

	@Test
	public void resolve_ParamsArray_Single() {
		SQLQuery<DataRow> q = SQLQuery.of("bla").paramsArray("a");
		assertArrayEquals(new Object[] { "a" }, q.resolve(TestMappings.empty()).positionalParams().toArray());
	}

	@Test
	public void resolve_ParamsArray_Multiple() {
		SQLQuery<DataRow> q = SQLQuery.of("bla").paramsArray("a", "b");
		assertArrayEquals(new Object[] { "a", "b" }, q.resolve(TestMappings.empty()).positionalParams().toArray());
	}

	@Test
	public void resolve_Database() {
		SQLQuery<DataRow> q = SQLQuery.of("bla").database("n1");
		assertEquals("n1", q.resolve(TestMappings.empty()).databaseName());
	}

	@Test
	public void resolve_Dialect() {
		ResolvedSQL resolved = SQLQuery.of("default")
				.append(" plus")
				.dialect(Dialects.MYSQL, "mysql")
				.dialectAppend(Dialects.MYSQL, " plus")
				.dialectAppend(Dialects.POSTGRES, "postgres")
				.dialectAppend(Dialects.POSTGRES, " plus")
				.resolve(TestMappings.empty());
		assertEquals("default plus", resolved.defaultTemplate());
		assertEquals("mysql plus", resolved.templates().get(Dialects.MYSQL));
		assertEquals("postgres plus", resolved.templates().get(Dialects.POSTGRES));
		assertEquals("default plus", resolved.template(TestDatabase.genericDatabase()));
	}

	@Test
	public void getMetadata_ParamsArray_Multiple_Cache() {

		CompiledMapping mapping = TestMappings.empty();
		ValueObjectTypes valueObjectTypes = new ValueObjectTypes(List.of());
		ResolvedQuery md0 = SQLQuery.of("bla").localCache().resolve(mapping);
		ResolvedQuery md1 = SQLQuery.of("bla").localCache().paramsArray("a").resolve(mapping);
		ResolvedQuery md2 = SQLQuery.of("bla").localCache().paramsArray("a", "b").resolve(mapping);
		ResolvedQuery md3 = SQLQuery.of("bla").localCache().paramsArray(null, "b").resolve(mapping);

		assertNotNull(md0.cacheKey(valueObjectTypes));
		assertNotNull(md1.cacheKey(valueObjectTypes));
		assertNotNull(md2.cacheKey(valueObjectTypes));
		assertNotNull(md3.cacheKey(valueObjectTypes));
		
		assertNotEquals(md0.cacheKey(valueObjectTypes), md1.cacheKey(valueObjectTypes));
		assertNotEquals(md0.cacheKey(valueObjectTypes), md2.cacheKey(valueObjectTypes));
		assertNotEquals(md1.cacheKey(valueObjectTypes), md2.cacheKey(valueObjectTypes));
		assertNotEquals(md3.cacheKey(valueObjectTypes), md2.cacheKey(valueObjectTypes));
	}

	@Test
	public void notReadOnlyMetadata() {
		// raw SQL is opaque, so SQLQuery keeps the regular transaction
		assertFalse(SQLQuery.of("SELECT * FROM X").resolve(TestMappings.empty()).readOnly());
	}
}
