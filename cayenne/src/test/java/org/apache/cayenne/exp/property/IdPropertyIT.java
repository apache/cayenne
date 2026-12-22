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

package org.apache.cayenne.exp.property;

import java.util.List;

import org.apache.cayenne.Cayenne;
import org.apache.cayenne.access.DataContext;
import org.apache.cayenne.exp.Expression;
import org.apache.cayenne.exp.ExpressionFactory;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.test.jdbc.TableHelper;
import org.apache.cayenne.testdo.testmap.Artist;
import org.apache.cayenne.testdo.testmap.Painting;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.junit.jupiter.api.Assertions.*;

public class IdPropertyIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT);

    private DataContext context;

    @BeforeEach
    public void createArtistsDataSet() throws Exception {
        context = env.context();
        TableHelper tArtist = env.table("ARTIST", "ARTIST_ID", "ARTIST_NAME", "DATE_OF_BIRTH");

        long dateBase = System.currentTimeMillis();
        int artistCount = 4;
        for (int i = 1; i <= artistCount; i++) {
            tArtist.insert(i, "artist" + i, new java.sql.Date(dateBase + 10000 * i));
        }

        TableHelper tGallery = env.table("GALLERY", "GALLERY_ID", "GALLERY_NAME");
        tGallery.insert(1, "tate modern");

        TableHelper tPaintings = env.table("PAINTING", "PAINTING_ID", "PAINTING_TITLE", "ARTIST_ID", "GALLERY_ID");
        for (int i = 1; i <= 16; i++) {
            tPaintings.insert(i, "painting" + i, i % artistCount + 1, 1);
        }
    }

    @Test
    public void filterDb() {
        List<Artist> artists = ObjectSelect.of(Artist.class)
                .where(Artist.ARTIST_ID_PK_PROPERTY.gt(2L))
                .select(context);
        assertEquals(2, artists.size());
    }

    @Test
    public void filterDbRelated() {
        List<Artist> artists = ObjectSelect.of(Artist.class)
                .where(Artist.PAINTINGS.dot(Painting.PAINTING_ID_PK_PROPERTY).gt(13))
                .select(context);
        assertEquals(3, artists.size());
    }

    @Test
    public void filterInMemory() {
        List<Artist> artists = Artist.ARTIST_ID_PK_PROPERTY.gt(2L)
                .filterObjects(ObjectSelect.of(Artist.class).select(context));
        assertEquals(2, artists.size());
    }

    @Test
    public void filterInMemoryRelated() {
        Expression exp = Artist.PAINTINGS.dot(Painting.PAINTING_ID_PK_PROPERTY).gt(13);
        List<Artist> artists = exp
                .filterObjects(ObjectSelect.of(Artist.class).select(context));
        assertEquals(3, artists.size());
    }

    @Test
    public void filterInMemoryAliased() {
        Expression exp = Artist.PAINTINGS.alias("p").dot(Painting.PAINTING_ID_PK_PROPERTY).gt(13);
        List<Artist> artists = exp
                .filterObjects(ObjectSelect.of(Artist.class).select(context));
        assertEquals(3, artists.size());
    }

    @Test
    public void orderingDb() {
        List<Painting> paintings = ObjectSelect.of(Painting.class)
                .orderBy(Painting.PAINTING_ID_PK_PROPERTY.desc())
                .select(context);

        assertEquals(16, paintings.size());
        assertEquals(16L, Cayenne.longPKForObject(paintings.get(0)));
        assertEquals(1L, Cayenne.longPKForObject(paintings.get(15)));
    }

    @Test
    public void orderingDbRelated() {
        List<Painting> paintings = ObjectSelect.of(Painting.class)
                .orderBy(Painting.ARTIST.dot(Artist.ARTIST_ID_PK_PROPERTY).asc())
                .select(context);

        assertEquals(16, paintings.size());
        assertEquals(1L, Cayenne.longPKForObject(paintings.get(0).getArtist()));
        assertEquals(4L, Cayenne.longPKForObject(paintings.get(15).getArtist()));
    }

    @Test
    public void orderingInMemory() {
        List<Painting> paintings = ObjectSelect.of(Painting.class)
                .select(context);
        Painting.PAINTING_ID_PK_PROPERTY.desc().orderList(paintings);

        assertEquals(16, paintings.size());
        assertEquals(16L, Cayenne.longPKForObject(paintings.get(0)));
        assertEquals(1L, Cayenne.longPKForObject(paintings.get(15)));
    }

    @Test
    public void orderingInMemoryRelated() {
        List<Painting> paintings = ObjectSelect.of(Painting.class)
                .select(context);
        Painting.ARTIST.dot(Artist.ARTIST_ID_PK_PROPERTY).asc().orderList(paintings);

        assertEquals(16, paintings.size());
        assertEquals(1L, Cayenne.longPKForObject(paintings.get(0).getArtist()));
        assertEquals(4L, Cayenne.longPKForObject(paintings.get(15).getArtist()));
    }

    @Test
    public void columnQuery() {
        List<Long> ids = ObjectSelect.of(Artist.class).column(Artist.ARTIST_ID_PK_PROPERTY)
                .orderBy(Artist.ARTIST_ID_PK_PROPERTY.desc())
                .select(context);
        assertEquals(4, ids.size());
        assertEquals(Long.valueOf(1L), ids.get(3));
        assertEquals(Long.valueOf(2L), ids.get(2));
        assertEquals(Long.valueOf(3L), ids.get(1));
        assertEquals(Long.valueOf(4L), ids.get(0));
    }

    @Test
    public void columnQueryWithGroupBy() {
        List<Object[]> ids = ObjectSelect.of(Artist.class).columns(Artist.ARTIST_ID_PK_PROPERTY, Artist.PAINTINGS.count())
                .orderBy(Artist.ARTIST_ID_PK_PROPERTY.asc())
                .select(context);
        assertEquals(4, ids.size());
        assertEquals(1L, ids.get(0)[0]);
        assertEquals(2L, ids.get(1)[0]);
        assertEquals(3L, ids.get(2)[0]);
        assertEquals(4L, ids.get(3)[0]);
    }

    @Test
    public void filterDirectAttributeExpression() {
        List<Artist> artists = ObjectSelect.of(Artist.class)
                .where(ExpressionFactory.matchDbIdExp("ARTIST_ID", 2))
                .select(context);
        assertEquals(1, artists.size());
    }

    @Test
    public void filterStringExpression() {
        List<Painting> paintings = ObjectSelect.of(Painting.class)
                .where(ExpressionFactory.exp("dbid:artist.ARTIST_ID in (1)"))
                .select(context);
        assertEquals(4, paintings.size());
    }

    @Test
    public void filterByObjectId() {
        Artist artist = ObjectSelect.of(Artist.class).selectFirst(context);
        assertNotNull(artist);

        List<Painting> paintings = ObjectSelect.of(Painting.class)
                .where(Painting.ARTIST.dot(Artist.ARTIST_ID_PK_PROPERTY).eq(artist.getObjectId()))
                .select(context);
        assertEquals(4, paintings.size());
    }

    @Test
    public void evaluateObject() {
        Expression exp = Painting.ARTIST.dot(Artist.ARTIST_ID_PK_PROPERTY).getExpression();
        Painting painting = ObjectSelect.of(Painting.class).selectFirst(context);
        Object result = exp.evaluate(painting);
        assertNotNull(result);
        assertInstanceOf(Long.class, result);
        assertEquals(painting.getArtist().getObjectId().getIdSnapshot().get("ARTIST_ID"), result);
    }

    @Test
    public void evaluateCollection() {
        Expression exp = Painting.ARTIST.dot(Artist.ARTIST_ID_PK_PROPERTY).getExpression();
        List<Painting> paintings = ObjectSelect.of(Painting.class).select(context);
        Object result = exp.evaluate(paintings);
        assertNotNull(result);
        assertInstanceOf(List.class, result);
        @SuppressWarnings("unchecked")
        List<Long> ids = (List<Long>)result;
        assertEquals(paintings.size(), ids.size());
        for(int i=0; i<paintings.size(); i++) {
            assertEquals(paintings.get(i).getArtist().getObjectId().getIdSnapshot().get("ARTIST_ID"), ids.get(i));
        }
    }

    @Test
    public void evaluateEntity() {
        Expression exp = Painting.ARTIST.dot(Artist.ARTIST_ID_PK_PROPERTY).getExpression();
        CompiledEntity painting = context.getMapping().entity(Painting.class);
        Object result = exp.evaluate(painting);
        assertNotNull(result);
        assertInstanceOf(CompiledColumn.class, result);
        CompiledColumn pk = (CompiledColumn) result;
        assertEquals("ARTIST_ID", pk.name());
        assertTrue(pk.isPrimaryKey());
    }

    @Test
    public void evaluateEntityAlias() {
        CompiledEntity painting = context.getMapping().entity(Painting.class);
        CompiledEntity artist = context.getMapping().entity(Artist.class);
        Object result = Painting.ARTIST.alias("a").dot(Artist.ARTIST_ID_PK_PROPERTY).getExpression().evaluate(painting);
        assertSame(artist.table().column("ARTIST_ID"), result);
    }

    @Test
    public void evaluateRootEntity() {
        CompiledEntity artist = context.getMapping().entity(Artist.class);
        Object result = Artist.ARTIST_ID_PK_PROPERTY.getExpression().evaluate(artist);
        assertSame(artist.table().column("ARTIST_ID"), result);
    }

    @Test
    public void evaluateObjEntityAlias() {
        ObjEntity painting = env.project().objEntity(context.getMapping().entity(Painting.class));
        ObjEntity artist = env.project().objEntity(context.getMapping().entity(Artist.class));
        Object result = Painting.ARTIST.alias("a").dot(Artist.ARTIST_ID_PK_PROPERTY).getExpression().evaluate(painting);
        assertSame(artist.getDbEntity().getAttribute("ARTIST_ID"), result);
    }

    @Test
    public void evaluateRootObjEntity() {
        ObjEntity artist = env.project().objEntity(context.getMapping().entity(Artist.class));
        Object result = Artist.ARTIST_ID_PK_PROPERTY.getExpression().evaluate(artist);
        assertSame(artist.getDbEntity().getAttribute("ARTIST_ID"), result);
    }
}
