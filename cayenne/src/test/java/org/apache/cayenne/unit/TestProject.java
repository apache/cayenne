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

import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.di.Module;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectMerger;

import java.util.Collection;
import java.util.function.Consumer;

/**
 * The authored project of a test runtime. The runtime compiles its DataMaps on startup and keeps only the compiled
 * mapping, so the tests that change the authored model get the maps from here. Captured on startup by a
 * {@link ProjectMerger} decorator bound with {@link #module(TestProject)}. A runtime built with a TestProject that
 * already holds a project uses that project instead of the one it loads, so the changes of the authored model are
 * applied by building a new runtime with the same TestProject.
 */
public class TestProject {

    private final Consumer<Project> onLoad;
    private Project project;

    public TestProject() {
        this(p -> {});
    }

    /**
     * @param onLoad a callback to change the project once it is loaded, before it is compiled by the runtime
     */
    public TestProject(Consumer<Project> onLoad) {
        this.onLoad = onLoad;
    }

    public static Module module() {
        return module(new TestProject());
    }

    public static Module module(TestProject project) {
        return b -> {
            b.bind(TestProject.class).toInstance(project);
            b.decorate(ProjectMerger.class).before(CapturingProjectMerger.class);
        };
    }

    public static TestProject of(CayenneRuntime runtime) {
        return runtime.getInjector().getInstance(TestProject.class);
    }

    public Project project() {
        return project;
    }

    public Collection<DataMap> dataMaps() {
        return project.getDataMaps();
    }

    public DataMap dataMap(String name) {
        DataMap map = project.getDataMap(name);
        if (map == null) {
            throw new IllegalArgumentException("Unknown DataMap: " + name);
        }
        return map;
    }

    /**
     * Returns the authored entity a compiled entity was compiled from.
     */
    public ObjEntity objEntity(CompiledEntity entity) {
        return dataMap(entity.map().name()).getObjEntity(entity.name());
    }

    /**
     * Returns the authored entity a compiled table was compiled from.
     */
    public DbEntity dbEntity(CompiledTable table) {
        return dataMap(table.map().name()).getDbEntity(table.name());
    }

    static class CapturingProjectMerger implements ProjectMerger {

        private final ProjectMerger delegate;
        private final TestProject testProject;

        public CapturingProjectMerger(@Inject ProjectMerger delegate, @Inject TestProject testProject) {
            this.delegate = delegate;
            this.testProject = testProject;
        }

        @Override
        public Project merge(Project... projects) {
            if (testProject.project == null) {
                Project merged = delegate.merge(projects);
                testProject.onLoad.accept(merged);
                testProject.project = merged;
            }

            return testProject.project;
        }
    }
}
