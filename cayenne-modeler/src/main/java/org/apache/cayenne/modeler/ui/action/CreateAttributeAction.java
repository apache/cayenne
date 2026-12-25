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
import org.apache.cayenne.db.TypesMapping;
import org.apache.cayenne.dbsync.naming.NameBuilder;
import org.apache.cayenne.map.Attribute;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.EmbeddableAttribute;
import org.apache.cayenne.map.Entity;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.modeler.event.model.ObjAttributeEvent;
import org.apache.cayenne.modeler.event.model.DbAttributeEvent;
import org.apache.cayenne.modeler.event.model.EmbeddableAttributeEvent;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.undo.CreateDbAttributeUndoableEdit;
import org.apache.cayenne.modeler.undo.CreateObjAttributeUndoableEdit;
import org.apache.cayenne.modeler.undo.CreateEmbAttributeUndoableEdit;

import java.awt.event.ActionEvent;


public class CreateAttributeAction extends AppAction {

    public CreateAttributeAction(Application application) {
        super(application, "Create Attribute");
    }

    @Override
    public String getIconName() {
        return "icon-attribute.png";
    }

    /**
     * Creates ObjAttribute, DbAttribute depending on context.
     */
    @Override
    public void performAction(ActionEvent e) {
        ProjectSession session = getProjectSession();

        if (getProjectSession().getSelectedEmbeddable() != null) {
            Embeddable embeddable = session.getSelectedEmbeddable();

            EmbeddableAttribute attr = new EmbeddableAttribute();
            attr.setName(NameBuilder
                    .of(attr, embeddable)
                    .build());

            addEmbAttribute(embeddable, attr);
            session.navigateTo(attr);

            app.getUndoManager().addEdit(
                    new CreateEmbAttributeUndoableEdit(getProjectSession(), embeddable, new EmbeddableAttribute[]{attr}));
        }

        if (getProjectSession().getSelectedObjEntity() != null) {

            ObjEntity objEntity = session.getSelectedObjEntity();

            ObjAttribute attr = new ObjAttribute();
            attr.setName(NameBuilder.of(attr, objEntity).build());

            addObjAttribute(objEntity, attr);
            session.navigateTo(attr);

            app.getUndoManager().addEdit(
                    new CreateObjAttributeUndoableEdit(session, objEntity, new ObjAttribute[]{attr}));
        } else if (getProjectSession().getSelectedDbEntity() != null) {
            DbEntity dbEntity = getProjectSession().getSelectedDbEntity();

            DbAttribute attr = new DbAttribute();
            attr.setName(NameBuilder.of(attr, dbEntity).build());
            attr.setType(TypesMapping.NOT_DEFINED);
            attr.setEntity(dbEntity);

            addDbAttribute(dbEntity, attr);
            session.navigateTo(attr);

            app.getUndoManager().addEdit(
                    new CreateDbAttributeUndoableEdit(session, dbEntity, attr));
        }
    }

    /**
     * Adds an attribute to an Embeddable, with no navigation to it.
     */
    public void addEmbAttribute(Embeddable embeddable, EmbeddableAttribute attr) {
        embeddable.addAttribute(attr);
        getProjectSession().fireEmbeddableAttributeEvent(EmbeddableAttributeEvent.ofAdd(attr, embeddable));
    }

    /**
     * Adds an attribute to an ObjEntity, with no navigation to it.
     */
    public void addObjAttribute(ObjEntity objEntity, ObjAttribute attr) {
        objEntity.addAttribute(attr);
        getProjectSession().fireObjAttributeEvent(ObjAttributeEvent.ofAdd(attr, objEntity));
    }

    /**
     * Adds an attribute to a DbEntity, with no navigation to it.
     */
    public void addDbAttribute(DbEntity dbEntity, DbAttribute attr) {
        dbEntity.addAttribute(attr);
        getProjectSession().fireDbAttributeEvent(DbAttributeEvent.ofAdd(attr, dbEntity));
    }

    /**
     * Returns <code>true</code> if path contains an Entity object.
     */
    @Override
    public boolean enableForPath(ProjectNode object) {
        if (object == null) {
            return false;
        }

        if (object instanceof Attribute<?, ?, ?> attribute) {
            return attribute.getEntity() != null;
        }

        return false;
    }
}
