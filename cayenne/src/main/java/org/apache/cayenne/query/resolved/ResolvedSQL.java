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

package org.apache.cayenne.query.resolved;

import org.apache.cayenne.access.types.ValueObjectTypeRegistry;
import org.apache.cayenne.db.Database;
import org.apache.cayenne.map.compiled.CompiledDataMap;
import org.apache.cayenne.map.compiled.CompiledEntity;
import org.apache.cayenne.map.compiled.CompiledTable;
import org.apache.cayenne.query.CapsStrategy;
import org.apache.cayenne.query.PrefetchTreeNode;
import org.apache.cayenne.query.Query;
import org.apache.cayenne.query.QueryCacheStrategy;
import org.apache.cayenne.query.ResultSegments;
import org.apache.cayenne.util.Util;

import java.util.List;
import java.util.Map;

/**
 * A resolved raw SQL statement. The SQL is a template (with optional per-dialect variants, keyed by the dialect name) rendered by the Database's
 * {@link org.apache.cayenne.access.translator.SQLTranslator} with either named or positional parameters. The
 * statement is routed by its DataMap when it has a root (a persistent type, an entity name or a DataMap name), and by
 * its {@link #databaseName()} otherwise.
 *
 * @since 6.0
 */
public record ResolvedSQL(
        Query<?> source,
        CompiledEntity entity,
        CompiledTable table,
        CompiledDataMap dataMap,
        String databaseName,
        String defaultTemplate,
        Map<String, String> templates,
        Map<String, ?> params,
        List<Object> positionalParams,
        CapsStrategy columnNameCaps,
        boolean returnGeneratedKeys,
        List<Class<?>> resultColumnsTypes,
        boolean useScalar,
        boolean fetchingDataRows,
        int fetchLimit,
        int fetchOffset,
        int pageSize,
        int statementFetchSize,
        int queryTimeout,
        QueryCacheStrategy cacheStrategy,
        String cacheKey,
        String cacheGroup,
        PrefetchTreeNode prefetchTree,
        ResultSegments resultSegments) implements ResolvedQuery {

    // the key has no value object types to render, so it is computed by the query
    @Override
    public String cacheKey(ValueObjectTypeRegistry valueObjectTypes) {
        return cacheKey;
    }

    /**
     * Creates a rootless statement with no parameters and default settings, for SQL the framework runs outside a
     * query, e.g. PK generation, so that it is logged like any other statement.
     */
    public static ResolvedSQL raw(String sql) {
        return new ResolvedSQL(null, null, null, null, null, sql, Map.of(), Map.of(), List.of(),
                CapsStrategy.DEFAULT, false, List.of(), false, true, FETCH_LIMIT_DEFAULT, FETCH_OFFSET_DEFAULT,
                PAGE_SIZE_DEFAULT, STATEMENT_FETCH_SIZE_DEFAULT, QUERY_TIMEOUT_DEFAULT,
                QueryCacheStrategy.getDefaultStrategy(), null, null, null, null);
    }

    /**
     * Returns the SQL template for a given Database: the SQL set for the dialect of the Database, or the default
     * template. Line breaks are replaced with spaces, as some databases (DB2) can't run statements with
     * breaks, and the rest are affected by CAY-726.
     */
    public String template(Database database) {
        String dialect = database.getDialect();
        String dialectSql = dialect != null ? templates.get(dialect) : null;
        String sql = dialectSql != null ? dialectSql : defaultTemplate;
        return sql != null ? Util.stripLineBreaks(sql, ' ') : null;
    }
}
