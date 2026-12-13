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

package org.apache.cayenne.db.sqlserver;

import org.apache.cayenne.db.DatabaseDetector;
import org.apache.cayenne.unit.db.SQLServerTestDatabase;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

public class SQLServerDetectorIT {

	@RegisterExtension
	static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT);

	@Test
	public void supportsDatabase() throws Exception {

		DatabaseDetector detector = detector();

		try (Connection c = CayenneTestsEnv.COMMON_SCHEMA.dataSource().getConnection()) {
			assertEquals(env.testDatabase() instanceof SQLServerTestDatabase, detector.supportsDatabase(c.getMetaData()));
		}
	}

	@Test
	public void database() throws Exception {

		DatabaseDetector detector = detector();

		// the Database is created whatever the database is
		DataSource dataSource = CayenneTestsEnv.COMMON_SCHEMA.dataSource();
		try (Connection c = dataSource.getConnection()) {
			assertInstanceOf(SQLServerDatabase.class, detector.database("db", dataSource, null, c.getMetaData()));
		}
	}

	private static DatabaseDetector detector() {
		return env.adhocObjectFactory().newInstance(DatabaseDetector.class, SQLServerDetector.class.getName());
	}
}
