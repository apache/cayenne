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

package org.apache.cayenne.project.upgrade;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import java.util.ArrayList;
import java.util.List;

/**
 * Upgrade handler for the project version "13" Changes: DataNode removal from Cayenne projects. DataNodes are
 * configured in code, as Databases, via {@code CayenneRuntimeBuilder.addDatabase(..)}.
 *
 * @since 5.0
 */
public final class UpgradeHandler_V13 implements UpgradeHandler {

    @Override
    public String getVersion() {
        return "13";
    }

    @Override
    public void upgradeProjectDOM(ProjectUpgradeContext context) {
        upgradeProjectSchemaAndVersion(context);
        removeDataNodes(context);
        removeDataNodeInspections(context);
        upgradeDomainExtensionSchema(context, "validation");
    }

    @Override
    public void upgradeDataMapDOM(UpgradeContext context) {
        upgradeDataMapSchemaAndVersion(context);
        upgradeExtensionSchema(context, "cgen");
        upgradeExtensionSchema(context, "dbImport");
        upgradeInfoSchema(context);
    }

    private void upgradeProjectSchemaAndVersion(UpgradeContext upgradeUnit) {
        Element project = upgradeUnit.getDocument().getDocumentElement();
        project.setAttribute("xmlns", "http://cayenne.apache.org/schema/13/domain");
        project.setAttribute("xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance");
        project.setAttribute("xsi:schemaLocation", "http://cayenne.apache.org/schema/13/domain "
                + "https://cayenne.apache.org/schema/13/domain.xsd");
        project.setAttribute("project-version", "13");
    }

    private void upgradeDataMapSchemaAndVersion(UpgradeContext upgradeUnit) {
        Element dataMap = upgradeUnit.getDocument().getDocumentElement();
        dataMap.setAttribute("xmlns", "http://cayenne.apache.org/schema/13/modelMap");
        dataMap.setAttribute("xsi:schemaLocation", "http://cayenne.apache.org/schema/13/modelMap "
                + "https://cayenne.apache.org/schema/13/modelMap.xsd");
        dataMap.setAttribute("project-version", "13");
    }

    private void upgradeExtensionSchema(UpgradeContext upgradeUnit, String extension) {
        for (Element element : elements(upgradeUnit, "/data-map/*[local-name()='" + extension + "']")) {
            element.setAttribute("xmlns", "http://cayenne.apache.org/schema/13/" + extension.toLowerCase());
        }
    }

    private void upgradeDomainExtensionSchema(UpgradeContext upgradeUnit, String extension) {
        for (Element element : elements(upgradeUnit, "/domain/*[local-name()='" + extension + "']")) {
            element.setAttribute("xmlns", "http://cayenne.apache.org/schema/13/" + extension.toLowerCase());
        }
    }

    private void upgradeInfoSchema(UpgradeContext upgradeUnit) {
        for (Element element : elements(upgradeUnit, "//*[local-name()='property']")) {
            if (element.hasAttribute("xmlns:info")) {
                element.setAttribute("xmlns:info", "http://cayenne.apache.org/schema/13/info");
            }
        }
    }

    private void removeDataNodes(UpgradeContext upgradeUnit) {
        for (Element node : elements(upgradeUnit, "/domain/*[local-name()='node']")) {
            node.getParentNode().removeChild(node);
            upgradeUnit.recordChange("""
                    DataNode '%s' was removed from the project along with its connection parameters. \
                    Starting with project version 13, DataNodes are configured in code, as Databases, via \
                    CayenneRuntimeBuilder.addDatabase(..)""".formatted(node.getAttribute("name")),
                    nodeDetails(node), true);
        }
    }

    // the node settings needed to recreate it in code, except for the password
    private List<String> nodeDetails(Element node) {
        List<String> details = new ArrayList<>();
        addAdapterDetail(details, node);
        addAttributeDetail(details, node, "factory", "DataSource factory");
        addAttributeDetail(details, node, "parameters", "DataSource factory parameters");
        addAttributeDetail(details, node, "schema-update-strategy", "schema update strategy");

        for (Element child : childElements(node)) {
            switch (localName(child)) {
                case "map-ref" -> details.add("DataMap: " + child.getAttribute("name"));
                case "data-source" -> {
                    for (Element setting : childElements(child)) {
                        switch (localName(setting)) {
                            case "driver" -> addAttributeDetail(details, setting, "value", "JDBC driver");
                            case "url" -> addAttributeDetail(details, setting, "value", "JDBC URL");
                            case "connectionPool" -> {
                                addAttributeDetail(details, setting, "min", "min connections");
                                addAttributeDetail(details, setting, "max", "max connections");
                            }
                            case "login" -> {
                                addAttributeDetail(details, setting, "userName", "user name");
                                if (!setting.getAttribute("password").isEmpty()) {
                                    details.add("password: set in the old project, not shown");
                                }
                            }
                            default -> {
                            }
                        }
                    }
                }
                default -> {
                }
            }
        }
        return details;
    }

    // the node is recreated in code with the dialect name of the adapter (CAY-3094), so the name is reported instead
    // of the adapter class
    private void addAdapterDetail(List<String> details, Element node) {
        String adapter = node.getAttribute("adapter").trim();
        if (!adapter.isEmpty()) {
            String dialect = UpgradeHandler_V15.dialectForAdapter(adapter);
            details.add(dialect != null ? "dialect: " + dialect : "custom DbAdapter: " + adapter);
        }
    }

    private void addAttributeDetail(List<String> details, Element element, String attribute, String label) {
        String value = element.getAttribute(attribute).trim();
        if (!value.isEmpty()) {
            details.add(label + ": " + value);
        }
    }

    private static String localName(Element element) {
        return element.getLocalName() != null ? element.getLocalName() : element.getNodeName();
    }

    private List<Element> childElements(Element parent) {
        List<Element> elements = new ArrayList<>();
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element element) {
                elements.add(element);
            }
        }
        return elements;
    }

    private void removeDataNodeInspections(UpgradeContext upgradeUnit) {
        String path = "/domain/*[local-name()='validation']/*[local-name()='exclude']";
        for (Element exclude : elements(upgradeUnit, path)) {
            String inspection = exclude.getTextContent().trim();
            if (inspection.startsWith("DATA_NODE_") || inspection.equals("DATA_MAP_NODE_LINKAGE")) {
                exclude.getParentNode().removeChild(exclude);
            }
        }
    }

    private List<Element> elements(UpgradeContext upgradeUnit, String path) {
        XPath xpath = XPathFactory.newInstance().newXPath();
        NodeList nodes;
        try {
            nodes = (NodeList) xpath.evaluate(path, upgradeUnit.getDocument(), XPathConstants.NODESET);
        } catch (Exception e) {
            return List.of();
        }

        List<Element> elements = new ArrayList<>(nodes.getLength());
        for (int i = 0; i < nodes.getLength(); i++) {
            elements.add((Element) nodes.item(i));
        }
        return elements;
    }
}
