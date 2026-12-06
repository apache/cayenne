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

package org.apache.cayenne.project.xml;

import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import org.apache.cayenne.map.DataMap;
import org.apache.cayenne.project.Project;
import org.apache.cayenne.project.ProjectLoadingMode;
import org.xml.sax.Attributes;
import org.xml.sax.ContentHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

public abstract class BaseHandlerTest {

    /**
     * Parses the XML resource named after the test class.
     */
    protected void parse(String tag, HandlerFactory factory) throws Exception {
        try(InputStream in = BaseHandlerTest.class.getResource(getClass().getSimpleName() + ".xml").openStream()) {
            parse(tag, new InputSource(in), ProjectLoadingMode.RUNTIME, factory);
        }
    }

    /**
     * Parses an XML document passed as a String.
     */
    protected void parse(String tag, String xml, HandlerFactory factory) throws Exception {
        parse(tag, xml, ProjectLoadingMode.RUNTIME, factory);
    }

    protected void parse(String tag, String xml, ProjectLoadingMode loadingMode, HandlerFactory factory)
            throws Exception {
        parse(tag, new InputSource(new StringReader(xml)), loadingMode, factory);
    }

    protected DataMap parseDataMap(String xml, ProjectLoadingMode loadingMode) throws Exception {
        List<DataMapHandler> handlers = new ArrayList<>();
        parse("dataMap", xml, loadingMode, parent -> {
            DataMapHandler handler = new DataMapHandler(parent, new Project());
            handlers.add(handler);
            return handler;
        });
        return handlers.get(0).getDataMap();
    }

    private void parse(String tag, InputSource source, ProjectLoadingMode loadingMode, HandlerFactory factory)
            throws Exception {
        XMLReader parser = new XMLReaderProvider(false).get();
        DefaultHandler handler = new TestRootHandler(parser, tag, loadingMode, factory);
        parser.setContentHandler(handler);
        parser.parse(source);
    }

    public interface HandlerFactory {
        NamespaceAwareNestedTagHandler createHandler(NamespaceAwareNestedTagHandler parent);
    }

    public static class TestRootHandler extends NamespaceAwareNestedTagHandler {

        private String rootTag;
        private HandlerFactory factory;

        public TestRootHandler(XMLReader parser, String rootTag, ProjectLoadingMode loadingMode,
                               HandlerFactory factory) {
            super(new LoaderContext(parser, loadingMode));
            setTargetNamespace("");
            this.rootTag = rootTag;
            this.factory = factory;
        }

        @Override
        protected boolean processElement(String namespaceURI, String localName, Attributes attributes) throws SAXException {
            return false;
        }

        @Override
        protected ContentHandler createChildTagHandler(String namespaceURI, String localName, String qName, Attributes attributes) {
            if(localName.equals(rootTag)) {
                return factory.createHandler(this);
            }
            return super.createChildTagHandler(namespaceURI, localName, qName, attributes);
        }
    }

}
