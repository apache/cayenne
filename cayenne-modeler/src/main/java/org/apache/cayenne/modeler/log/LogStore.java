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

import java.util.ArrayList;
import java.util.List;

/**
 * Collects the log messages of the application, whether or not there is anything on the screen to show them. The
 * messages come from any thread. The old ones are dropped when the log gets too long.
 */
public class LogStore implements LogAppender {

    private static final int MAX_LENGTH = 500_000;

    public record Message(String level, String text) {
    }

    /**
     * Notified of the changes in the thread that makes them, in the order they are made.
     */
    public interface Listener {

        void messageAppended(Message message);

        void cleared();
    }

    private final List<Message> messages;
    private final List<Listener> listeners;
    private int length;

    public LogStore() {
        this.messages = new ArrayList<>();
        this.listeners = new ArrayList<>();
    }

    @Override
    public synchronized void appendMessage(String level, String formattedMessage) {
        if (length > MAX_LENGTH) {
            clear();
        }

        Message message = new Message(level, formattedMessage);
        messages.add(message);
        length += formattedMessage.length();
        listeners.forEach(l -> l.messageAppended(message));
    }

    public synchronized void clear() {
        messages.clear();
        length = 0;
        listeners.forEach(Listener::cleared);
    }

    /**
     * Adds a listener for the messages that come after those returned from this method.
     *
     * @return all messages collected so far
     */
    public synchronized List<Message> addListener(Listener listener) {
        listeners.add(listener);

        // a snapshot, as other threads keep adding messages
        return new ArrayList<>(messages);
    }

    public synchronized void removeListener(Listener listener) {
        listeners.remove(listener);
    }
}
