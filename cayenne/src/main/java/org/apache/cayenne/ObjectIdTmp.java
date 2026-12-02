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

package org.apache.cayenne;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Tmp {@link ObjectId}
 * @since 4.2
 */
class ObjectIdTmp implements ObjectId {

    private static final HexFormat HEX = HexFormat.of().withUpperCase();

    // temp ids never leave the JVM; a random start keeps hand-made 8-byte user keys (e.g. 1) from matching a counter
    private static final AtomicLong COUNTER = new AtomicLong(ThreadLocalRandom.current().nextLong());

    private final String entityName;
    private final long key;

    // a user-supplied key that is not 8 bytes long, compared by content
    private final byte[] userKey;

    private Map<String, Object> replacementId;

    ObjectIdTmp(String entityName, byte[] key) {
        this.entityName = entityName;
        if (key != null && key.length == 8) {
            long k = 0;
            for (byte b : key) {
                k = (k << 8) | (b & 0xFF);
            }
            this.key = k;
            this.userKey = null;
        } else {
            this.key = 0;
            this.userKey = key;
        }
    }

    ObjectIdTmp(String entityName) {
        this.entityName = entityName;
        this.key = COUNTER.getAndIncrement();
        this.userKey = null;
    }

    /**
     * Creates an id with the key of another temp id, but for a different entity.
     */
    ObjectIdTmp(String entityName, ObjectIdTmp keySource) {
        this.entityName = entityName;
        this.key = keySource.key;
        this.userKey = keySource.userKey;
    }

    @Override
    public boolean isTemporary() {
        return true;
    }

    @Override
    public String getEntityName() {
        return entityName;
    }

    /**
     * Returns a user key that is not 8 bytes long as is, otherwise a new 8-byte array.
     */
    @Override
    public byte[] getKey() {
        if (userKey != null) {
            return userKey;
        }

        byte[] bytes = new byte[8];
        for (int i = 0; i < 8; i++) {
            bytes[i] = (byte) (key >>> (56 - 8 * i));
        }
        return bytes;
    }

    @Override
    public Map<String, Object> getIdSnapshot() {
        if(replacementId != null) {
            return Collections.unmodifiableMap(replacementId);
        }
        return Collections.emptyMap();
    }

    @Override
    public Map<String, Object> getReplacementIdMap() {
        if(replacementId == null) {
            replacementId = new HashMap<>();
        }
        return replacementId;
    }

    @Override
    public ObjectId createReplacementId() {
        return ObjectId.of(entityName, replacementId);
    }

    @Override
    public boolean isReplacementIdAttached() {
        return replacementId != null && !replacementId.isEmpty();
    }

    @Override
    public String toString() {
        String keyString = userKey != null ? HEX.formatHex(userKey) : HEX.toHexDigits(key);
        return "<ObjectId:" + entityName + ",TEMP:" + keyString + ">";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }

        ObjectIdTmp that = (ObjectIdTmp) o;
        return key == that.key && Arrays.equals(userKey, that.userKey) && entityName.equals(that.entityName);
    }

    @Override
    public int hashCode() {
        return 31 * entityName.hashCode() + (userKey != null ? Arrays.hashCode(userKey) : Long.hashCode(key));
    }
}
