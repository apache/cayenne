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
package org.apache.cayenne.datasource;

import java.sql.Connection;

/**
 * A collection of pooling parameters used by {@link UnmanagedPoolingDataSource}.
 * 
 * @since 4.0
 */
public class PoolingDataSourceParameters {

	private String validationQuery;
	private boolean validateConnections = true;
	private int minConnections;
	private int maxConnections;
	private long maxQueueWaitTime;

	public int getMinConnections() {
		return minConnections;
	}

	public void setMinConnections(int minConnections) {
		this.minConnections = minConnections;
	}

	public int getMaxConnections() {
		return maxConnections;
	}

	public void setMaxConnections(int maxConnections) {
		this.maxConnections = maxConnections;
	}

	public long getMaxQueueWaitTime() {
		return maxQueueWaitTime;
	}

	public void setMaxQueueWaitTime(long maxQueueWaitTime) {
		this.maxQueueWaitTime = maxQueueWaitTime;
	}

	/**
	 * Returns a SQL query to check connection health. If null, the connections are checked with
	 * {@link Connection#isValid(int)}.
	 */
	public String getValidationQuery() {
		return validationQuery;
	}

	public void setValidationQuery(String validationQuery) {
		this.validationQuery = validationQuery;
	}

	/**
	 * Returns whether the pool should check connection health before handing a connection to the caller. True by
	 * default.
	 *
	 * @since 6.0
	 */
	public boolean isValidateConnections() {
		return validateConnections;
	}

	/**
	 * @since 6.0
	 */
	public void setValidateConnections(boolean validateConnections) {
		this.validateConnections = validateConnections;
	}
}
