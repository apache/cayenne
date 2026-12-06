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
package org.apache.cayenne.crypto.map;

import org.apache.cayenne.ConfigurationException;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.log.SQLLogger;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.resource.Resource;

/**
 * A ProjectLoader decorator that warns about and disables optimistic locking on the encrypted attributes, as they
 * don't support optimistic locking. The encryption method returns different encrypted values every time it is
 * executed, even with the same plain text, so these values cannot be compared for locking purposes.
 *
 * @since 6.0
 */
public class CryptoProjectLoader implements ProjectLoader {

	protected final ProjectLoader delegate;
	protected final ColumnMapper columnMapper;
	protected final SQLLogger sqlLogger;

	public CryptoProjectLoader(
			@Inject ProjectLoader delegate,
			@Inject ColumnMapper columnMapper,
			@Inject SQLLogger sqlLogger) {

		this.delegate = delegate;
		this.columnMapper = columnMapper;
		this.sqlLogger = sqlLogger;
	}

	@Override
	public Project load(Resource source) throws ConfigurationException {
		Project project = delegate.load(source);
		for (DataMap dataMap : project.getDataMaps()) {
			disableEncryptedLocking(dataMap);
		}
		return project;
	}

	protected void disableEncryptedLocking(DataMap dataMap) {
		for (ObjEntity entity : dataMap.getObjEntities()) {
			if (entity.getLockType() == ObjEntity.LOCK_TYPE_OPTIMISTIC) {
				for (ObjAttribute attr : entity.getAttributes()) {
					if (attr.isUsedForLocking() &&
						attr.getDbAttribute() != null &&
						columnMapper.isEncrypted(attr.getDbAttribute().getEntity().getName(), attr.getDbAttribute().getName())) {

						String attrName = entity.getName() + "." + attr.getName();
						sqlLogger.logMessage("WARN: Encrypted attributes like '" + attrName + "' cannot be used for " +
								"optimistic locking. Locking will be disabled for this attribute.");

						attr.setUsedForLocking(false);
					}
				}
			}
		}
	}
}
