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
package org.apache.cayenne.map;

import org.apache.cayenne.query.CapsStrategy;
import org.apache.cayenne.query.PrefetchTreeNode;
import org.apache.cayenne.query.QueryCacheStrategy;
import org.apache.cayenne.util.XMLEncoder;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * @since 4.0
 */
public final class NamedSQLQuery extends NamedQuery {

    private Object root;
    private String sql;
    private Map<String, Integer> prefetchesMap;
    private Map<String, String> dialectSql;
    private CapsStrategy columnNamesCapitalization;

    public NamedSQLQuery() {
        this.prefetchesMap = new HashMap<>();
        this.dialectSql = new HashMap<>();
    }

    /**
     * Returns the root of the query: the ObjEntity whose objects the query selects, or the DataMap of the query if it
     * selects DataRows or updates. Null if no root is set.
     */
    public Object getRoot() {
        return root;
    }

    /**
     * Sets the root of the query, an ObjEntity, a DataMap, or the name of an ObjEntity.
     */
    public void setRoot(Object root) {
        this.root = root;
    }

    /**
     * Returns default SQL statement for this query.
     */
    public String getSql() {
        return sql;
    }

    /**
     * Sets default SQL statement for this query.
     */
    public void setSql(String sql) {
        this.sql = sql;
    }

    /**
     * Returns the database-specific SQL statements of this query, keyed by the dialect name.
     *
     * @see org.apache.cayenne.db.Dialects
     * @since 6.0
     */
    public Map<String, String> getDialectSql() {
        return dialectSql;
    }

    /**
     * Sets the database-specific SQL statements of this query, keyed by the dialect name.
     *
     * @since 6.0
     */
    public void setDialectSql(Map<String, String> dialectSql) {
        this.dialectSql = dialectSql;
    }

    /**
     * Returns the capitalization strategy applied to the column names of the query result, or null if none is set.
     *
     * @since 5.0
     */
    public CapsStrategy getColumnNamesCapitalization() {
        return columnNamesCapitalization;
    }

    /**
     * @since 5.0
     */
    public void setColumnNamesCapitalization(CapsStrategy columnNamesCapitalization) {
        this.columnNamesCapitalization = columnNamesCapitalization;
    }

    /**
     * Returns map of prefetch paths with semantics for this query.
     * @since 4.1
     */
    public Map<String, Integer> getPrefetchesMap() { return prefetchesMap; }

    /**
     * Sets map of prefetch paths with semantics for this query.
     * @since 4.1
     */
    public void setPrefetchesMap(HashMap<String, Integer> prefetchesMap) {
        this.prefetchesMap = prefetchesMap;
    }

    /**
     * Adds single prefetch path with semantics to this query.
     * @since 4.1
     */
    public void addPrefetch(String prefetchPath, int semantics){
        this.prefetchesMap.put(prefetchPath, semantics);
    }

    /**
     * Removes single prefetch path from this query.
     * @since 4.1
     */
    public void removePrefetch(String prefetchPath) {
        this.prefetchesMap.remove(prefetchPath);
    }

    @Override
    public void encodeAsXML(XMLEncoder encoder) {
        encoder.start("sqlQuery").attribute("name", getName());

        String rootString = null;
        String rootType = null;

        if (root instanceof String) {
            rootType = NamedQuery.OBJ_ENTITY_ROOT;
            rootString = root.toString();
        } else if (root instanceof ObjEntity) {
            rootType = NamedQuery.OBJ_ENTITY_ROOT;
            rootString = ((ObjEntity) root).getName();
        } else if (root instanceof DataMap) {
            rootType = NamedQuery.DATA_MAP_ROOT;
            rootString = ((DataMap) root).getName();
        }

        if (rootType != null) {
            encoder.attribute("root", rootType).attribute("rootName", rootString);
        }

        encoder.attribute("cacheStrategy", cacheStrategy != QueryCacheStrategy.NO_CACHE ? cacheStrategy.name() : null)
                .attribute("dataRows", fetchingDataRows)
                .attribute("pageSize", pageSize)
                .attribute("statementFetchSize", statementFetchSize)
                .attribute("columnNameCapitalization",
                        columnNamesCapitalization != null && columnNamesCapitalization != CapsStrategy.DEFAULT
                                ? columnNamesCapitalization.name()
                                : null)
                .textTag("comment", getComment());

        // encode default SQL
        if (sql != null) {
            encoder.start("sql").cdata(sql, true).end();
        }

        // encode dialect SQL
        if (dialectSql != null && !dialectSql.isEmpty()) {
            // sorting entries by dialect name
            TreeSet<String> keys = new TreeSet<>(dialectSql.keySet());
            for (String key : keys) {
                String value = dialectSql.get(key);
                if (key != null && value != null) {
                    String sql = value.trim();
                    if (!sql.isEmpty()) {
                        encoder.start("sql")
                                .attribute("dialect", key)
                                .cdata(sql, true)
                                .end();
                    }
                }
            }
        }

        encodeCacheGroup(encoder);

        PrefetchTreeNode prefetchTree = new PrefetchTreeNode();

        for (Map.Entry<String, Integer> entry : prefetchesMap.entrySet()) {
            PrefetchTreeNode node = prefetchTree.addPath(entry.getKey());
            node.setSemantics(entry.getValue());
            node.setPhantom(false);
        }

        encoder.nested(prefetchTree);

        encoder.end();
    }
}
