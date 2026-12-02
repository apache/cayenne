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

package org.apache.cayenne.dba;

import java.security.SecureRandom;
import java.util.function.LongSupplier;
import java.util.random.RandomGenerator;

/**
 * Generates binary keys that start with a UUIDv7 (RFC 9562): a 48-bit millisecond timestamp, then random bits. Bytes
 * beyond the first 16 are random. A key never ends with 0x00, as BINARY trimming on read would change it.
 */
final class BinaryKeyGenerator {

    // SecureRandom, as a time-seeded generator would repeat its sequence in a cloned VM or a restored snapshot
    static final BinaryKeyGenerator DEFAULT = new BinaryKeyGenerator(new SecureRandom(), System::currentTimeMillis);

    private final RandomGenerator random;
    private final LongSupplier clock;

    BinaryKeyGenerator(RandomGenerator random, LongSupplier clock) {
        this.random = random;
        this.clock = clock;
    }

    byte[] generate(int length) {
        if (length < 16) {
            throw new IllegalArgumentException("A time-ordered key needs at least 16 bytes: " + length);
        }

        byte[] bytes = new byte[length];
        do {
            random.nextBytes(bytes);
        } while (bytes[length - 1] == 0);

        long t = clock.getAsLong();
        for (int i = 0; i < 6; i++) {
            bytes[i] = (byte) (t >>> (40 - 8 * i));
        }

        bytes[6] = (byte) ((bytes[6] & 0x0F) | 0x70); // version 7
        bytes[8] = (byte) ((bytes[8] & 0x3F) | 0x80); // variant 0b10
        return bytes;
    }
}
