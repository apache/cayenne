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

package org.apache.cayenne.project.xml;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.project.Project;
import org.xml.sax.Attributes;
import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;

/**
 * @since 4.1
 */
public class DataMapHandler extends NamespaceAwareNestedTagHandler {

    static final String DATA_MAP_TAG = "dataMap";

    private final Project project;
    private DataMap dataMap;

    /**
     * @param project the project that the loaded DataMap is added to
     * @since 6.0
     */
    public DataMapHandler(NamespaceAwareNestedTagHandler parentHandler, Project project) {
        super(parentHandler);
        this.project = project;
    }

    @Override
    protected boolean processElement(String namespaceURI, String localName,
                                     Attributes attributes) throws SAXException {
        return switch (localName) {
            case DATA_MAP_TAG -> {
                this.dataMap = new DataMap(attributes.getValue("name"));
                dataMap.setDefaultLockType("optimistic".equals(attributes.getValue("defaultLockType"))
                        ? ObjEntity.LOCK_TYPE_OPTIMISTIC
                        : ObjEntity.LOCK_TYPE_NONE);
                dataMap.setDefaultPackage(attributes.getValue("defaultPackage"));
                dataMap.setDefaultCatalog(attributes.getValue("defaultCatalog"));
                dataMap.setDefaultSchema(attributes.getValue("defaultSchema"));
                dataMap.setDefaultSuperclass(attributes.getValue("defaultSuperclass"));
                dataMap.setQuotingSQLIdentifiers("true".equals(attributes.getValue("quoteSqlIdentifiers")));
                dataMap.setProject(project);
                project.getDataMaps().add(dataMap);
                yield true;
            }
            case CommentHandler.COMMENT_TAG -> true;
            default -> false;
        };
    }

    @Override
    protected boolean processCharData(String localName, String data) {
        if (CommentHandler.COMMENT_TAG.equals(localName)) {
            CommentHandler.loadComment(loaderContext, dataMap, data);
            return true;
        }

        return false;
    }

    @Override
    protected ContentHandler createChildTagHandler(String namespaceURI, String localName,
                                                   String qName, Attributes attributes) {

        if (namespaceURI.equals(targetNamespace)) {
            return switch (localName) {
                case DbEntityHandler.DB_ENTITY_TAG -> new DbEntityHandler(this, dataMap);
                case ObjEntityHandler.OBJ_ENTITY_TAG -> new ObjEntityHandler(this, dataMap);
                case DbRelationshipHandler.DB_RELATIONSHIP_TAG -> new DbRelationshipHandler(this, dataMap);
                case ObjRelationshipHandler.OBJ_RELATIONSHIP_TAG -> new ObjRelationshipHandler(this, dataMap);
                case ProcedureHandler.PROCEDURE_TAG -> new ProcedureHandler(this, dataMap);
                case NamedSelectQueryHandler.OBJECT_QUERY_TAG -> new NamedSelectQueryHandler(this, dataMap);
                case NamedSQLQueryHandler.SQL_QUERY_TAG -> new NamedSQLQueryHandler(this, dataMap);
                case NamedProcedureQueryHandler.PROCEDURE_QUERY_TAG ->
                        new NamedProcedureQueryHandler(this, dataMap);
                case EmbeddableHandler.EMBEDDABLE_TAG -> new EmbeddableHandler(this, dataMap);
                // tool-only settings
                case DbImportHandler.DB_IMPORT_TAG -> loaderContext.isFullModel()
                        ? new DbImportHandler(this, dataMap)
                        : super.createChildTagHandler(namespaceURI, localName, qName, attributes);
                case CgenHandler.CGEN_TAG -> loaderContext.isFullModel()
                        ? new CgenHandler(this, dataMap)
                        : super.createChildTagHandler(namespaceURI, localName, qName, attributes);
                default -> super.createChildTagHandler(namespaceURI, localName, qName, attributes);
            };
        }

        return super.createChildTagHandler(namespaceURI, localName, qName, attributes);
    }

    public DataMap getDataMap() {
        return dataMap;
    }
}
