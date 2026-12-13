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

package org.apache.cayenne.dba.oracle;

import org.apache.cayenne.access.translator.select.DbAdapterDelegatedSelectTranslator;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.testdo.testmap.Painting;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.junit.jupiter.api.Assertions.assertTrue;

public class OracleSelectTranslatorIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT);

    // Oracle compares a CHAR column with a bound String without blank-padding, so the CHAR columns are trimmed,
    // including in the subqueries that are the arguments of EXISTS, ANY or ALL
    @Test
    public void charColumnTrimmedInSubquery() {
        String condition = "(select estimatedPrice from Painting where artist.artistName = 'artist4')";

        assertTrue(sql("from Painting where estimatedPrice > all " + condition).contains("RTRIM(a.ARTIST_NAME) = ?"));
        assertTrue(sql("from Painting where estimatedPrice = any " + condition).contains("RTRIM(a.ARTIST_NAME) = ?"));
        assertTrue(sql("from Painting where exists " + condition).contains("RTRIM(a.ARTIST_NAME) = ?"));
    }

    private static String sql(String query) {
        OracleAdapter adapter = env.adhocObjectFactory().newInstance(
                OracleAdapter.class,
                OracleAdapter.class.getName());
        ObjectSelect<Painting> select = ObjectSelect.parse(Painting.class, query);
        return new DbAdapterDelegatedSelectTranslator()
                .translate(select.resolve(env.mapping()), adapter, env.mapping())
                .sql();
    }
}
