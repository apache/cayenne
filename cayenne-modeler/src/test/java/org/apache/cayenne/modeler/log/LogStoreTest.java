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
package org.apache.cayenne.modeler.log;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class LogStoreTest {

    private LogStore log;
    private List<String> heard;
    private LogStore.Listener listener;

    @BeforeEach
    public void before() {
        log = new LogStore();
        heard = new ArrayList<>();
        listener = new LogStore.Listener() {
            @Override
            public void messageAppended(LogStore.Message message) {
                heard.add(message.level() + ":" + message.text());
            }

            @Override
            public void cleared() {
                heard.add("cleared");
            }
        };
    }

    @Test
    public void collectsWithNoListeners() {
        log.appendMessage("INFO", "a");
        log.appendMessage("WARN", "b");

        assertEquals(
                List.of(new LogStore.Message("INFO", "a"), new LogStore.Message("WARN", "b")),
                log.addListener(listener));
        assertEquals(List.of(), heard);
    }

    @Test
    public void listener() {
        log.addListener(listener);
        log.appendMessage("INFO", "a");
        log.clear();
        log.removeListener(listener);
        log.appendMessage("INFO", "b");

        assertEquals(List.of("INFO:a", "cleared"), heard);
        assertEquals(List.of(new LogStore.Message("INFO", "b")), log.addListener(listener));
    }

    @Test
    public void dropsOldMessages() {
        log.addListener(listener);
        String large = "x".repeat(500_001);
        log.appendMessage("INFO", large);
        log.appendMessage("INFO", "a");

        assertEquals(List.of("INFO:" + large, "cleared", "INFO:a"), heard);
        assertEquals(List.of(new LogStore.Message("INFO", "a")), log.addListener(listener));
    }
}
