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
package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.runner;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.DatabaseFactories;
import org.apache.cayenne.dbsync.merge.context.MergerContext;
import org.apache.cayenne.dbsync.merge.factory.MergerTokenFactoryProvider;
import org.apache.cayenne.dbsync.merge.token.MergerToken;
import org.apache.cayenne.dbsync.merge.token.model.AddColumnToModel;
import org.apache.cayenne.dbsync.merge.token.model.AddRelationshipToModel;
import org.apache.cayenne.dbsync.merge.token.model.CreateTableToModel;
import org.apache.cayenne.dbsync.merge.token.model.DropColumnToModel;
import org.apache.cayenne.dbsync.merge.token.model.DropProcedureToModel;
import org.apache.cayenne.dbsync.merge.token.model.DropRelationshipToModel;
import org.apache.cayenne.dbsync.merge.token.model.DropTableToModel;
import org.apache.cayenne.dbsync.merge.token.model.SetAllowNullToModel;
import org.apache.cayenne.dbsync.merge.token.model.SetColumnTypeToModel;
import org.apache.cayenne.dbsync.merge.token.model.SetGeneratedFlagToModel;
import org.apache.cayenne.dbsync.merge.token.model.SetNotNullToModel;
import org.apache.cayenne.dbsync.merge.token.model.SetPrimaryKeyToModel;
import org.apache.cayenne.dbsync.reverse.dbimport.DbImportConfiguration;
import org.apache.cayenne.dbsync.reverse.dbimport.DefaultDbImportAction;
import org.apache.cayenne.di.Inject;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbJoin;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.project.ProjectLoader;
import org.apache.cayenne.projecttools.ProjectSaver;
import org.slf4j.Logger;

import javax.sql.DataSource;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Imports the DB schema in two steps: {@link #execute(DbImportConfiguration)} only finds the changes, and
 * {@link #apply(Collection)} applies those of them that the user has selected. The DataMap can be edited in between,
 * so the changes that no longer fit it fail one by one, without affecting the others.
 */
public class ModelerDbImportAction extends DefaultDbImportAction {

    private final DataMap targetMap;
    private final Map<MergerToken, String> errors;

    private DbImportConfiguration config;
    private Collection<MergerToken> tokens;

    public ModelerDbImportAction(
            @Inject DataMap targetMap,
            @Inject Logger logger,
            @Inject ProjectSaver projectSaver,
            @Inject DatabaseFactories databaseFactories,
            @Inject MergerTokenFactoryProvider mergerTokenFactoryProvider,
            @Inject ProjectLoader projectLoader) {

        super(
                logger,
                projectSaver,
                databaseFactories,
                mergerTokenFactoryProvider,
                projectLoader);

        this.targetMap = targetMap;
        this.errors = new LinkedHashMap<>();
        this.tokens = List.of();
    }

    @Override
    public void execute(DbImportConfiguration config) throws Exception {
        this.config = config;
        loadDataMap(config);
    }

    /**
     * Returns the changes found by the import, in the order they must be applied.
     */
    public Collection<MergerToken> getTokens() {
        return tokens;
    }

    /**
     * Applies the given tokens, all or some of {@link #getTokens()}, to the DataMap.
     *
     * @return the tokens that could not be applied, with the reasons
     */
    public Map<MergerToken, String> apply(Collection<MergerToken> tokens) throws Exception {
        errors.clear();
        commit(config, tokens);
        return errors;
    }

    @Override
    protected Collection<MergerToken> log(List<MergerToken> tokens) {
        this.tokens = super.log(tokens);
        return this.tokens;
    }

    @Override
    protected void applyToken(MergerToken token, MergerContext context) {
        try {
            if (!isAlreadyRemoved(token)) {
                checkApplicable(token);
                super.applyToken(token, context);
            }
        } catch (RuntimeException e) {
            errors.put(token, message(e));
            throw e;
        }
    }

    private static String message(RuntimeException e) {
        String message = e instanceof CayenneRuntimeException ce ? ce.getUnlabeledMessage() : e.getMessage();
        return message != null ? message : e.getClass().getName();
    }

    // the user may have removed the object since the import, or it was removed together with another one
    private boolean isAlreadyRemoved(MergerToken token) {
        return switch (token) {
            case DropTableToModel t -> !hasTable(t.getEntity());
            case DropColumnToModel t -> !hasColumn(t.getEntity(), t.getColumn());
            case DropRelationshipToModel t -> {
                DbRelationship r = t.getRelationship();
                yield !hasTable(t.getEntity()) || t.getEntity().getRelationship(r.getName()) != r;
            }
            case DropProcedureToModel t ->
                    targetMap.getProcedureMap().get(t.getProcedure().getName()) != t.getProcedure();
            default -> false;
        };
    }

    private void checkApplicable(MergerToken token) {
        switch (token) {
            case CreateTableToModel t -> {
                String name = t.getEntity().getName();
                if (targetMap.getDbEntityMap().containsKey(name)) {
                    throw new CayenneRuntimeException("table %s is already in “%s”", name, targetMap.getName());
                }
            }
            case AddColumnToModel t -> {
                checkTable(t.getEntity());
                if (t.getEntity().getAttribute(t.getColumn().getName()) != null) {
                    throw new CayenneRuntimeException("the column is already in “%s”", targetMap.getName());
                }
            }
            case SetColumnTypeToModel t -> checkColumn(t.getEntity(), t.getColumnOriginal());
            case SetAllowNullToModel t -> checkColumn(t.getEntity(), t.getColumn());
            case SetNotNullToModel t -> checkColumn(t.getEntity(), t.getColumn());
            case SetGeneratedFlagToModel t -> checkColumn(t.getEntity(), t.getColumn());
            case SetPrimaryKeyToModel t -> checkTable(t.getEntity());
            case AddRelationshipToModel t -> checkRelationship(t.getEntity(), t.getRelationship());
            default -> {
            }
        }
    }

    private void checkRelationship(DbEntity source, DbRelationship r) {
        checkTable(source);

        DbEntity target = r.getTargetEntity();
        if (target == null) {
            throw notInMap("table " + r.getTargetEntityName());
        }

        for (DbJoin join : r.getJoins()) {
            if (source.getAttribute(join.getSourceName()) == null) {
                throw notInMap("column " + source.getName() + "." + join.getSourceName());
            }
            if (target.getAttribute(join.getTargetName()) == null) {
                throw notInMap("column " + target.getName() + "." + join.getTargetName());
            }
        }
    }

    private void checkColumn(DbEntity table, DbAttribute column) {
        checkTable(table);
        if (!hasColumn(table, column)) {
            throw notInMap("column " + table.getName() + "." + column.getName());
        }
    }

    private void checkTable(DbEntity table) {
        if (!hasTable(table)) {
            throw notInMap("table " + table.getName());
        }
    }

    private CayenneRuntimeException notInMap(String object) {
        return new CayenneRuntimeException("%s is no longer in “%s”", object, targetMap.getName());
    }

    private boolean hasTable(DbEntity table) {
        return targetMap.getDbEntityMap().get(table.getName()) == table;
    }

    private boolean hasColumn(DbEntity table, DbAttribute column) {
        return hasTable(table) && table.getAttribute(column.getName()) == column;
    }

    @Override
    protected DataMap existingTargetMap(DbImportConfiguration configuration) {
        return targetMap;
    }

    @Override
    protected void applyDataMapDbImport(DataMap targetDataMap, DbImportConfiguration configuration,
                                                  DataSource dataSource, Database database) {
        // the configuration is built from these settings already (see ModelerDbLoaderContext)
    }
}
