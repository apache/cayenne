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
package org.apache.cayenne.docs.commitlog;

import org.apache.cayenne.ObjectId;
import org.apache.cayenne.commitlog.meta.CommitLogEntity;
import org.apache.cayenne.commitlog.meta.CommitLogEntityFactory;
import org.apache.cayenne.map.compiled.CompiledMapping;

// tag::content[]
public class MyEntityFactory implements CommitLogEntityFactory {

    @Override
    public CommitLogEntity getEntity(CompiledMapping mapping, ObjectId id) {

        // the returned CommitLogEntity defines whether the entity and its individual properties are included
        boolean entityIncluded = !"Painting".equals(id.getEntityName());

        return new CommitLogEntity() {

            @Override
            public boolean isIncluded() {
                return entityIncluded;
            }

            @Override
            public boolean isIncluded(String property) {
                // all the properties of the excluded entity must be excluded as well
                return entityIncluded;
            }

            @Override
            public boolean isConfidential(String property) {
                return false;
            }
        };
    }
}
// end::content[]
