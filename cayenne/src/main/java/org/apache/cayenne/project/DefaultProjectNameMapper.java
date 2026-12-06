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

import java.net.URL;

/**
 * Maps the project names to the "cayenne-&lt;name&gt;.xml" file names.
 *
 * @since 6.0
 */
public class DefaultProjectNameMapper implements ProjectNameMapper {

	private static final String DEFAULT_NAME = "cayenne";
	private static final String CAYENNE_PREFIX = "cayenne-";
	private static final String CAYENNE_SUFFIX = ".xml";

	@Override
	public String fileName(String projectName) {
		if (projectName == null) {
			throw new NullPointerException("Null Project name");
		}

		return CAYENNE_PREFIX + projectName + CAYENNE_SUFFIX;
	}

	@Override
	public String projectName(URL url) {

		String path = url.getPath();
		if (path == null || path.isEmpty()) {
			return null;
		}

		int lastSlash = path.lastIndexOf('/');
		if (lastSlash >= 0) {

			if (lastSlash == path.length() - 1) {
				return null;
			}

			path = path.substring(lastSlash + 1);
		}

		// a project always has a name
		if (!path.startsWith(CAYENNE_PREFIX) || !path.endsWith(CAYENNE_SUFFIX)) {
			return DEFAULT_NAME;
		}

		return path.substring(CAYENNE_PREFIX.length(), path.length() - CAYENNE_SUFFIX.length());
	}
}
