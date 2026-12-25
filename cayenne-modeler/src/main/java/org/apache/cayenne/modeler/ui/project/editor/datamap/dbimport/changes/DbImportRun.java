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
package org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.changes;

import org.apache.cayenne.CayenneRuntimeException;
import org.apache.cayenne.dbsync.merge.token.MergerToken;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.modeler.pref.dbconnector.DBConnector;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.runner.ModelerDbImportAction;
import org.apache.cayenne.modeler.ui.project.editor.datamap.dbimport.runner.ModelerDbLoaderContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.SwingWorker;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Reads the DB schema for one or more DataMaps in the background and finds how it differs from them. The DataMaps are
 * not changed until the user applies the changes.
 */
class DbImportRun extends SwingWorker<DbImportRun.Result, Void> {

    private static final Logger LOGGER = LoggerFactory.getLogger(DbImportRun.class);

    /**
     * The changes found for a DataMap.
     */
    record Loaded(ModelerDbImportAction importer, DbImportChanges changes) {

        /**
         * Applies the selected changes to the DataMap.
         *
         * @return the messages about the changes that could not be applied, one per change
         */
        Set<String> apply() throws Exception {
            Set<String> messages = new LinkedHashSet<>();
            Map<MergerToken, String> errors = importer.apply(changes.takeSelectedTokens());

            Set<DbImportChange> failed = new LinkedHashSet<>();
            errors.forEach((token, error) -> {
                DbImportChange change = changes.changeOf(token);
                if (failed.add(change)) {
                    String action = switch (change.type()) {
                        case ADD -> "add";
                        case CHANGE -> "change";
                        case REMOVE -> "remove";
                    };
                    messages.add("Can’t " + action + " " + change.label() + ": " + sentence(error));
                }
            });
            return messages;
        }
    }

    /**
     * A DataMap that could not be compared with the DB.
     */
    record Failure(DataMap dataMap, String message) {
    }

    record Result(List<Loaded> loaded, List<Failure> failures) {
    }

    private final Map<DataMap, DBConnector> connectors;
    private final Function<DataMap, ModelerDbLoaderContext> contextFactory;
    private final Consumer<Result> onDone;

    private volatile boolean stopped;
    private volatile ModelerDbLoaderContext context;

    /**
     * @param onDone called on the event dispatch thread, unless the run was stopped
     */
    DbImportRun(
            Map<DataMap, DBConnector> connectors,
            Function<DataMap, ModelerDbLoaderContext> contextFactory,
            Consumer<Result> onDone) {

        this.connectors = connectors;
        this.contextFactory = contextFactory;
        this.onDone = onDone;
    }

    /**
     * Makes the run end as soon as it can, and forgets its result.
     */
    void stop() {
        stopped = true;
        ModelerDbLoaderContext context = this.context;
        if (context != null) {
            context.setStopping(true);
        }
    }

    @Override
    protected Result doInBackground() {
        Result result = new Result(new ArrayList<>(), new ArrayList<>());

        for (Map.Entry<DataMap, DBConnector> e : connectors.entrySet()) {
            DataMap dataMap = e.getKey();
            ModelerDbLoaderContext context = contextFactory.apply(dataMap);
            this.context = context;
            if (stopped) {
                break;
            }

            try {
                ModelerDbImportAction importer = context.load(e.getValue());
                result.loaded().add(new Loaded(importer, new DbImportChanges(dataMap, importer.getTokens())));
            } catch (Exception | LinkageError ex) {
                if (stopped) {
                    LOGGER.info("DB import was canceled");
                    break;
                }
                LOGGER.warn("Error importing the DB schema to DataMap '{}'", dataMap.getName(), ex);
                result.failures().add(new Failure(dataMap, sentence(messageOf(ex))));
            }
        }
        return result;
    }

    @Override
    protected void done() {
        if (!stopped) {
            onDone.accept(resultNow());
        }
    }

    static String messageOf(Throwable th) {
        String message = th instanceof CayenneRuntimeException ce ? ce.getUnlabeledMessage() : th.getMessage();
        return message != null && !message.isBlank() ? message.strip() : th.getClass().getSimpleName();
    }

    static String sentence(String message) {
        return message.endsWith(".") ? message : message + ".";
    }
}
