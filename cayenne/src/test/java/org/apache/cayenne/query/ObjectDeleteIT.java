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

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.DeleteDenyException;
import org.apache.cayenne.ObjectContext;
import org.apache.cayenne.ObjectId;
import org.apache.cayenne.PersistenceState;
import org.apache.cayenne.access.DataContext;
import org.apache.cayenne.access.DataRowStore;
import org.apache.cayenne.access.ToManyHolder;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.test.jdbc.TableHelper;
import org.apache.cayenne.testdo.testmap.ArtGroup;
import org.apache.cayenne.testdo.testmap.Artist;
import org.apache.cayenne.testdo.testmap.Gallery;
import org.apache.cayenne.testdo.testmap.Painting;
import org.apache.cayenne.testdo.testmap.PaintingInfo;
import org.apache.cayenne.testdo.testmap.ROArtist;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.Types;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ObjectDeleteIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT);

    private TableHelper tArtist;
    private TableHelper tPainting;
    private TableHelper tPaintingInfo;
    private TableHelper tGallery;
    private TableHelper tGroup;
    private TableHelper tArtistGroup;
    private TableHelper tAward;

    @BeforeEach
    public void setUp() {
        tArtist = env.table("ARTIST", "ARTIST_ID", "ARTIST_NAME");
        tPainting = env.table("PAINTING", "PAINTING_ID", "PAINTING_TITLE", "ARTIST_ID", "GALLERY_ID")
                .setColumnTypes(Types.INTEGER, Types.VARCHAR, Types.BIGINT, Types.INTEGER);
        tPaintingInfo = env.table("PAINTING_INFO", "PAINTING_ID", "TEXT_REVIEW");
        tGallery = env.table("GALLERY", "GALLERY_ID", "GALLERY_NAME");
        tGroup = env.table("ARTGROUP", "GROUP_ID", "NAME", "PARENT_GROUP_ID")
                .setColumnTypes(Types.INTEGER, Types.VARCHAR, Types.INTEGER);
        tArtistGroup = env.table("ARTIST_GROUP", "ARTIST_ID", "GROUP_ID");
        tAward = env.table("AWARD", "AWARD_ID", "ARTIST_ID", "NAME");
    }

    private void createPaintings() throws Exception {
        tArtist.insert(1, "A1").insert(2, "A2").insert(3, "B3");
        tGallery.insert(1, "G1").insert(2, "G2");
        tPainting
                .insert(1, "P1", 1, 1)
                .insert(2, "P2", 1, 2)
                .insert(3, "P3", 2, 1)
                .insert(4, "P4", 2, null)
                .insert(5, "P5", null, null);
        tPaintingInfo.insert(1, "I1").insert(3, "I3").insert(5, "I5");
    }

    private List<Integer> ids(TableHelper table) throws Exception {
        return table.selectAll().stream().map(r -> ((Number) r[0]).intValue()).sorted().toList();
    }

    private List<Integer> paintings() throws Exception {
        return ids(tPainting);
    }

    private List<Integer> artists() throws Exception {
        return ids(tArtist);
    }

    @Test
    public void rootQualifier() throws Exception {
        createPaintings();
        assertEquals(2, ObjectDelete.of(Painting.class)
                .where(Painting.PAINTING_TITLE.in("P1", "P4"))
                .update(env.context()));
        assertEquals(List.of(2, 3, 5), paintings());
        assertEquals(List.of(3, 5), ids(tPaintingInfo));
    }

    @Test
    public void noQualifier() throws Exception {
        createPaintings();
        assertEquals(5, ObjectDelete.of(Painting.class).update(env.context()));
        assertEquals(List.of(), paintings());
        assertEquals(List.of(), ids(tPaintingInfo));
    }

    @Test
    public void noMatch() throws Exception {
        createPaintings();
        assertEquals(0, ObjectDelete.of(Painting.class).byIds(List.of()).update(env.context()));
        assertEquals(List.of(1, 2, 3, 4, 5), paintings());
    }

    @Test
    public void relatedQualifier() throws Exception {
        createPaintings();
        assertEquals(1, ObjectDelete.of(Painting.class)
                .where(Painting.ARTIST.dot(Artist.ARTIST_NAME).eq("A1"))
                .and(Painting.GALLERY.dot(Gallery.GALLERY_NAME).eq("G2"))
                .update(env.context()));
        assertEquals(List.of(1, 3, 4, 5), paintings());
    }

    @Test
    public void relatedQualifier_Or() throws Exception {
        createPaintings();

        // an inner join of ObjectSelect excludes the paintings with no gallery
        ObjectDelete delete = ObjectDelete.of(Painting.class)
                .where(Painting.GALLERY.dot(Gallery.GALLERY_NAME).eq("G2"))
                .or(Painting.PAINTING_TITLE.in("P1", "P5"));
        assertEquals(2, delete.update(env.context()));
        assertEquals(List.of(3, 4, 5), paintings());
    }

    @Test
    public void relatedQualifier_OuterJoin() throws Exception {
        createPaintings();
        assertEquals(3, ObjectDelete.of(Painting.class)
                .where("gallery+.galleryName = null or gallery+.galleryName = 'G2'")
                .update(env.context()));
        assertEquals(List.of(1, 3), paintings());
    }

    @Test
    public void relatedQualifier_SameTable() throws Exception {
        createPaintings();
        assertEquals(2, ObjectDelete.of(Painting.class)
                .where("artist.paintings.paintingTitle = 'P3'")
                .update(env.context()));
        assertEquals(List.of(1, 2, 5), paintings());
    }

    // aliases force separate joins of the same relationship
    @Test
    public void relatedQualifier_Aliases() throws Exception {
        createPaintings();
        assertEquals(2, ObjectDelete.of(Painting.class)
                .where("artist.paintings#p1.paintingTitle = 'P1' and artist.paintings#p2.paintingTitle = 'P2'")
                .update(env.context()));
        assertEquals(List.of(3, 4, 5), paintings());
    }

    @Test
    public void subqueryQualifier() throws Exception {
        createPaintings();
        assertEquals(1, ObjectDelete.of(Artist.class)
                .where("not exists (from Painting where artist = enclosing(self))")
                .update(env.context()));
        assertEquals(List.of(1, 2), artists());
    }

    @Test
    public void of_EntityName() throws Exception {
        createPaintings();
        assertEquals(1, ObjectDelete.of().entityName("Painting").byId(1).update(env.context()));
        assertEquals(List.of(2, 3, 4, 5), paintings());

        // the delete rules are applied
        assertEquals(List.of(3, 5), ids(tPaintingInfo));
    }

    @Test
    public void of_TableName() throws Exception {
        createPaintings();
        assertEquals(1, ObjectDelete.of()
                .entityName("db:PAINTING_INFO")
                .where("db:PAINTING_ID = 1")
                .update(env.context()));
        assertEquals(List.of(3, 5), ids(tPaintingInfo));
        assertEquals(List.of(1, 2, 3, 4, 5), paintings());
    }

    @Test
    public void of_NoRoot() throws Exception {
        createPaintings();
        CayenneRuntimeException e = assertThrows(CayenneRuntimeException.class,
                () -> ObjectDelete.of().update(env.context()));
        assertTrue(e.getMessage().contains("Undefined root entity"), e.getMessage());
        assertEquals(List.of(1, 2, 3, 4, 5), paintings());
    }

    @Test
    public void tableRoot() throws Exception {
        createPaintings();
        assertEquals(2, ObjectDelete.parse("delete from db:PAINTING_INFO where painting.artist.ARTIST_NAME like 'A%'")
                .update(env.context()));
        assertEquals(List.of(5), ids(tPaintingInfo));
    }

    @Test
    public void parsed() throws Exception {
        createPaintings();
        assertEquals(2, ObjectDelete.parse("delete from Painting where artist.artistName = $name", "A2")
                .update(env.context()));
        assertEquals(List.of(1, 2, 5), paintings());
    }

    @Test
    public void readOnlyEntity() throws Exception {
        createPaintings();
        assertThrows(CayenneRuntimeException.class, () -> ObjectDelete.of(ROArtist.class).update(env.context()));
        assertEquals(List.of(1, 2, 3), artists());
    }

    @Test
    public void readOnlyEntity_ViaCascade() throws Exception {
        createPaintings();
        ObjEntity info = env.project().objEntity(env.mapping().entity(PaintingInfo.class));
        info.setReadOnly(true);
        env.recompile();
        try {
            assertThrows(CayenneRuntimeException.class, () -> ObjectDelete.of(Painting.class).update(env.context()));
            assertEquals(List.of(1, 2, 3, 4, 5), paintings());
            assertEquals(3, tPaintingInfo.getRowCount());
        } finally {
            info.setReadOnly(false);
            env.recompile();
        }
    }

    @Test
    public void denyRule() throws Exception {
        createPaintings();

        DeleteDenyException e = assertThrows(DeleteDenyException.class,
                () -> ObjectDelete.of(Gallery.class).update(env.context()));
        assertTrue(e.getMessage().contains("Gallery.paintings"), e.getMessage());
        assertEquals(2, tGallery.getRowCount());

        tGallery.insert(3, "G3");
        assertEquals(1, ObjectDelete.of(Gallery.class).byId(3).update(env.context()));
        assertEquals(2, tGallery.getRowCount());
    }

    @Test
    public void nullifyRule_JoinTableAndSelfReference() throws Exception {
        tArtist.insert(1, "A1");
        tGroup.insert(1, "G1", null).insert(2, "G2", 1).insert(3, "G3", 2);
        tArtistGroup.insert(1, 1).insert(1, 2);

        assertEquals(1, ObjectDelete.of(ArtGroup.class).where(ArtGroup.NAME.eq("G1")).update(env.context()));

        List<Object[]> groups = tGroup.selectAll();
        assertEquals(2, groups.size());
        for (Object[] group : groups) {
            if (((Number) group[0]).intValue() == 2) {
                assertNull(group[2]);
            } else {
                assertEquals(2, ((Number) group[2]).intValue());
            }
        }
        assertEquals(1, tArtistGroup.getRowCount());
        assertEquals(1, tArtist.getRowCount());
    }

    // needs temporary tables, as the groups are found via the join table, whose rows must be deleted before them
    @Test
    public void cascadeRule_JoinTable() throws Exception {
        createPaintings();
        tGroup.insert(1, "G1", null).insert(2, "G2", 1).insert(3, "G3", null);
        tArtistGroup.insert(1, 1).insert(2, 3);

        assertEquals(1, ObjectDelete.of(Artist.class).where(Artist.ARTIST_NAME.eq("A1")).update(env.context()));
        assertEquals(List.of(2, 3), artists());
        assertEquals(List.of(3, 4, 5), paintings());
        assertEquals(List.of(3, 5), ids(tPaintingInfo));
        assertEquals(List.of(2, 3), ids(tGroup));
        assertEquals(1, tArtistGroup.getRowCount());
    }

    // the qualifier uses the table changed by the "Cascade" rule
    @Test
    public void cascadeRule_QualifierConflict() throws Exception {
        createPaintings();
        assertEquals(1, ObjectDelete.of(Painting.class)
                .where("paintingInfo.textReview like 'I3%'")
                .update(env.context()));
        assertEquals(List.of(1, 2, 4, 5), paintings());
        assertEquals(List.of(1, 5), ids(tPaintingInfo));
    }

    @Test
    public void denyRule_TemporaryTables() throws Exception {
        createPaintings();
        tAward.insert(1, 1, "AW1");

        assertThrows(DeleteDenyException.class, () -> ObjectDelete.of(Artist.class).update(env.context()));
        assertEquals(List.of(1, 2, 3), artists());
        assertEquals(List.of(1, 2, 3, 4, 5), paintings());

        // the temporary tables of the previous query don't get in the way
        assertEquals(2, ObjectDelete.of(Artist.class).byIds(2, 3).update(env.context()));
        assertEquals(List.of(1), artists());
    }

    @Test
    public void iterator() throws Exception {
        createPaintings();
        ObjectDelete delete = ObjectDelete.of(Painting.class);

        assertThrows(CayenneRuntimeException.class, () -> env.context().iterator(delete));

        // the transaction is committed regardless of the exception
        env.runtime().performInTransaction(() ->
                assertThrows(CayenneRuntimeException.class, () -> env.context().iterator(delete)));

        assertEquals(List.of(1, 2, 3, 4, 5), paintings());
    }

    @Test
    public void withinTransaction() throws Exception {
        createPaintings();

        assertThrows(CayenneRuntimeException.class, () -> env.runtime().performInTransaction(() -> {
            assertEquals(1, ObjectDelete.of(Artist.class).byId(1).update(env.context()));
            assertEquals(1, ObjectDelete.of(Artist.class).byId(2).update(env.context()));
            assertEquals(1, ObjectDelete.of(Painting.class).update(env.context()));
            throw new IllegalStateException("rollback");
        }));

        assertEquals(List.of(1, 2, 3), artists());
        assertEquals(List.of(1, 2, 3, 4, 5), paintings());
    }

    // the temporary tables must not block the other connections, such as those generating the primary keys
    @Test
    public void withinTransaction_InsertAfterDelete() throws Exception {
        createPaintings();
        DataContext context = env.context();

        env.runtime().performInTransaction(() -> {
            ObjectDelete.of(Artist.class).byId(1).update(context);

            // enough objects to run out of the cached primary keys
            for (int i = 0; i < 25; i++) {
                context.newObject(Artist.class).setArtistName("new" + i);
            }
            context.commitChanges();
            return null;
        });

        assertEquals(27, tArtist.getRowCount());
    }

    @Test
    public void objectsInContext() throws Exception {
        createPaintings();
        DataContext context = env.context();

        Artist a1 = ObjectSelect.of(Artist.class).byId(1).selectOne(context);
        Painting p1 = ObjectSelect.of(Painting.class).byId(1).selectOne(context);
        Painting p3 = ObjectSelect.of(Painting.class).byId(3).selectOne(context);
        Painting p5 = ObjectSelect.of(Painting.class).byId(5).selectOne(context);
        p1.setPaintingTitle("changed");
        p5.setPaintingTitle("changed");
        Artist unsaved = context.newObject(Artist.class);
        unsaved.setArtistName("new");

        assertEquals(1, ObjectDelete.of(Artist.class).byId(1).refreshContext().update(context));

        assertEquals(PersistenceState.TRANSIENT, a1.getPersistenceState());
        assertNull(a1.getObjectContext());
        assertEquals(PersistenceState.TRANSIENT, p1.getPersistenceState());
        assertEquals(PersistenceState.COMMITTED, p3.getPersistenceState());
        assertEquals(PersistenceState.MODIFIED, p5.getPersistenceState());
        assertEquals(PersistenceState.NEW, unsaved.getPersistenceState());
        assertNull(ObjectSelect.of(Artist.class).byId(1).selectOne(context));

        context.commitChanges();
        assertEquals(List.of(3, 4, 5), paintings());
        assertEquals(3, tArtist.getRowCount());
    }

    @Test
    public void objectsInContext_Nullified() throws Exception {
        tGroup.insert(1, "G1", null).insert(2, "G2", 1);
        DataContext context = env.context();
        ArtGroup g2 = ObjectSelect.of(ArtGroup.class).byId(2).selectOne(context);
        assertEquals("G1", g2.getParentGroup().getName());

        ObjectDelete.of(ArtGroup.class).byId(1).refreshContext().update(context);
        assertEquals(PersistenceState.HOLLOW, g2.getPersistenceState());
        assertNull(g2.getParentGroup());
    }

    @Test
    public void objectsInContext_NoRefresh() throws Exception {
        createPaintings();
        DataContext context = env.context();
        Painting p1 = ObjectSelect.of(Painting.class).byId(1).selectOne(context);

        assertEquals(1, ObjectDelete.of(Painting.class).byId(1).update(context));
        assertEquals(PersistenceState.COMMITTED, p1.getPersistenceState());
        assertSame(context, p1.getObjectContext());
        assertNotNull(context.getObjectStore().getDataRowCache().getCachedSnapshot(p1.getObjectId()));
        assertEquals(List.of(2, 3, 4, 5), paintings());
        assertEquals(List.of(3, 5), ids(tPaintingInfo));
    }

    @Test
    public void relationshipsInContext() throws Exception {
        createPaintings();
        DataContext context = env.context();

        Artist a1 = ObjectSelect.of(Artist.class).byId(1).selectOne(context);
        Artist a2 = ObjectSelect.of(Artist.class).byId(2).selectOne(context);
        Gallery g1 = ObjectSelect.of(Gallery.class).byId(1).selectOne(context);
        Painting p2 = ObjectSelect.of(Painting.class).byId(2).selectOne(context);
        assertEquals(2, a1.getPaintings().size());
        assertEquals(2, g1.getPaintings().size());

        ObjectDelete.of(Painting.class).byIds(1, 3).refreshContext().update(context);

        assertEquals(List.of(p2), a1.getPaintings());
        assertEquals(List.of(), g1.getPaintings());

        // the unresolved ones stay this way
        assertTrue(((ToManyHolder<?>) a2.getPaintings()).isFault());

        // not a change to commit
        assertEquals(PersistenceState.COMMITTED, a1.getPersistenceState());
        assertEquals(PersistenceState.COMMITTED, g1.getPersistenceState());
        assertFalse(context.hasChanges());
    }

    @Test
    public void relationshipsInContext_ViaCascade() throws Exception {
        createPaintings();
        DataContext context = env.context();
        Gallery g1 = ObjectSelect.of(Gallery.class).byId(1).selectOne(context);
        Painting p3 = ObjectSelect.of(Painting.class).byId(3).selectOne(context);
        assertEquals(2, g1.getPaintings().size());

        ObjectDelete.of(Artist.class).byId(1).refreshContext().update(context);
        assertEquals(List.of(p3), g1.getPaintings());
    }

    @Test
    public void relationshipsInContext_ToOne() throws Exception {
        createPaintings();
        DataContext context = env.context();
        Painting p1 = ObjectSelect.of(Painting.class).byId(1).selectOne(context);
        assertEquals("I1", p1.getPaintingInfo().getTextReview());

        ObjectDelete.of(PaintingInfo.class).byId(1).refreshContext().update(context);
        assertNull(p1.getPaintingInfo());
        assertFalse(context.hasChanges());
    }

    @Test
    public void relationshipsInContext_JoinTable() throws Exception {
        tArtist.insert(1, "A1");
        tGroup.insert(1, "G1", null).insert(2, "G2", null);
        tArtistGroup.insert(1, 1).insert(1, 2);
        DataContext context = env.context();
        Artist a1 = ObjectSelect.of(Artist.class).byId(1).selectOne(context);
        ArtGroup g2 = ObjectSelect.of(ArtGroup.class).byId(2).selectOne(context);
        assertEquals(2, a1.getGroups().size());

        ObjectDelete.of(ArtGroup.class).byId(1).refreshContext().update(context);
        assertEquals(List.of(g2), a1.getGroups());
    }

    @Test
    public void relationshipsInNestedContexts() throws Exception {
        createPaintings();
        DataContext parent = env.context();
        ObjectContext child = env.runtime().newContext(parent);

        Artist childArtist = ObjectSelect.of(Artist.class).byId(1).selectOne(child);
        Artist parentArtist = ObjectSelect.of(Artist.class).byId(1).selectOne(parent);
        assertEquals(2, childArtist.getPaintings().size());
        assertEquals(2, parentArtist.getPaintings().size());

        ObjectDelete.of(Painting.class).byId(1).refreshContext().update(child);
        assertEquals(1, childArtist.getPaintings().size());
        assertEquals(1, parentArtist.getPaintings().size());
    }

    @Test
    public void objectsInNestedContexts() throws Exception {
        createPaintings();
        DataContext parent = env.context();
        ObjectContext child = env.runtime().newContext(parent);

        Painting childPainting = ObjectSelect.of(Painting.class).byId(1).selectOne(child);
        Painting parentPainting = ObjectSelect.of(Painting.class).byId(1).selectOne(parent);
        Painting childPainting2 = ObjectSelect.of(Painting.class).byId(2).selectOne(child);

        assertEquals(1, ObjectDelete.of(Painting.class).byId(1).refreshContext().update(child));
        assertEquals(PersistenceState.TRANSIENT, childPainting.getPersistenceState());
        assertEquals(PersistenceState.TRANSIENT, parentPainting.getPersistenceState());
        assertEquals(PersistenceState.COMMITTED, childPainting2.getPersistenceState());
    }

    @Test
    public void sharedCacheSnapshots() throws Exception {
        createPaintings();
        DataContext context = env.context();
        ObjectId id1 = ObjectSelect.of(Painting.class).byId(1).selectOne(context).getObjectId();
        ObjectId id2 = ObjectSelect.of(Painting.class).byId(2).selectOne(context).getObjectId();
        DataRowStore cache = context.getObjectStore().getDataRowCache();
        assertNotNull(cache.getCachedSnapshot(id1));

        // a context that has none of the objects
        ObjectDelete.of(Painting.class).byId(1).refreshContext().update(env.runtime().newContext());
        assertNull(cache.getCachedSnapshot(id1));
        assertNotNull(cache.getCachedSnapshot(id2));
    }
}
