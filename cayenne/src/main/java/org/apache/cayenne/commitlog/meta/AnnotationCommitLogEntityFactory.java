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

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.apache.cayenne.ObjectId;
import org.apache.cayenne.annotation.CommitLog;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledEntity;

/**
 * Compiles {@link CommitLogEntity}'s based on {@link CommitLog} annotation.
 *
 * @since 4.0
 */
public class AnnotationCommitLogEntityFactory implements CommitLogEntityFactory {

	private static final CommitLogEntity BLOCKED_ENTITY = new CommitLogEntity() {

		@Override
		public boolean isIncluded(String property) {
			return false;
		}

		@Override
		public boolean isConfidential(String property) {
			return false;
		}

		@Override
		public boolean isIncluded() {
			return false;
		}
	};

	// the entities of the mapping they were created for; reset when the runtime mapping is replaced
	private volatile MappingEntities entities;

	@Override
	public CommitLogEntity getEntity(CompiledMapping mapping, ObjectId id) {
		MappingEntities localEntities = entities;
		if (localEntities == null || localEntities.mapping() != mapping) {
			localEntities = new MappingEntities(mapping, new ConcurrentHashMap<>());
			entities = localEntities;
		}

		return localEntities.byName().computeIfAbsent(id.getEntityName(), n -> createDescriptor(mapping, n));
	}

	private static CommitLogEntity createDescriptor(CompiledMapping mapping, String entityName) {
		CompiledEntity entity = mapping.entity(entityName);
		Class<?> objectClass = entity.objectClass();

		CommitLog a = objectClass.getAnnotation(CommitLog.class);
		if (a != null) {
			return new MutableCommitLogLogEntity(entity).setConfidential(a.confidential())
					.setIgnoreProperties(a.ignoredProperties()).setIgnoreAttributes(a.ignoreAttributes())
					.setIgnoreToOneRelationships(a.ignoreToOneRelationships())
					.setIgnoreToManyRelationships(a.ignoreToManyRelationships());
		}

		return BLOCKED_ENTITY;
	}

	private record MappingEntities(CompiledMapping mapping, ConcurrentMap<String, CommitLogEntity> byName) {
	}
}
