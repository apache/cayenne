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

import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class BinaryKeyGeneratorTest {

    @ParameterizedTest
    @ValueSource(ints = {16, 17, 32, 123})
    public void length(int length) {
        assertEquals(length, BinaryKeyGenerator.DEFAULT.generate(length).length);
    }

    @Test
    public void tooShort() {
        assertThrows(IllegalArgumentException.class, () -> BinaryKeyGenerator.DEFAULT.generate(15));
    }

    @Test
    public void uuidV7() {
        long t = 0x0123_4567_89ABL;
        ByteBuffer key = ByteBuffer.wrap(new BinaryKeyGenerator(new SecureRandom(), () -> t).generate(20));
        UUID uuid = new UUID(key.getLong(), key.getLong());

        assertEquals(7, uuid.version());
        assertEquals(2, uuid.variant());
        assertEquals(t, uuid.getMostSignificantBits() >>> 16);
    }

    @Test
    public void noTrailingZero() {
        AtomicInteger fills = new AtomicInteger();

        // the first fill ends with 0x00
        RandomGenerator random = new RandomGenerator() {

            @Override
            public long nextLong() {
                throw new UnsupportedOperationException();
            }

            @Override
            public void nextBytes(byte[] bytes) {
                Arrays.fill(bytes, fills.getAndIncrement() == 0 ? (byte) 0 : (byte) 0xFF);
            }
        };

        byte[] key = new BinaryKeyGenerator(random, () -> 1L).generate(16);
        assertEquals(2, fills.get());
        assertEquals((byte) 0xFF, key[15]);
    }

    @Test
    public void timeOrdered() {
        AtomicLong clock = new AtomicLong(1_000);
        BinaryKeyGenerator keys = new BinaryKeyGenerator(new SecureRandom(), clock::get);

        byte[] k1 = keys.generate(16);
        clock.set(1_001);
        byte[] k2 = keys.generate(16);

        assertTrue(Arrays.compareUnsigned(k1, k2) < 0);
    }

    @Test
    public void concurrentUniqueness() {
        int count = 200_000;
        HexFormat hex = HexFormat.of();
        Set<String> keys = IntStream.range(0, count)
                .parallel()
                .mapToObj(i -> hex.formatHex(BinaryKeyGenerator.DEFAULT.generate(16)))
                .collect(Collectors.toSet());
        assertEquals(count, keys.size());
    }
}
