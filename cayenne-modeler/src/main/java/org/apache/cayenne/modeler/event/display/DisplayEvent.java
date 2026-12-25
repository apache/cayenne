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

package org.apache.cayenne.modeler.event.display;

import java.util.EventObject;

public abstract class DisplayEvent extends EventObject {

    private boolean revealing;
    private EditorPart editorPart;
    private EditorHighlights highlights;

    protected DisplayEvent(Object source) {
        super(source);
        this.highlights = EditorHighlights.NONE;
    }

    /**
     * Returns whether the user asked to go to the object from elsewhere, such as a problem or a search result. The
     * editor then scrolls to the table row of a displayed member, such as an attribute, and focuses it. The event is
     * delivered even if the object is displayed already.
     */
    public boolean isRevealing() {
        return revealing;
    }

    /**
     * Returns the part of the editor to go to when revealing the object, or null to go to the object itself.
     */
    public EditorPart getEditorPart() {
        return editorPart;
    }

    /**
     * Returns what to highlight in the editor of the object.
     */
    public EditorHighlights getHighlights() {
        return highlights;
    }

    /**
     * Makes this event a revealing one. How the revealed object looks is up to the initiator of the navigation.
     *
     * @param editorPart the part of the editor to go to, or null to go to the object itself
     */
    public void reveal(EditorPart editorPart, EditorHighlights highlights) {
        this.revealing = true;
        this.editorPart = editorPart;
        this.highlights = highlights;
    }
}
