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
import org.apache.cayenne.project.Project;
import org.apache.cayenne.map.Attribute;
import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.map.DbAttribute;
import org.apache.cayenne.map.DbEntity;
import org.apache.cayenne.map.DbRelationship;
import org.apache.cayenne.map.Embeddable;
import org.apache.cayenne.map.EmbeddableAttribute;
import org.apache.cayenne.map.Entity;
import org.apache.cayenne.map.ObjAttribute;
import org.apache.cayenne.map.ObjEntity;
import org.apache.cayenne.map.ObjRelationship;
import org.apache.cayenne.map.Procedure;
import org.apache.cayenne.map.ProcedureParameter;
import org.apache.cayenne.map.NamedProcedureQuery;
import org.apache.cayenne.map.NamedQuery;
import org.apache.cayenne.map.NamedSQLQuery;
import org.apache.cayenne.map.NamedSelectQuery;
import org.apache.cayenne.map.Relationship;
import org.apache.cayenne.projecttools.SelectQueryInfo;
import org.apache.cayenne.modeler.Application;
import org.apache.cayenne.modeler.event.model.DataMapEvent;
import org.apache.cayenne.modeler.event.model.DbAttributeEvent;
import org.apache.cayenne.modeler.event.model.DbEntityEvent;
import org.apache.cayenne.modeler.event.model.DbRelationshipEvent;
import org.apache.cayenne.modeler.event.model.EmbeddableAttributeEvent;
import org.apache.cayenne.modeler.event.model.EmbeddableEvent;
import org.apache.cayenne.modeler.event.model.ObjAttributeEvent;
import org.apache.cayenne.modeler.event.model.ObjEntityEvent;
import org.apache.cayenne.modeler.event.model.ObjRelationshipEvent;
import org.apache.cayenne.modeler.event.model.ProcedureEvent;
import org.apache.cayenne.modeler.event.model.ProcedureParameterEvent;
import org.apache.cayenne.modeler.event.model.QueryEvent;
import org.apache.cayenne.modeler.project.DataMapOps;
import org.apache.cayenne.modeler.toolkit.AppAction;
import org.apache.cayenne.modeler.ui.confirmremove.ConfirmRemoveDialog;
import org.apache.cayenne.modeler.project.ProjectSession;
import org.apache.cayenne.modeler.undo.RemoveDbAttributeUndoableEdit;
import org.apache.cayenne.modeler.undo.RemoveDbRelationshipUndoableEdit;
import org.apache.cayenne.modeler.undo.RemoveEmbeddableAttributeUndoableEdit;
import org.apache.cayenne.modeler.undo.RemoveObjAttributeUndoableEdit;
import org.apache.cayenne.modeler.undo.RemoveObjRelationshipUndoableEdit;
import org.apache.cayenne.modeler.undo.RemoveCompoundUndoableEdit;
import org.apache.cayenne.modeler.undo.RemoveUndoableEdit;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Removes currently selected object from the project. This can be Project,
 * Entity, Attribute or Relationship.
 */
public class RemoveAction extends AppAction {

    public RemoveAction(Application application) {
        super(application, "Remove");
    }

    protected RemoveAction(String actionName, Application application) {
        super(application, actionName);
    }

    @Override
    public String getIconName() {
        return "icon-trash.png";
    }

    @Override
    public KeyStroke getAcceleratorKey() {
        return KeyStroke.getKeyStroke(KeyEvent.VK_D, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx());
    }

    /**
     * Creates and returns dialog for delete prompt
     * 
     * @param allowAsking If false, no question will be asked no matter what settings are
     */
    public ConfirmRemoveDialog getConfirmDeleteDialog(boolean allowAsking) {
        return new ConfirmRemoveDialog(app, allowAsking);
    }

    @Override
    public void performAction(ActionEvent e) {
        performAction(e, true);
    }

    /**
     * Performs delete action
     * 
     * @param allowAsking If false, no question will be asked no matter what settings are
     */
    public void performAction(ActionEvent e, boolean allowAsking) {

        ProjectSession session = getProjectSession();
        ConfirmRemoveDialog dialog = getConfirmDeleteDialog(allowAsking);
        
        if (session.getSelectedObjEntity() != null) {
            ObjEntity entity = session.getSelectedObjEntity();
            removeOne(dialog, "ObjEntity", entity.getName(), session.getSelectedDataMap(), entity);
        } else if (session.getSelectedDbEntity() != null) {
            DbEntity entity = session.getSelectedDbEntity();
            removeOne(dialog, "DbEntity", entity.getName(), session.getSelectedDataMap(), entity);
        } else if (session.getSelectedQuery() != null) {
            NamedQuery query = session.getSelectedQuery();
            removeOne(dialog, "query", query.getName(), session.getSelectedDataMap(), query);
        } else if (session.getSelectedProcedure() != null) {
            Procedure procedure = session.getSelectedProcedure();
            removeOne(dialog, "procedure", procedure.getName(), session.getSelectedDataMap(), procedure);
        } else if (session.getSelectedEmbeddable() != null) {
            Embeddable embeddable = session.getSelectedEmbeddable();
            removeOne(dialog, "embeddable", embeddable.getClassName(), session.getSelectedDataMap(), embeddable);
        } else if (session.getSelectedDataMap() != null) {
            DataMap map = session.getSelectedDataMap();
            removeOne(dialog, "data map", map.getName(), session.project(), map);
        } else if (session.getSelectedPaths() != null) { // multiple deletion
            if (dialog.shouldDelete("selected objects")) {
                removeMany(session.getSelectedParentPath(), session.getSelectedPaths());
            }
        } else if(session.getSelectedObjRelationships().length > 0) {
      		removeObjRelationships(session, dialog, getProjectSession().getSelectedObjRelationships());
        } else if(session.getSelectedDbRelationships().length > 0) {
      		removeDBRelationships(session, dialog, getProjectSession().getSelectedDbRelationships());
        } else if(session.getSelectedObjAttributes().length > 0) {
      		removeObjAttributes(session, dialog, getProjectSession().getSelectedObjAttributes());
        } else if(session.getSelectedEmbeddableAttributes().length > 0) {
      		removeEmbAttributes(session, dialog, getProjectSession().getSelectedEmbeddableAttributes());
        } else if(session.getSelectedDbAttributes().length > 0) {
        	removeDbAttributes(session, dialog, getProjectSession().getSelectedDbAttributes());
        } else if(session.getSelectedProcedureParameters().length > 0) {
        	removeProcedureParameters(session.getSelectedProcedure(), session.getSelectedProcedureParameters());
        }

    }

    private void removeOne(
            ConfirmRemoveDialog dialog,
            String type,
            String name,
            ProjectNode parent,
            ProjectNode object) {

        if (dialog.shouldDelete(type, name)) {
            app.getUndoManager().addEdit(remove(object));
            getProjectSession().navigator().leaveRemoved(parent, object);
        }
    }

    private void removeMany(ProjectNode commonParent, ProjectNode[] objects) {
        ProjectSession session = getProjectSession();
        ProjectNode parent = commonParent != null ? commonParent : session.project();

        // leave the objects before removing them, as it takes the tree long to drop thousands of selected nodes
        session.navigator().goTo(parent);

        List<RemoveUndoableEdit> edits = new ArrayList<>();
        for (ProjectNode object : objects) {
            RemoveUndoableEdit edit = remove(object);
            if (edit != null) {
                edits.add(edit);
            }
        }

        app.getUndoManager().addEdit(new RemoveCompoundUndoableEdit(session, parent, edits));

        // the parent is already open, but its editor may still show the removed objects
        session.navigator().goTo(parent);
    }

    private void removeProcedureParameters(Procedure procedure, ProcedureParameter[] parameters) {
        ProjectSession session = getProjectSession();
        for (ProcedureParameter parameter : parameters) {
            procedure.removeCallParameter(parameter.getName());
            ProcedureParameterEvent e = ProcedureParameterEvent.ofRemove(app.getFrame(), parameter);
            session.fireProcedureParameterEvent(e);
        }
    }
    
    private void removeEmbAttributes(ProjectSession session, ConfirmRemoveDialog dialog, EmbeddableAttribute[] embAttrs) {
    	if (embAttrs != null && embAttrs.length > 0) {
        	if ((embAttrs.length == 1 && dialog.shouldDelete("DbAttribute", embAttrs[0].getName()))
                    || (embAttrs.length > 1 && dialog.shouldDelete("selected DbAttributes"))) {

        		Embeddable embeddable = session.getSelectedEmbeddable();

                app.getUndoManager()
                        .addEdit(new RemoveEmbeddableAttributeUndoableEdit(session, embeddable, embAttrs));

                for (EmbeddableAttribute attrib : embAttrs) {
                    embeddable.removeAttribute(attrib.getName());
                    EmbeddableAttributeEvent e = EmbeddableAttributeEvent.ofRemove(app.getFrame(),
                            attrib, embeddable);
                    session.fireEmbeddableAttributeEvent(e);
                }

                DataMapOps.removeBrokenObjToDbMappings(session.getSelectedDataMap());
        	}
    	}
	}

	private void removeObjAttributes(ProjectSession session, ConfirmRemoveDialog dialog, ObjAttribute[] objAttrs) {
    	if (objAttrs != null && objAttrs.length > 0) {
        	if ((objAttrs.length == 1 && dialog.shouldDelete("DbAttribute", objAttrs[0].getName()))
                    || (objAttrs.length > 1 && dialog.shouldDelete("selected DbAttributes"))) {

        		ObjEntity entity = session.getSelectedObjEntity();

                app.getUndoManager().addEdit(new RemoveObjAttributeUndoableEdit(session, entity, objAttrs));

                for (ObjAttribute attrib : objAttrs) {
                    entity.removeAttribute(attrib.getName());
                    ObjAttributeEvent e = ObjAttributeEvent.ofRemove(app.getFrame(), attrib, entity);
                    session.fireObjAttributeEvent(e);
                }

                DataMapOps.removeBrokenObjToDbMappings(session.getSelectedDataMap());
        	}
    	}
	}

	private void removeDbAttributes(ProjectSession session, ConfirmRemoveDialog dialog, DbAttribute[] dbAttrs) {
    	if (dbAttrs != null && dbAttrs.length > 0) {
        	if ((dbAttrs.length == 1 && dialog.shouldDelete("DbAttribute", dbAttrs[0].getName()))
                    || (dbAttrs.length > 1 && dialog.shouldDelete("selected DbAttributes"))) {

        		DbEntity entity = session.getSelectedDbEntity();

                app.getUndoManager()
                        .addEdit(new RemoveDbAttributeUndoableEdit(session, entity, dbAttrs));

                for (DbAttribute attrib : dbAttrs) {
                    entity.removeAttribute(attrib.getName());
                DbAttributeEvent e = DbAttributeEvent.ofRemove(app.getFrame(), attrib, entity);
                    session.fireDbAttributeEvent(e);
                }

                DataMapOps.removeBrokenObjToDbMappings(session.getSelectedDataMap());
        	}
    	}
    }
    
    private void removeDBRelationships(ProjectSession session, ConfirmRemoveDialog dialog, DbRelationship[] dbRels) {
		if (dbRels != null && dbRels.length > 0) {
			if ((dbRels.length == 1 && dialog.shouldDelete("DbRelationship", dbRels[0].getName()))
					|| (dbRels.length > 1 && dialog.shouldDelete("selected DbRelationships"))) {
				DbEntity entity = session.getSelectedDbEntity();
				
				for (DbRelationship rel : dbRels) {
					entity.removeRelationship(rel.getName());
					DbRelationshipEvent e = DbRelationshipEvent.ofRemove(app.getFrame(), rel, entity);
					session.fireDbRelationshipEvent(e);
				}

                DataMapOps.removeBrokenObjToDbMappings(session.getSelectedDataMap());
				app.getUndoManager().addEdit(new RemoveDbRelationshipUndoableEdit(session, entity, dbRels));
			}
		}
	}

	private void removeObjRelationships(ProjectSession session, ConfirmRemoveDialog dialog, ObjRelationship[] rels) {
		if ((rels.length == 1 && dialog.shouldDelete("ObjRelationship", rels[0].getName()))
				|| (rels.length > 1 && dialog.shouldDelete("selected ObjRelationships"))) {
			ObjEntity entity = session.getSelectedObjEntity();
			for (ObjRelationship rel : rels) {
				entity.removeRelationship(rel.getName());
ObjRelationshipEvent e = ObjRelationshipEvent.ofRemove(app.getFrame(), rel, entity);
				session.fireObjRelationshipEvent(e);
			}
			app.getUndoManager().addEdit(new RemoveObjRelationshipUndoableEdit(session, entity, rels));
		}		
	}

	public void removeDataMap(DataMap map) {
        ProjectSession session = getProjectSession();
        Project project = session.project();
        DataMapEvent e = DataMapEvent.ofRemove(app.getFrame(), map);

        project.getDataMaps().remove(map);

        session.fireDataMapEvent(e);
    }

    /**
     * Removes current DbEntity from its DataMap and fires "remove" EntityEvent.
     */
    public void removeDbEntity(DataMap map, DbEntity ent) {
        ProjectSession session = getProjectSession();

        DbEntityEvent e = DbEntityEvent.ofRemove(app.getFrame(), ent);

        map.removeDbEntity(ent.getName(), true);
        session.fireDbEntityEvent(e);
    }

    /**
     * Removes current Query from its DataMap and fires "remove" QueryEvent.
     */
    public void removeQuery(DataMap map, NamedQuery query) {
        ProjectSession session = getProjectSession();

        QueryEvent e = QueryEvent.ofRemove(app.getFrame(), query, map);

        map.removeNamedQuery(query.getName());
        session.fireQueryEvent(e);
    }

    /**
     * Removes current Procedure from its DataMap and fires "remove" ProcedureEvent.
     */
    public void removeProcedure(DataMap map, Procedure procedure) {
        ProjectSession session = getProjectSession();

        ProcedureEvent e = ProcedureEvent.ofRemove(app.getFrame(), procedure);

        map.removeProcedure(procedure.getName());
        session.fireProcedureEvent(e);
    }

    /**
     * Removes current object entity from its DataMap.
     */
    public void removeObjEntity(DataMap map, ObjEntity entity) {
        ProjectSession session = getProjectSession();

    ObjEntityEvent e = ObjEntityEvent.ofRemove(app.getFrame(), entity);

        map.removeObjEntity(entity.getName(), true);
        session.fireObjEntityEvent(e);

        // remove queries that depend on entity
        // TODO: (Andrus, 09/09/2005) show warning dialog?

        // clone to be able to remove within iterator...
        for (NamedQuery query : new ArrayList<>(map.getNamedQueries())) {
            if (isRootedIn(query, entity)) {
                removeQuery(map, query);
            }
        }
    }

    /**
     * Returns whether a query selects the objects of an ObjEntity. A select query names its root entity in the "from"
     * clause of its String, the other queries hold a reference to it, or its name.
     */
    private static boolean isRootedIn(NamedQuery query, ObjEntity entity) {
        Object root = switch (query) {
            case NamedSelectQuery select -> {
                SelectQueryInfo info = SelectQueryInfo.parse(select);
                yield info.isDbQuery() ? null : info.rootName();
            }
            case NamedSQLQuery sql -> sql.getRoot();
            case NamedProcedureQuery ignored -> null;
        };
        return root == entity || (root instanceof String name && name.equals(entity.getName()));
    }

    public void removeEmbeddable(DataMap map, Embeddable embeddable) {
        ProjectSession session = getProjectSession();

        EmbeddableEvent e = EmbeddableEvent.ofRemove(app.getFrame(), embeddable);

        map.removeEmbeddable(embeddable.getClassName());
        session.fireEmbeddableEvent(e, map);
    }

    /**
     * Returns <code>true</code> if last object in the path contains a removable object.
     */
    @Override
    public boolean enableForPath(ProjectNode object) {
        return (object instanceof Project)
                || (object instanceof DataMap)
                || (object instanceof Entity)
                || (object instanceof Attribute)
                || (object instanceof Relationship)
                || (object instanceof Procedure)
                || (object instanceof ProcedureParameter)
                || (object instanceof NamedQuery)
                || (object instanceof Embeddable)
                || (object instanceof EmbeddableAttribute);
    }

    // returns null if there is nothing to remove
    private RemoveUndoableEdit remove(ProjectNode object) {
        ProjectSession session = getProjectSession();

        // the edit goes first, as it remembers the relationships that are removed with the object
        return switch (object) {
            case DataMap m -> {
                RemoveUndoableEdit edit = new RemoveUndoableEdit(session, m);
                removeDataMap(m);
                yield edit;
            }
            case DbEntity e -> {
                RemoveUndoableEdit edit = new RemoveUndoableEdit(session, e.getDataMap(), e);
                removeDbEntity(e.getDataMap(), e);
                yield edit;
            }
            case ObjEntity e -> {
                RemoveUndoableEdit edit = new RemoveUndoableEdit(session, e.getDataMap(), e);
                removeObjEntity(e.getDataMap(), e);
                yield edit;
            }
            // a query has no DataMap if it was just removed together with its root entity
            case NamedQuery q when q.getDataMap() != null -> {
                RemoveUndoableEdit edit = new RemoveUndoableEdit(session, q.getDataMap(), q);
                removeQuery(q.getDataMap(), q);
                yield edit;
            }
            case Procedure p -> {
                RemoveUndoableEdit edit = new RemoveUndoableEdit(session, p.getDataMap(), p);
                removeProcedure(p.getDataMap(), p);
                yield edit;
            }
            case Embeddable e -> {
                RemoveUndoableEdit edit = new RemoveUndoableEdit(session, e.getDataMap(), e);
                removeEmbeddable(e.getDataMap(), e);
                yield edit;
            }
            default -> null;
        };
    }
}
