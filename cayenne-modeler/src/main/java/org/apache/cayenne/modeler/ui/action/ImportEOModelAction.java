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

package org.apache.cayenne.modeler.ui.action;

import org.apache.cayenne.project.ProjectNode;
import org.apache.cayenne.db.db2.DB2Database;
import org.apache.cayenne.db.derby.DerbyDatabase;
import org.apache.cayenne.db.firebird.FirebirdDatabase;
import org.apache.cayenne.db.frontbase.FrontBaseDatabase;
import org.apache.cayenne.db.h2.H2Database;
import org.apache.cayenne.db.hsqldb.HSQLDBDatabase;
import org.apache.cayenne.db.ingres.IngresDatabase;
import org.apache.cayenne.db.mysql.MySQLDatabase;
import org.apache.cayenne.db.oracle.OracleDatabase;
import org.apache.cayenne.db.postgres.PostgresDatabase;
import org.apache.cayenne.db.sqlite.SQLiteDatabase;
import org.apache.cayenne.db.sqlserver.SQLServerDatabase;
import org.apache.cayenne.db.sybase.SybaseDatabase;
import org.apache.cayenne.dbsync.naming.NameBuilder;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.event.display.DataMapDisplayEvent;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.event.model.ObjEntityEvent;
import org.apache.cayenne.modeler.event.model.QueryEvent;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.pref.adapters.FileChooserPrefs;
import org.apache.cayenne.modeler.ui.errors.ErrorDialog;
import org.apache.cayenne.wocompat.EOModelProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.filechooser.FileFilter;
import java.awt.event.ActionEvent;
import java.io.File;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Action handler for WebObjects EOModel import function.
 *
 */
public class ImportEOModelAction extends AppAction {

    private static final Logger LOGGER = LoggerFactory.getLogger(ImportEOModelAction.class);

    static final FileFilter eomodelFilter = new EOModelFileFilter();

    private final Map<String, String> adaptersByEofPlugin;
    private final Map<String, String> adaptersByDriver;

    public ImportEOModelAction(Application application) {
        super(application, "Import EOModel");

        this.adaptersByEofPlugin = new HashMap<>();
        adaptersByEofPlugin.put("com.webobjects.jdbcadaptor.SybasePlugIn", SybaseDatabase.class.getName());
        adaptersByEofPlugin.put("com.webobjects.jdbcadaptor.MerantPlugIn", SQLServerDatabase.class.getName());
        adaptersByEofPlugin.put("com.webobjects.jdbcadaptor.MicrosoftPlugIn", SQLServerDatabase.class.getName());
        adaptersByEofPlugin.put("com.webobjects.jdbcadaptor.MySQLPlugIn", MySQLDatabase.class.getName());
        adaptersByEofPlugin.put("com.webobjects.jdbcadaptor.OraclePlugIn", OracleDatabase.class.getName());
        adaptersByEofPlugin.put("com.webobjects.jdbcadaptor.FrontbasePlugIn", FrontBaseDatabase.class.getName());
        adaptersByEofPlugin.put("PostgresqlPlugIn", PostgresDatabase.class.getName());

        this.adaptersByDriver = new HashMap<>();
        adaptersByDriver.put("oracle.jdbc.driver.OracleDriver", OracleDatabase.class.getName());
        adaptersByDriver.put("com.sybase.jdbc2.jdbc.SybDriver", SybaseDatabase.class.getName());
        adaptersByDriver.put("com.mysql.jdbc.Driver", MySQLDatabase.class.getName());
        adaptersByDriver.put("com.mysql.cj.jdbc.Driver", MySQLDatabase.class.getName());
        adaptersByDriver.put("com.ibm.db2.jcc.DB2Driver", DB2Database.class.getName());
        adaptersByDriver.put("org.hsqldb.jdbcDriver", HSQLDBDatabase.class.getName());
        adaptersByDriver.put("org.h2.Driver", H2Database.class.getName());
        adaptersByDriver.put("org.postgresql.Driver", PostgresDatabase.class.getName());
        adaptersByDriver.put("com.microsoft.sqlserver.jdbc.SQLServerDriver", SQLServerDatabase.class.getName());
        adaptersByDriver.put("org.apache.derby.jdbc.EmbeddedDriver", DerbyDatabase.class.getName());
        adaptersByDriver.put("jdbc.FrontBase.FBJDriver", FrontBaseDatabase.class.getName());
        adaptersByDriver.put("com.ingres.jdbc.IngresDriver", IngresDatabase.class.getName());
        adaptersByDriver.put("org.sqlite.JDBC", SQLiteDatabase.class.getName());
        adaptersByDriver.put("org.firebirdsql.jdbc.FBDriver", FirebirdDatabase.class.getName());
    }

    @Override
    public String getIconName() {
        return "icon-eomodel.png";
    }

    @Override
    public void performAction(ActionEvent event) {
        importEOModel();
    }

    /**
     * Allows user to select an EOModel, then imports it as a DataMap.
     */
    protected void importEOModel() {
        FileChooserPrefs prefs = new FileChooserPrefs(app.getPrefsManager().uiNode("importEOModel/lastDir"));
        File selected = app.getFileChooser(app.getFrame(), "Select EOModel").openFile(prefs, eomodelFilter);
        if (selected == null) {
            return;
        }

        File file = selected.getParentFile();
        DataMap currentMap = getProjectSession().getSelectedDataMap();

        try {
            URL url = file.toURI().toURL();
            EOModelProcessor processor = new EOModelProcessor();
            DataMap map = processor.loadEOModel(url);
            addDataMap(map, currentMap);
        } catch (Exception ex) {
            LOGGER.info("EOModel Loading Exception", ex);
            new ErrorDialog(app, "Import EOModel Error", ex).open();
        }
    }

    // CAY-246 - if user name or password is all numeric, it will
    // be returned as number, so we can't cast dictionary keys to String
    private String keyAsString(Map map, String key) {
        Object value = map.get(key);
        return (value != null) ? value.toString() : null;
    }

    /**
     * Adds DataMap into the project.
     */
    protected void addDataMap(DataMap map, DataMap currentMap) {

        ProjectSession session = getProjectSession();

        if (currentMap != null) {
            // merge with existing map... have to memorize map state before and after
            // to do the right events

            Collection<ObjEntity> originalOE = new ArrayList<>(currentMap.getObjEntities());
            Collection<DbEntity> originalDE = new ArrayList<>(currentMap.getDbEntities());
            Collection<NamedQuery> originalQueries = new ArrayList<>(currentMap.getNamedQueries());

            currentMap.mergeWithDataMap(map);
            map = currentMap;

            // postprocess changes
            Collection<ObjEntity> newOE = new ArrayList<>(currentMap.getObjEntities());
            Collection<DbEntity> newDE = new ArrayList<>(currentMap.getDbEntities());
            Collection<NamedQuery> newQueries = new ArrayList<>(currentMap.getNamedQueries());

            Object src = app.getFrame();

            // 1. ObjEntities
            Collection<ObjEntity> addedOE = new ArrayList<>(newOE);
            addedOE.removeAll(originalOE);
            for (ObjEntity e : addedOE) {
                session.fireObjEntityEvent(ObjEntityEvent.ofAdd(src, e));
            }

            Collection<ObjEntity> removedOE = new ArrayList<>(originalOE);
            removedOE.removeAll(newOE);
            for (ObjEntity e : removedOE) {
                session.fireObjEntityEvent(ObjEntityEvent.ofRemove(src, e));
            }

            // 2. DbEntities
            Collection<DbEntity> addedDE = new ArrayList<>(newDE);
            addedDE.removeAll(originalDE);
            for (DbEntity e : addedDE) {
                session.fireDbEntityEvent(DbEntityEvent.ofAdd(src, e));
            }

            Collection<DbEntity> removedDE = new ArrayList<>(originalDE);
            removedDE.removeAll(newDE);
            for (DbEntity e : removedDE) {
                session.fireDbEntityEvent(DbEntityEvent.ofRemove(src, e));
            }

            // 3. queries
            Collection<NamedQuery> addedQueries = new ArrayList<>(newQueries);
            addedQueries.removeAll(originalQueries);
            for (NamedQuery q : addedQueries) {
                session.fireQueryEvent(QueryEvent.ofAdd(src, q));
            }

            Collection<NamedQuery> removedQueries = new ArrayList<>(originalQueries);
            removedQueries.removeAll(newQueries);
            for (NamedQuery q : removedQueries) {
                session.fireQueryEvent(QueryEvent.ofRemove(src, q));
            }

            session.displayDataMap(new DataMapDisplayEvent(
                    app.getFrame(),
                    session
                            .project(),
                    map));
        } else {
            // fix DataMap name, as there maybe a map with the same name already
            ProjectNode root = session.project();
            map.setName(NameBuilder
                    .of(map, root)
                    .preferredName(map.getName())
                    .build());

            CreateDataMapAction.onNewMapCreated(app.getFrame(), getProjectSession(), map);

        }
    }

    static final class EOModelFileFilter extends FileFilter {

        static final String EOM_SUFFIX = ".eomodeld";
        static final String EOM_INDEX = "index" + EOM_SUFFIX;

        /**
         * Accepts all directories and <code>*.eomodeld/index.eomodeld</code> files.
         */
        public boolean accept(File f) {
            if (f.isDirectory()) {
                return true;
            }

            File parent = f.getParentFile();
            return parent != null
                    && parent.getName().endsWith(EOM_SUFFIX)
                    && EOM_INDEX.equals(f.getName());
        }

        public String getDescription() {
            return "*" + EOM_SUFFIX;
        }
    }

}
