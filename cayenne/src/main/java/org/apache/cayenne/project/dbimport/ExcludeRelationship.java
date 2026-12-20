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

package org.apache.cayenne.project.dbimport;

// TODO: CAY-2391 relationship excludes match generated relationship names. A limited, temporary feature,
// only available in the Maven, Gradle and Ant configs, waiting for a better solution
/**
 * @since 4.1.
 */
public class ExcludeRelationship extends PatternParam{

    public ExcludeRelationship(){

    }

    public ExcludeRelationship(String pattern){
        super(pattern);
    }
}
