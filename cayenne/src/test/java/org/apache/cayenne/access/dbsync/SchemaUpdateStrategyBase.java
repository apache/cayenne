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
package org.apache.cayenne.access.dbsync;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.ObjectContext;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.query.SQLQuery;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map.Entry;
import java.util.Map;

public class SchemaUpdateStrategyBase {

	// disable auto-clean: this test class drops/creates schema objects itself
	// (the SUS DataMap is not registered with the global SchemaBuilder)
	@RegisterExtension
	protected static final CayenneTestsEnv env = CayenneTestsEnv
			.forProject(CayenneProjects.SUS_PROJECT)
			.withoutAutoClean();

	protected ObjectContext context;
	protected Database database;

	@BeforeEach
	public void cleanUpDB() {
		context = env.context();
		database = env.database();
		CompiledMapping mapping = env.mapping();

		for (String name : existingTables()) {
			// run in a transaction to ensure a single connection is used for all queries
			env.runtime().performInTransaction(() -> {
				for (String drop : database.getDDLGenerator().dropTable(mapping.schema().table(name))) {
					context.execute(SQLQuery.of(drop));
				}
				return null;
			});
		}
	}

	protected void updateSchema(SchemaUpdateStrategy strategy) throws SQLException {
		strategy.updateSchema(database, database.getDataSource(), env.mapping().schema(), "sus-map");
	}

	protected Collection<String> existingTables() {
		Collection<String> present = new ArrayList<>();
		for (Entry<String, Boolean> e : tablesMap().entrySet()) {
			if (e.getValue()) {
				present.add(e.getKey());
			}
		}

		return present;
	}

	protected void createOneTable(String entityName) {
		for (String createTable : database.getDDLGenerator().createTable(env.mapping().schema().table(entityName))) {
			context.execute(SQLQuery.of(createTable));
		}
	}

	protected Map<String, Boolean> tablesMap() {
		DataMap map = env.project().dataMap("sus-map");
		Map<String, String> tables = new HashMap<>();

		// add upper/lower case permutations
		for (String name : map.getDbEntityMap().keySet()) {
			tables.put(name.toLowerCase(), name);
			tables.put(name.toUpperCase(), name);
		}

		Map<String, Boolean> presentInDB = new HashMap<>();
		for (String name : map.getDbEntityMap().keySet()) {
			presentInDB.put(name, false);
		}

		String tableLabel = database.getIntrospectionHints().tableType();
		try (Connection con = database.getDataSource().getConnection()) {

			try (ResultSet rs = con.getMetaData().getTables(null, null, "%", new String[] { tableLabel })) {
				while (rs.next()) {
					String dbName = rs.getString("TABLE_NAME");

					String name = tables.get(dbName);

					if (name != null) {
						presentInDB.put(name, true);
					}
				}
			}
		} catch (SQLException e) {
			throw new CayenneRuntimeException(e);
		}

		return presentInDB;
	}

}
