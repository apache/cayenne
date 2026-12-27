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

import org.apache.cayenne.ObjectId;
import org.apache.cayenne.Persistent;
import org.apache.cayenne.exp.DbPathExp;
import org.apache.cayenne.exp.Expression;
import org.apache.cayenne.exp.ExpressionFactory;
import org.apache.cayenne.map.compiled.CompiledMapping;
import org.apache.cayenne.ql.ParsedObjectDelete;
import org.apache.cayenne.ql.QLParser;
import org.apache.cayenne.query.resolved.ResolvedDelete;
import org.apache.cayenne.query.resolved.ResolvedQuery;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;

/**
 * A query that deletes all the objects of an entity matching a qualifier directly in the database, without fetching
 * them:
 * <pre>
 * {@code
 * int deleted = ObjectDelete.of(Artist.class).where(Artist.ARTIST_NAME.like("A%")).update(context);
 * }
 * </pre>
 * The query runs immediately, in the current transaction or in its own, and doesn't commit any other changes of the
 * context. It returns the number of the deleted objects of the root entity, not counting those deleted by the "Cascade"
 * rules. A query without a qualifier deletes all the objects of the entity.
 * <p>
 * The delete rules of the entity relationships are applied in the database, regardless of what objects are in memory.
 * If there are objects protected by a "Deny" rule, the query throws a {@link org.apache.cayenne.DeleteDenyException}
 * and changes nothing.
 * <p>
 * By default, only the database is changed. The deleted objects that are present in the context or in the shared cache
 * stay there. To update them as well, use {@link #refreshContext()}.
 * <p>
 * As the objects are not fetched, their "PreRemove" and "PostRemove" callbacks are not called.
 *
 * @since 6.0
 */
public class ObjectDelete implements Query<Object> {

    private Class<?> entityType;
    protected String entityName;
    protected String dbEntityName;
    protected Expression where;
    private boolean refreshContext;
    private int queryTimeout = ResolvedQuery.QUERY_TIMEOUT_DEFAULT;

    /**
     * Creates a query that deletes the objects of a given persistent class.
     */
    public static ObjectDelete of(Class<? extends Persistent> entityType) {
        return new ObjectDelete().entityType(entityType);
    }

    /**
     * Creates a query with no root set. The root is set with {@link #entityName(String)}, either as an entity name, or
     * as a table name with the "db:" prefix:
     * <pre>
     * {@code
     * ObjectDelete.of().entityName("Artist").update(context);
     * ObjectDelete.of().entityName("db:ARTIST").update(context);
     * }
     * </pre>
     */
    public static ObjectDelete of() {
        return new ObjectDelete();
    }

    /**
     * Parses a query String. The general form of the query is
     * <pre>
     * delete from Entity [where exp]</pre>
     * where the expression follows the syntax of {@link ExpressionFactory#exp(String, Object...)}, and the entity can
     * be a table name with the "db:" prefix. E.g.:
     * <pre>
     * {@code
     * ObjectDelete.parse("delete from Artist where artistName like $name", "A%");
     * }
     * </pre>
     *
     * @param query  a query String
     * @param params values of the "$name" parameters in the String, bound in the order of their first occurrence.
     *               With no values, the parameters are preserved in the query
     * @see #parse(String, Map)
     */
    public static ObjectDelete parse(String query, Object... params) {
        return QLParser.parse(query, parser -> {
            if (params != null && params.length > 0) {
                parser.setParameters(params);
            }
            ObjectDelete delete = parser.delete();
            parser.checkParametersBound();
            return delete;
        });
    }

    /**
     * Parses a query String, binding the values of its "$name" parameters by name. The smallest condition that
     * contains a parameter with no value in the map is dropped from the query, the same as in
     * {@link ObjectSelect#parse(String, Map)}. So a query with no conditions left deletes all the objects. A null value
     * in the map is bound as is.
     *
     * @param query  a query String
     * @param params values of the "$name" parameters in the String by name
     * @see #parse(String, Object...)
     */
    public static ObjectDelete parse(String query, Map<String, ?> params) {
        return ParsedObjectDelete.parse(query, params);
    }

    protected ObjectDelete() {
    }

    /**
     * Sets the type of the entity to delete.
     *
     * @return this object
     */
    public ObjectDelete entityType(Class<?> entityType) {
        return resetEntity(entityType, null, null);
    }

    /**
     * Sets the root of the query by name. The name is either an entity name, or a table name with the "db:" prefix
     * (e.g. "db:ARTIST"). A query of a table deletes its rows, and ignores the delete rules and the objects in memory.
     *
     * @return this object
     */
    public ObjectDelete entityName(String entityName) {
        return entityName != null && entityName.startsWith(DbPathExp.DB_PREFIX)
                ? resetEntity(null, null, entityName.substring(DbPathExp.DB_PREFIX.length()))
                : resetEntity(null, entityName, null);
    }

    private ObjectDelete resetEntity(Class<?> entityType, String entityName, String dbEntityName) {
        this.entityType = entityType;
        this.entityName = entityName;
        this.dbEntityName = dbEntityName;
        return this;
    }

    /**
     * Appends a qualifier expression of this query. An equivalent to {@link #and(Expression...)} that can be used
     * as syntactic sugar.
     *
     * @return this object
     */
    public ObjectDelete where(Expression expression) {
        return and(expression);
    }

    /**
     * Appends a qualifier expression of this query, using provided expression String and an array of position
     * parameters. This is an equivalent to calling "and".
     *
     * @return this object
     */
    public ObjectDelete where(String expressionString, Object... parameters) {
        return and(ExpressionFactory.exp(expressionString, parameters));
    }

    /**
     * Appends a qualifier matching a single object of the root entity by its id. The id can be a scalar, a {@link Map}
     * of PK column names to values or an {@link ObjectId}.
     *
     * @return this object
     * @see ObjectSelect#byId(Object)
     */
    public ObjectDelete byId(Object id) {
        return and(ObjectSelect.idQualifier(id));
    }

    /**
     * Appends a qualifier matching any of the objects of the root entity with the given ids. Each id can be a
     * scalar, a {@link Map} of PK column names to values or an {@link ObjectId}, and the forms can be mixed. An empty
     * array matches nothing.
     *
     * @return this object
     * @see ObjectSelect#byIds(Object...)
     */
    public ObjectDelete byIds(Object... ids) {
        return byIds(ids != null ? Arrays.asList(ids) : null);
    }

    /**
     * Appends a qualifier matching any of the objects of the root entity with the given ids. Each id can be a
     * scalar, a {@link Map} of PK column names to values or an {@link ObjectId}, and the forms can be mixed. An empty
     * collection matches nothing.
     *
     * @return this object
     * @see ObjectSelect#byIds(Collection)
     */
    public ObjectDelete byIds(Collection<?> ids) {
        return and(ObjectSelect.idsQualifier(ids));
    }

    /**
     * AND's provided expressions to the existing WHERE clause expression.
     *
     * @return this object
     */
    public ObjectDelete and(Expression... expressions) {
        return expressions == null || expressions.length == 0 ? this : and(Arrays.asList(expressions));
    }

    /**
     * AND's provided expressions to the existing WHERE clause expression.
     *
     * @return this object
     */
    public ObjectDelete and(Collection<Expression> expressions) {
        return joinExpression(expressions, ExpressionFactory::and);
    }

    /**
     * OR's provided expressions to the existing WHERE clause expression.
     *
     * @return this object
     */
    public ObjectDelete or(Expression... expressions) {
        return expressions == null || expressions.length == 0 ? this : or(Arrays.asList(expressions));
    }

    /**
     * OR's provided expressions to the existing WHERE clause expression.
     *
     * @return this object
     */
    public ObjectDelete or(Collection<Expression> expressions) {
        return joinExpression(expressions, ExpressionFactory::or);
    }

    private ObjectDelete joinExpression(
            Collection<Expression> expressions,
            Function<Collection<Expression>, Expression> joiner) {
        this.where = ObjectSelect.joinExpression(where, expressions, joiner);
        return this;
    }

    /**
     * Makes the query update the objects in memory: those of the context that runs it, its parent contexts, and the
     * shared cache. The deleted objects are treated as if they were deleted and committed: they become TRANSIENT, their
     * uncommitted changes and snapshots are dropped, and they are removed from the resolved relationships of other
     * objects per "Nullify" rules. The objects whose foreign keys were set to null are invalidated.
     * <p>
     * To find such objects, the ids of all the matching rows are selected before the delete, which may be slow if there
     * are many of them. This has no effect on the queries rooted in a table.
     *
     * @return this object
     */
    public ObjectDelete refreshContext() {
        this.refreshContext = true;
        return this;
    }

    /**
     * Sets the timeout of each statement run by the query, in seconds.
     *
     * @return this object
     */
    public ObjectDelete queryTimeout(int timeout) {
        this.queryTimeout = timeout;
        return this;
    }

    @Override
    public ResolvedDelete resolve(CompiledMapping mapping) {
        return ResolvedDelete.of(this, mapping, entityType, entityName, dbEntityName, where, refreshContext,
                queryTimeout);
    }

    /**
     * Returns this query as a String that {@link #parse(String, Object...)} can parse. The settings that are not a part
     * of the language are not included.
     */
    public String toQL() {
        StringBuilder out = new StringBuilder("delete from ");
        if (entityName != null) {
            out.append(entityName);
        } else if (dbEntityName != null) {
            out.append(DbPathExp.DB_PREFIX).append(dbEntityName);
        } else if (entityType != null) {
            out.append(entityType.getSimpleName());
        }

        if (where != null) {
            out.append(" where ");
            try {
                where.appendAsString(out);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return out.toString();
    }

    @Override
    public String toString() {
        return toQL();
    }
}
