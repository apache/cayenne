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
package org.apache.cayenne.access;

import org.apache.cayenne.CayenneRuntimeException;

/**
 * An exception thrown on attempts to access a CayenneRuntime after it was explicitly shut
 * down by the user.
 * 
 * @since 3.0
 */
public class DomainStoppedException extends CayenneRuntimeException {

    public DomainStoppedException() {
        super();
    }

    public DomainStoppedException(String messageFormat, Object... messageArgs) {
        super(messageFormat, messageArgs);
    }

    public DomainStoppedException(String messageFormat, Throwable cause,
            Object... messageArgs) {
        super(messageFormat, cause, messageArgs);
    }

    public DomainStoppedException(Throwable cause) {
        super(cause);
    }

}
