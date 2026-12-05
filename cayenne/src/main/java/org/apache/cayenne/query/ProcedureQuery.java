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
import org.apache.cayenne.DataRow;
import org.apache.cayenne.ObjectContext;
import org.apache.cayenne.Persistent;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.map.compiled.CompiledProcedure;
import org.apache.cayenne.query.resolved.ResolvedProcedure;
import org.apache.cayenne.query.resolved.ResolvedQuery;
import org.apache.cayenne.util.IdValues;
import org.apache.cayenne.util.ToStringBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A query calling a stored procedure mapped in a DataMap, with a fluent API. A procedure may return any mix of
 * result sets, update counts and OUT parameters, all available via {@link #execute(ObjectContext)}; the selecting
 * shortcuts return the rows of the first result set as objects of the result type or as {@link DataRow}s.
 *
 * @param <T> the type of the rows the query selects
 * @since 6.0
 */
public class ProcedureQuery<T> implements Query<T> {

    /**
     * Creates a query calling the named stored procedure. Any result sets it produces are returned as DataRows. This
     * is the form to use for procedures that update rather than select, when the shape of the result does not matter.
     * The result can be switched to objects of a named entity with {@link #entityName(String)}.
     */
    public static ProcedureQuery<DataRow> of(String procedure) {
        return new ProcedureQuery<>(procedure);
    }

    /**
     * Creates a query calling the named stored procedure and fetching the result sets as objects of the given
     * persistent type. The type stays the entity of the query when the result is switched to DataRows.
     */
    public static <T extends Persistent> ProcedureQuery<T> of(Class<T> type, String procedure) {
        ProcedureQuery<T> query = new ProcedureQuery<>(procedure);
        query.resultClass = type;
        query.fetchingDataRows = false;
        return query;
    }

    protected final String procedureName;
    // the type of the fetched objects: at most one of the two is set
    Class<T> resultClass;
    private String resultEntityName;
    private Map<String, Object> params;
    private int fetchLimit = ResolvedQuery.FETCH_LIMIT_DEFAULT;
    private int fetchOffset = ResolvedQuery.FETCH_OFFSET_DEFAULT;
    private int pageSize = ResolvedQuery.PAGE_SIZE_DEFAULT;
    private int statementFetchSize = ResolvedQuery.STATEMENT_FETCH_SIZE_DEFAULT;
    private int queryTimeout = ResolvedQuery.QUERY_TIMEOUT_DEFAULT;
    private CapsStrategy columnNameCaps;
    boolean fetchingDataRows;
    private List<ProcedureColumn[]> resultDescriptors;
    private QueryCacheStrategy cacheStrategy = QueryCacheStrategy.getDefaultStrategy();
    private String cacheGroup;

    protected ProcedureQuery(String procedureName) {
        this.procedureName = procedureName;

        // a query starts with DataRows, and switches to objects when given an entity
        this.fetchingDataRows = true;
    }

    public ProcedureQuery<T> params(Map<String, ?> parameters) {
        if (this.params == null) {
            this.params = new HashMap<>(parameters);
        } else {
            this.params.putAll(parameters);
        }
        return this;
    }

    public ProcedureQuery<T> param(String name, Object value) {
        if (this.params == null) {
            this.params = new HashMap<>();
        }
        this.params.put(name, value);
        return this;
    }

    public ProcedureQuery<T> limit(int fetchLimit) {
        this.fetchLimit = fetchLimit;
        return this;
    }

    public ProcedureQuery<T> offset(int fetchOffset) {
        this.fetchOffset = fetchOffset;
        return this;
    }

    /**
     * @since 6.0
     */
    public ProcedureQuery<T> pageSize(int pageSize) {
        this.pageSize = pageSize;
        return this;
    }

    /**
     * @since 6.0
     */
    public ProcedureQuery<T> statementFetchSize(int statementFetchSize) {
        this.statementFetchSize = statementFetchSize;
        return this;
    }

    /**
     * @since 6.0
     */
    public ProcedureQuery<T> queryTimeout(int queryTimeout) {
        this.queryTimeout = queryTimeout;
        return this;
    }

    /**
     * Sets a column name capitalization policy applied to the result sets of the procedure. This is used to simplify
     * mapping of the result columns, ensuring that a chosen Cayenne column mapping strategy (e.g. all column names in
     * uppercase) is portable across database engines that can have varying default capitalization. Default (null)
     * value indicates that column names provided in result set are used unchanged.
     *
     * @since 6.0
     */
    public ProcedureQuery<T> columnNameCaps(CapsStrategy columnNameCaps) {
        this.columnNameCaps = columnNameCaps;
        return this;
    }

    /**
     * Equivalent of setting {@link CapsStrategy#UPPER}
     *
     * @since 6.0
     */
    public ProcedureQuery<T> upperColumnNames() {
        return columnNameCaps(CapsStrategy.UPPER);
    }

    /**
     * Equivalent of setting {@link CapsStrategy#LOWER}
     *
     * @since 6.0
     */
    public ProcedureQuery<T> lowerColumnNames() {
        return columnNameCaps(CapsStrategy.LOWER);
    }

    /**
     * Makes the query return its rows as DataRows instead of objects. The entity of the query, if any, is preserved,
     * and still routes the query.
     *
     * @since 6.0
     */
    @SuppressWarnings("unchecked")
    public ProcedureQuery<DataRow> fetchDataRows() {
        this.fetchingDataRows = true;
        return (ProcedureQuery<DataRow>) this;
    }

    /**
     * Makes the query return its rows as objects of the named entity, replacing the entity set before. This is the
     * form used when the entity is known by name, e.g. for generic entities that don't map to a distinct class.
     *
     * @since 6.0
     */
    @SuppressWarnings("unchecked")
    public ProcedureQuery<Persistent> entityName(String entityName) {
        this.resultClass = null;
        this.resultEntityName = entityName;
        this.fetchingDataRows = false;
        return (ProcedureQuery<Persistent>) this;
    }

    /**
     * Describes the columns of the next result set of the procedure, for drivers that do not describe them (or do it
     * wrong). When any result set is described, all of them must be, in the order they are returned.
     */
    public ProcedureQuery<T> resultDescriptor(ProcedureColumn[] resultDescriptor) {
        if (resultDescriptors == null) {
            resultDescriptors = new ArrayList<>(2);
        }
        resultDescriptors.add(resultDescriptor);
        return this;
    }

    /**
     * @since 6.0
     */
    public ProcedureQuery<T> cacheStrategy(QueryCacheStrategy strategy) {
        this.cacheStrategy = strategy != null ? strategy : QueryCacheStrategy.getDefaultStrategy();
        this.cacheGroup = null;
        return this;
    }

    /**
     * @since 6.0
     */
    public ProcedureQuery<T> cacheStrategy(QueryCacheStrategy strategy, String cacheGroup) {
        return cacheStrategy(strategy).cacheGroup(cacheGroup);
    }

    /**
     * @since 6.0
     */
    public ProcedureQuery<T> cacheGroup(String cacheGroup) {
        this.cacheGroup = cacheGroup;
        return this;
    }

    /**
     * @since 6.0
     */
    public ProcedureQuery<T> localCache() {
        return cacheStrategy(QueryCacheStrategy.LOCAL_CACHE);
    }

    /**
     * @since 6.0
     */
    public ProcedureQuery<T> localCache(String cacheGroup) {
        return cacheStrategy(QueryCacheStrategy.LOCAL_CACHE, cacheGroup);
    }

    /**
     * @since 6.0
     */
    public ProcedureQuery<T> sharedCache() {
        return cacheStrategy(QueryCacheStrategy.SHARED_CACHE);
    }

    /**
     * @since 6.0
     */
    public ProcedureQuery<T> sharedCache(String cacheGroup) {
        return cacheStrategy(QueryCacheStrategy.SHARED_CACHE, cacheGroup);
    }

    @Override
    public T selectFirst(ObjectContext context) {
        return context.selectFirst(limit(1));
    }

    @Override
    public ResolvedProcedure resolve(CompiledMapping mapping) {
        CompiledProcedure procedure = mapping.schema().procedure(procedureName);
        if (procedure == null) {
            throw new CayenneRuntimeException("Unknown procedure: %s", procedureName);
        }

        CompiledEntity entity = null;
        if (resultClass != null) {
            entity = mapping.entity(resultClass);
        } else if (resultEntityName != null) {
            entity = mapping.entity(resultEntityName);
        }

        CompiledTable table = null;
        // theoretically procedure can be in one DataMap, while the Java Class - in another.
        CompiledDataMap dataMap = procedure.map();
        if (entity != null) {
            table = entity.table();
            dataMap = entity.map();
        }

        Map<String, Object> params = this.params != null ? this.params : Collections.emptyMap();
        List<ProcedureColumn[]> resultDescriptors = this.resultDescriptors != null
                ? this.resultDescriptors
                : Collections.emptyList();
        CapsStrategy columnNameCaps = this.columnNameCaps != null ? this.columnNameCaps : CapsStrategy.DEFAULT;
        String cacheKey = cacheStrategy != QueryCacheStrategy.NO_CACHE ? cacheKey(procedure, params) : null;

        return new ResolvedProcedure(this, procedure, entity, table, dataMap, params,
                resultDescriptors, columnNameCaps, fetchingDataRows, fetchLimit, fetchOffset, pageSize,
                statementFetchSize, queryTimeout, cacheStrategy, cacheKey, cacheGroup);
    }

    /**
     * Creates a unique key based on procedure and parameters.
     */
    private String cacheKey(CompiledProcedure procedure, Map<String, Object> parameters) {
        StringBuilder key = new StringBuilder("proc:").append(procedure.name());
        if (!parameters.isEmpty()) {
            List<String> keys = new ArrayList<>(parameters.keySet());
            Collections.sort(keys);
            for (String parameterKey : keys) {
                key.append('/').append(parameterKey).append('=');
                IdValues.appendCacheKeyValue(key, parameters.get(parameterKey));
            }
        }

        if (fetchOffset > 0 || fetchLimit > 0) {
            key.append('/');
            if (fetchOffset > 0) {
                key.append('o').append(fetchOffset);
            }
            if (fetchLimit > 0) {
                key.append('l').append(fetchLimit);
            }
        }

        return key.toString();
    }

    @Override
    public String toString() {
        ToStringBuilder builder = new ToStringBuilder(this).append("procedureName", procedureName);
        if (resultClass != null) {
            builder.append("resultClass", resultClass.getName());
        } else if (resultEntityName != null) {
            builder.append("resultEntityName", resultEntityName);
        }
        return builder.toString();
    }
}
