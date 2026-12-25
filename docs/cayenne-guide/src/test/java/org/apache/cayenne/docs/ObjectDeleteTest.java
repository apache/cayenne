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

package org.apache.cayenne.docs;

import org.apache.cayenne.PersistenceState;
import org.apache.cayenne.docs.persistent.Artist;
import org.apache.cayenne.docs.persistent.Gallery;
import org.apache.cayenne.docs.persistent.Painting;
import org.apache.cayenne.query.ObjectDelete;
import org.apache.cayenne.query.ObjectSelect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ObjectDeleteTest extends BaseTest {

    @BeforeEach
    public void createData() {
        createArtistsDataSet();
    }

    @Test
    public void delete() {
        // tag::delete[]
        int count = ObjectDelete.of(Painting.class)
                .where(Painting.ARTIST.dot(Artist.NAME).eq("Dali"))
                .and(Painting.GALLERY.dot(Gallery.NAME).eq("Prado"))
                .update(context);
        // end::delete[]

        assertEquals(1, count);
        assertEquals(3, ObjectSelect.of(Painting.class).selectCount(context));
    }

    @Test
    public void parse() {
        // tag::parse[]
        int count = ObjectDelete
                .parse("delete from Artist where name like $name", "Pablo%")
                .update(context);
        // end::parse[]

        // the paintings are deleted per "Cascade" rule
        assertEquals(1, count);
        assertEquals(2, ObjectSelect.of(Painting.class).selectCount(context));
    }

    @Test
    public void refreshList() {
        // tag::refreshList[]
        List<Painting> paintings = ObjectSelect.of(Painting.class).select(context);

        ObjectDelete.of(Painting.class)
                .where(Painting.GALLERY.dot(Gallery.NAME).eq("Prado"))
                .update(context);

        paintings.removeIf(p -> p.getPersistenceState() == PersistenceState.TRANSIENT);
        // end::refreshList[]

        List<Painting> remaining = ObjectSelect.of(Painting.class).select(context);
        assertEquals(Set.copyOf(remaining), Set.copyOf(paintings));
        assertTrue(remaining.size() < 4);
    }

    @Test
    public void databaseOnly() {
        // tag::databaseOnly[]
        ObjectDelete.of(Painting.class)
                .where(Painting.GALLERY.isNull())
                .databaseOnly()
                .update(context);
        // end::databaseOnly[]

        assertEquals(3, ObjectSelect.of(Painting.class).selectCount(context));
    }
}
