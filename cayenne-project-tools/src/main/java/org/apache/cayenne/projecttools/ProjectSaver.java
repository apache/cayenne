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

import org.apache.cayenne.project.Project;

import java.io.File;

/**
 * Defines API of a project saver.
 * 
 * @since 3.1
 */
public interface ProjectSaver {

    /**
     * Saves the project XML to the file of its current configuration URL. Since the file name is determined using a
     * naming convention based on the project name, if the project was renamed, the old file is deleted. After saving,
     * resets the configuration URL of the project to the saved file.
     */
    void save(Project project);

    /**
     * Saves the project XML to the given directory. Does not delete the old file. After saving, resets the
     * configuration URL of the project to the saved file.
     *
     * @since 6.0 takes a File instead of a Resource
     */
    void saveAs(Project project, File directory);
}
