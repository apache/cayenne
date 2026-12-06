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
package org.apache.cayenne.projecttools;

import org.apache.cayenne.project.ProjectNameMapper;
import org.apache.cayenne.project.DefaultProjectNameMapper;
import org.apache.cayenne.di.Binder;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.projecttools.upgrade.DefaultProjectUpgrader;
import org.apache.cayenne.projecttools.upgrade.ProjectUpgrader;
import org.apache.cayenne.projecttools.validation.DefaultProjectValidator;
import org.apache.cayenne.projecttools.validation.ProjectValidator;

/**
 * A dependency injection (DI) module contributing configuration related to Cayenne mapping project manipulation to a
 * DI container.
 *
 * @since 4.0
 */
public class ProjectToolsModule implements Module {

    public void configure(Binder binder) {
        binder.bind(ProjectSaver.class).to(FileProjectSaver.class);
        binder.bind(ProjectValidator.class).to(DefaultProjectValidator.class);
        binder.bind(ProjectNodeParentGetter.class).to(DefaultProjectNodeParentGetter.class);
        binder.bind(ProjectNameMapper.class).to(DefaultProjectNameMapper.class);

        binder.bind(ProjectUpgrader.class).to(DefaultProjectUpgrader.class);
    }
}
