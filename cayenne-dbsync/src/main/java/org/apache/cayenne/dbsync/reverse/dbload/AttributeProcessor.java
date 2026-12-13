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

package org.apache.cayenne.dbsync.reverse.dbload;

import org.apache.cayenne.db.IntrospectionHints;
import org.apache.cayenne.db.JdbcColumnType;
import org.apache.cayenne.db.TypesMapping;
import org.apache.cayenne.dbsync.model.DetectedDbAttribute;
import org.apache.cayenne.dbsync.reverse.filters.PatternFilter;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;

/**
 * Helper class to process attribute data {@link ResultSet}
 *
 * @since 5.0
 */
class AttributeProcessor {

    private static final Logger LOGGER = LoggerFactory.getLogger(DbLoader.class);

    private final IntrospectionHints hints;
    boolean firstRow;
    boolean supportAutoIncrement;

    AttributeProcessor(IntrospectionHints hints) {
        this.hints = hints;
        this.firstRow = true;
    }

    private boolean checkForAutoIncrement(ResultSet rs) throws SQLException {
        ResultSetMetaData rsMetaData = rs.getMetaData();
        for (int i = 1; i <= rsMetaData.getColumnCount(); i++) {
            if ("IS_AUTOINCREMENT".equals(rsMetaData.getColumnLabel(i))) {
                return true;
            }
        }
        return false;
    }

    void processAttribute(ResultSet rs, PatternFilter columnFilter, DbEntity entity) throws SQLException {
        if(firstRow) {
            supportAutoIncrement = checkForAutoIncrement(rs);
            firstRow = false;
        }

        String columnName = rs.getString("COLUMN_NAME");
        if (columnFilter == null || !columnFilter.isIncluded(columnName)) {
            LOGGER.debug("Skip column '{}.{}' (Path: {}/{}; Filter: {})",
                    entity.getName(), columnName, entity.getCatalog(), entity.getSchema(), columnFilter);
            return;
        }

        DbAttribute attribute = createDbAttribute(rs);
        addToDbEntity(entity, attribute);
    }

    private void addToDbEntity(DbEntity entity, DbAttribute attribute) {
        attribute.setEntity(entity);

        // override existing attributes if it comes again
        if (entity.getAttribute(attribute.getName()) != null) {
            entity.removeAttribute(attribute.getName());
        }
        entity.addAttribute(attribute);
    }

    private DbAttribute createDbAttribute(ResultSet rs) throws SQLException {

        // gets attribute's (column's) information
        int columnType = rs.getInt("DATA_TYPE");

        // ignore precision of non-decimal columns
        int decimalDigits = -1;
        if (TypesMapping.isDecimal(columnType)) {
            decimalDigits = rs.getInt("DECIMAL_DIGITS");
            if (rs.wasNull()) {
                decimalDigits = -1;
            }
        }

        JdbcColumnType type = hints.translateColumnType(new JdbcColumnType(
                rs.getString("TYPE_NAME"),
                columnType,
                rs.getInt("COLUMN_SIZE"),
                decimalDigits));

        DetectedDbAttribute detectedDbAttribute = new DetectedDbAttribute(rs.getString("COLUMN_NAME"));
        detectedDbAttribute.setType(type.dataType());
        detectedDbAttribute.setMandatory(!rs.getBoolean("NULLABLE"));
        if (type.columnSize() >= 0) {
            detectedDbAttribute.setMaxLength(type.columnSize());
        }
        if (type.decimalDigits() >= 0) {
            detectedDbAttribute.setScale(type.decimalDigits());
        }

        // store raw type name
        detectedDbAttribute.setJdbcTypeName(type.typeName());

        if (supportAutoIncrement) {
            if ("YES".equals(rs.getString("IS_AUTOINCREMENT"))) {
                detectedDbAttribute.setGenerated(true);
            }
        }

        return detectedDbAttribute;
    }

}