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
package org.apache.cayenne.commitlog.meta;

import org.apache.cayenne.ObjectId;
import org.apache.cayenne.map.compiled.CompiledMapping;

/**
 * @since 4.0
 */
public interface CommitLogEntityFactory {

	/**
	 * Returns the commit log metadata of the entity of the given id.
	 *
	 * @param mapping the mapping of the commit the entity is looked up for
	 * @since 6.0
	 */
	default CommitLogEntity getEntity(CompiledMapping mapping, ObjectId id) {
		return getEntity(id);
	}

	/**
	 * @deprecated in favor of {@link #getEntity(CompiledMapping, ObjectId)}
	 */
	@Deprecated(since = "6.0", forRemoval = true)
	default CommitLogEntity getEntity(ObjectId id) {
		throw new UnsupportedOperationException(
				"Either 'getEntity(CompiledMapping, ObjectId)' or 'getEntity(ObjectId)' must be implemented");
	}
}
