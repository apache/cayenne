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

package org.apache.cayenne.access;

import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.DataRow;
import org.apache.cayenne.DataRowLayout;
import org.apache.cayenne.ObjectId;
import org.apache.cayenne.PersistenceState;
import org.apache.cayenne.Persistent;
import org.apache.cayenne.access.translator.BatchTranslator;
import org.apache.cayenne.access.translator.ProcedureTranslator;
import org.apache.cayenne.access.translator.SQLTemplateTranslator;
import org.apache.cayenne.access.translator.SelectTranslator;
import org.apache.cayenne.dba.JdbcPkGenerator;
import org.apache.cayenne.di.Injector;
import org.apache.cayenne.di.Key;
import org.apache.cayenne.dba.PkGenerator;
import org.apache.cayenne.map.compiled.CompiledColumn;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.query.ObjectSelect;
import org.apache.cayenne.query.SQLQuery;
import org.apache.cayenne.test.jdbc.TableHelper;
import org.apache.cayenne.testdo.testmap.Artist;
import org.apache.cayenne.testdo.testmap.Painting;
import org.apache.cayenne.unit.CayenneProjects;
import org.apache.cayenne.unit.CayenneTestsEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.Types;
import java.util.Map;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class DataContextExtrasIT {

    @RegisterExtension
    static final CayenneTestsEnv env = CayenneTestsEnv.forProject(CayenneProjects.TESTMAP_PROJECT);

    private DataContext context;

    private TableHelper tArtist;
    private TableHelper tPainting;

    @BeforeEach
    public void setUp() throws Exception {
        context = env.context();
        tArtist = env.table("ARTIST", "ARTIST_ID", "ARTIST_NAME");

        tPainting = env.table("PAINTING").setColumns(
                "PAINTING_ID",
                "ARTIST_ID",
                "PAINTING_TITLE",
                "ESTIMATED_PRICE").setColumnTypes(
                Types.INTEGER,
                Types.BIGINT,
                Types.VARCHAR,
                Types.DECIMAL);
    }

    protected void createPhantomModificationDataSet() throws Exception {
        tArtist.insert(33001, "artist1");
        tArtist.insert(33002, "artist2");
    }

    protected void createPhantomModificationsValidateToOneDataSet() throws Exception {
        tArtist.insert(33001, "artist1");
        tPainting.insert(33001, 33001, "P1", 3000);
    }

    protected void createValidateOnToManyChangeDataSet() throws Exception {
        tArtist.insert(33001, "artist1");
    }

    protected void createPhantomRelationshipModificationCommitDataSet() throws Exception {
        tArtist.insert(33001, "artist1");
        tArtist.insert(33002, "artist2");
        tPainting.insert(33001, 33001, "P1", 3000);
    }

    @Test
    public void manualIdProcessingOnCommit() {

        Artist object = context.newObject(Artist.class);
        object.setArtistName("ABC");
        assertEquals(PersistenceState.NEW, object.getPersistenceState());

        // do a manual ID substitution
        ObjectId manualId = ObjectId.of("Artist", Artist.ARTIST_ID_PK_COLUMN, 77777);
        object.setObjectId(manualId);

        context.commitChanges();

        assertEquals(PersistenceState.COMMITTED, object.getPersistenceState());
        assertSame(object, context.getObjectStore().getObject(manualId));
        assertEquals(manualId, object.getObjectId());
    }

    @Test
    public void resolveFault() throws Exception {

        Artist o1 = context.newObject(Artist.class);
        o1.setArtistName("a");
        context.commitChanges();

        context.invalidateObjects(o1);
        assertEquals(PersistenceState.HOLLOW, o1.getPersistenceState());

        // NOTE: Map-based data objects clear their state, while field-based do not,
        // but all we really care is that HOLLOW object transparently updates it's state.
        // Here can be two variants depending on what type of data object is used:
        // assertNull(o1.readPropertyDirectly("artistName")); // map-based
        // assertEquals("a", o1.readPropertyDirectly("artistName")); // field-based

        // update table bypassing Cayenne
        int count = tArtist.update().set("ARTIST_NAME", "b").execute();
        assertTrue(count > 0);

        context.prepareForAccess(o1, null, false);
        assertEquals(PersistenceState.COMMITTED, o1.getPersistenceState());
        assertEquals("b", o1.readPropertyDirectly("artistName"));
    }

    @Test
    public void resolveFaultFailure() {

        Persistent o1 = context.findOrCreateObject(ObjectId.of(
                "Artist",
                Artist.ARTIST_ID_PK_COLUMN,
                234));

        assertThrows(CayenneRuntimeException.class, () -> context.prepareForAccess(o1, null, false));
    }

    @Test
    public void userProperties() {

        assertNull(context.getUserProperty("ABC"));
        Object object = new Object();

        context.setUserProperty("ABC", object);
        assertSame(object, context.getUserProperty("ABC"));
    }

    @Test
    public void userPropertiesRemove() {
        Object object = new Object();

        context.setUserProperty("ABC", object);
        assertSame(object, context.getUserProperty("ABC"));

        context.removeUserProperty("ABC");
        assertNull(context.getUserProperty("ABC"));

        context.setUserProperty("CBA", object);
        context.setUserProperty("BCA", object);
        assertSame(object, context.getUserProperty("CBA"));
        assertSame(object, context.getUserProperty("BCA"));

        context.clearUserProperties();
        assertNull(context.getUserProperty("CBA"));
        assertNull(context.getUserProperty("BCA"));
    }

    @Test
    public void hasChangesNew() {

        assertFalse(context.hasChanges(), "No changes expected in context");
        context.newObject("Artist");
        assertTrue(context.hasChanges(), "Object added to context, expected to report changes");
    }

    @Test
    public void newObject() {

        Artist a1 = (Artist) context.newObject("Artist");
        assertTrue(context.getObjectStore().registeredObjects().contains(a1));
        assertTrue(context.newObjects().contains(a1));
    }

    @Test
    public void newObjectWithClass() {

        Artist a1 = context.newObject(Artist.class);
        assertTrue(context.getObjectStore().registeredObjects().contains(a1));
        assertTrue(context.newObjects().contains(a1));
    }

    @Test
    public void idObjectFromDataRow() {

        DataRow row = DataRow.of("Artist", DataRowLayout.of("ARTIST_ID"),
                new Object[]{100000}, SnapshotVersion.next());
        Persistent obj = context.objectFromDataRow(Artist.class, row);
        assertNotNull(obj);
        assertTrue(context.getObjectStore().registeredObjects().contains(obj));
        assertEquals(PersistenceState.HOLLOW, obj.getPersistenceState());

        assertNull(context.getObjectStore().getCachedSnapshot(obj.getObjectId()));
    }

    @Test
    public void partialObjectFromDataRow() {

        DataRow row = DataRow.of("Artist", DataRowLayout.of("ARTIST_ID", "ARTIST_NAME"),
                new Object[]{100001, "ArtistXYZ"}, SnapshotVersion.next());
        Persistent obj = context.objectFromDataRow(Artist.class, row);
        assertNotNull(obj);
        assertTrue(context.getObjectStore().registeredObjects().contains(obj));
        assertEquals(PersistenceState.HOLLOW, obj.getPersistenceState());
        assertNull(context.getObjectStore().getCachedSnapshot(obj.getObjectId()));
    }

    @Test
    public void fullObjectFromDataRow() {

        DataRow row = DataRow.of("Artist", DataRowLayout.of("ARTIST_ID", "ARTIST_NAME", "DATE_OF_BIRTH"),
                new Object[]{123456, "ArtistXYZ", new Date()}, SnapshotVersion.next());
        Artist obj = context.objectFromDataRow(Artist.class, row);

        assertTrue(context.getObjectStore().registeredObjects().contains(obj));
        assertEquals(PersistenceState.COMMITTED, obj.getPersistenceState());
        assertNotNull(context.getObjectStore().getCachedSnapshot(obj.getObjectId()));
        assertEquals("ArtistXYZ", obj.getArtistName());
    }

    @Test
    public void commitChangesError() {

        CayenneRuntime domain = context.getChannel().getRuntime();

        // setup mockup PK generator that will blow on PK request
        // to emulate an exception
        PkGenerator newGenerator = new JdbcPkGenerator() {

            @Override
            public Object generatePk(DataNode node, CompiledColumn pk) {
                throw new CayenneRuntimeException("Intentional");
            }
        };

        // a node is immutable, so to install the generator, replace the node with a copy that has it
        DataNode node = domain.getDefaultNode();
        Injector injector = env.runtime().getInjector();
        List<String> maps = domain.getMapping().schema().maps().stream()
                .map(CompiledDataMap::name)
                .filter(m -> domain.lookupDataNode(m) == node)
                .toList();

        DataNode replacement = new DataNode(
                node.getName(),
                node.getDataSource(),
                node::getAdapter,
                newGenerator,
                node.getSqlLogger(),
                node.getRowReaderFactory(),
                injector.getInstance(SelectTranslator.class),
                injector.getInstance(ProcedureTranslator.class),
                injector.getInstance(SQLTemplateTranslator.class),
                injector.getInstance(Key.get(BatchTranslator.class, BatchTranslator.INSERT)),
                injector.getInstance(Key.get(BatchTranslator.class, BatchTranslator.UPDATE)),
                injector.getInstance(Key.get(BatchTranslator.class, BatchTranslator.DELETE)));

        domain.removeDataNode(node.getName());
        domain.addNode(replacement, maps);
        domain.setDefaultNode(replacement);
        try {
            assertThrows(CayenneRuntimeException.class, () -> {
                Artist newArtist = context.newObject(Artist.class);
                newArtist.setArtistName("aaa");
                context.commitChanges();
            });
        } finally {
            domain.removeDataNode(node.getName());
            domain.addNode(node, maps);
            domain.setDefaultNode(node);
        }
    }

    /**
     * Testing behavior of Cayenne when a database exception is thrown in SELECT query.
     */
    @Test
    public void selectException() {

        SQLQuery<Artist> q = SQLQuery.of(Artist.class, "SELECT * FROM NON_EXISTENT_TABLE");

        assertThrows(RuntimeException.class, () -> context.execute(q));

    }

    @Test
    public void entityResolver() {
        assertNotNull(context.getMapping());
    }

    @Test
    public void phantomModificationsValidate() throws Exception {

        createPhantomModificationDataSet();

        List<Artist> objects = ObjectSelect.of(Artist.class).select(context);
        Artist a1 = objects.get(0);
        Artist a2 = objects.get(1);

        a1.setArtistName(a1.getArtistName());
        a1.resetValidationFlags();
        a2.resetValidationFlags();
        context.commitChanges();

        assertFalse(a1.isValidateForSaveCalled());
        assertFalse(a2.isValidateForSaveCalled());

        // "phantom" modification - the property is really unchanged
        a1.setArtistName(a1.getArtistName());

        // some other unrelated object modification caused phantom modification to be
        // committed as well...
        // (see CAY-355)
        a2.setArtistName(a2.getArtistName() + "_x");

        a1.resetValidationFlags();
        a2.resetValidationFlags();
        context.commitChanges();

        assertTrue(a2.isValidateForSaveCalled());
        assertFalse(a1.isValidateForSaveCalled());
    }

    @Test
    public void phantomModificationsValidateToOne() throws Exception {

        createPhantomModificationsValidateToOneDataSet();

        List<Painting> objects = ObjectSelect.of(Painting.class).select(context);
        Painting p1 = objects.getFirst();

        p1.setPaintingTitle(p1.getPaintingTitle());
        p1.resetValidationFlags();
        context.commitChanges();

        assertFalse(p1.isValidateForSaveCalled(), "To-one relationship presence caused incorrect validation call.");
    }

    @Test
    public void validateOnToManyChange() throws Exception {

        createValidateOnToManyChangeDataSet();

        List<Artist> objects = ObjectSelect.of(Artist.class).select(context);
        Artist a1 = objects.getFirst();

        Painting p1 = context.newObject(Painting.class);
        p1.setPaintingTitle("XXX");
        a1.addToPaintings(p1);
        a1.resetValidationFlags();
        context.commitChanges();

        assertFalse(a1.isValidateForSaveCalled());
    }

    @Test
    public void phantomAttributeModificationCommit() throws Exception {

        createPhantomModificationDataSet();

        List<Artist> objects = ObjectSelect.of(Artist.class).select(context);
        Artist a1 = objects.getFirst();

        String oldName = a1.getArtistName();

        a1.setArtistName(oldName + ".mod");
        a1.setArtistName(oldName);

        context.commitChanges();
        assertEquals(PersistenceState.COMMITTED, a1.getPersistenceState());
    }

    @Test
    public void phantomRelationshipModificationCommit() throws Exception {

        createPhantomRelationshipModificationCommitDataSet();

        List<Painting> objects = ObjectSelect.of(Painting.class).select(context);
        assertEquals(1, objects.size());

        Painting p1 = objects.getFirst();

        Artist oldArtist = p1.getArtist();
        Artist newArtist = context.objectForPK(Artist.class, 33002);

        assertNotSame(oldArtist, newArtist);

        p1.setArtist(newArtist);
        p1.setArtist(oldArtist);

        context.commitChanges();

        assertEquals(PersistenceState.COMMITTED, p1.getPersistenceState());
        assertEquals(PersistenceState.COMMITTED, oldArtist.getPersistenceState());
        assertEquals(PersistenceState.COMMITTED, newArtist.getPersistenceState());
    }

    @Test
    public void phantomRelationshipModificationValidate() throws Exception {

        createPhantomRelationshipModificationCommitDataSet();

        List<Painting> objects = ObjectSelect.of(Painting.class).select(context);
        assertEquals(1, objects.size());

        Painting p1 = objects.getFirst();

        Artist oldArtist = p1.getArtist();
        Artist newArtist = context.objectForPK(Artist.class, 33002);

        assertNotSame(oldArtist, newArtist);

        p1.setArtist(newArtist);
        p1.setArtist(oldArtist);

        p1.resetValidationFlags();
        context.commitChanges();
        assertFalse(p1.isValidateForSaveCalled());
    }
}
