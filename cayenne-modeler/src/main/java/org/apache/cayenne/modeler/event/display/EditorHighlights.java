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

/**
 * What to highlight in the editor of an object when it is displayed. It is provided by the initiator of the navigation,
 * so the editors don't know what the highlights are about.
 */
public interface EditorHighlights {

    EditorHighlights NONE = new EditorHighlights() {
        @Override
        public String ofPart(EditorPart part) {
            return null;
        }

        @Override
        public String ofMember(Object member) {
            return null;
        }
    };

    /**
     * Returns the tooltip to highlight a field of the object with, or null for no highlight.
     */
    String ofPart(EditorPart part);

    /**
     * Returns the tooltip to highlight the table row of a member of the object with, such as an attribute or a
     * relationship, or null for no highlight.
     */
    String ofMember(Object member);
}
