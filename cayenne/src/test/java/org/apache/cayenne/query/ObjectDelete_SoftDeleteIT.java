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

package org.apache.cayenne.query;

import org.apache.cayenne.CoreModule;
import org.apache.cayenne.test.jdbc.TableHelper;
import org.apache.cayenne.testdo.soft_delete.HardDelete;
import org.apache.cayenne.testdo.soft_delete.SoftDelete;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ObjectDelete_SoftDeleteIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv
            .forProject(CayenneProjects.SOFT_DELETE_PROJECT)
            .withExtraModules(b -> CoreModule.extend(b).softDeleteIfColumnPresent("DELETED"));

    @Test
    public void rowsAreFlagged() throws Exception {
        TableHelper tSoftDelete = env.table("SOFT_DELETE", "ID", "NAME");
        tSoftDelete.insert(1, "a").insert(2, "b").insert(3, "a");

        ObjectDelete delete = ObjectDelete.of(SoftDelete.class).where(SoftDelete.NAME.eq("a"));
        assertEquals(2, delete.update(env.context()));
        assertEquals(3, tSoftDelete.getRowCount());
        assertEquals(1, ObjectSelect.of(SoftDelete.class).selectCount(env.context()));

        // the entity qualifier excludes the rows already deleted
        assertEquals(0, delete.update(env.context()));
    }

    @Test
    public void rowsWithoutFlagAreDeleted() throws Exception {
        TableHelper tHardDelete = env.table("HARD_DELETE", "ID", "NAME");
        tHardDelete.insert(1, "a").insert(2, "b");

        assertEquals(1, ObjectDelete.of(HardDelete.class).where(HardDelete.NAME.eq("a")).update(env.context()));
        assertEquals(1, tHardDelete.getRowCount());
    }
}
