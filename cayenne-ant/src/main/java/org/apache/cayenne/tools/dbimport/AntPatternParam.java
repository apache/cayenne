/*
 *    Licensed to the Apache Software Foundation (ASF) under one
 *    or more contributor license agreements.  See the NOTICE file
 *    distributed with this work for additional information
 *    regarding copyright ownership.  The ASF licenses this file
 *    to you under the Apache License, Version 2.0 (the
 *    "License"); you may not use this file except in compliance
 *    with the License.  You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing,
 *    software distributed under the License is distributed on an
 *    "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *    KIND, either express or implied.  See the License for the
 *    specific language governing permissions and limitations
 *    under the License.
 */
package org.apache.cayenne.tools.dbimport;

import java.util.function.Supplier;

import org.apache.cayenne.project.dbimport.PatternParam;

/**
 * Ant configuration of a single include or exclude pattern. The pattern can be given as the "pattern" (or "name")
 * attribute, as the element text, or as a nested {@code <pattern>} element.
 *
 * @since 6.0
 */
public class AntPatternParam {

    private String pattern;

    public String getPattern() {
        return pattern;
    }

    public void setPattern(String pattern) {
        this.pattern = pattern;
    }

    public void setName(String name) {
        setPattern(name);
    }

    public void addText(String text) {
        if (!text.isBlank()) {
            setPattern(text);
        }
    }

    public void addConfiguredPattern(AntTextElement pattern) {
        setPattern(pattern.getName());
    }

    <T extends PatternParam> T toPatternParam(Supplier<T> factory) {
        T param = factory.get();
        param.setPattern(pattern);
        return param;
    }
}
