<!--
	Licensed to the Apache Software Foundation (ASF) under one
	or more contributor license agreements.  See the NOTICE file
	distributed with this work for additional information
	regarding copyright ownership.  The ASF licenses this file
	to you under the Apache License, Version 2.0 (the
	"License"); you may not use this file except in compliance
	with the License.  You may obtain a copy of the License at
	
	https://www.apache.org/licenses/LICENSE-2.0
	
	Unless required by applicable law or agreed to in writing,
	software distributed under the License is distributed on an
	"AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
	KIND, either express or implied.  See the License for the
	specific language governing permissions and limitations
	under the License.   
-->
# Project descriptor XML schema (`cayenne-*.xml`)
# Project descriptor XML schema (`cayenne-*.xml`)

Reference for editing the top-level Cayenne project descriptor.

- **Namespace**: `http://cayenne.apache.org/schema/14/project`
- **XSD**: `http://cayenne.apache.org/schema/14/project.xsd`
- **Cayenne version**: 5.0. The schema version is the number in the namespace; there is no `project-version`
  attribute anymore. A descriptor with a `<domain>` root and a `project-version` attribute was saved by an older
  Cayenne version.

## Minimal descriptor

```xml
<?xml version="1.0" encoding="utf-8"?>
<project xmlns="http://cayenne.apache.org/schema/14/project"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://cayenne.apache.org/schema/14/project https://cayenne.apache.org/schema/14/project.xsd">
    <map name="mydb"/>
</project>
```

This references a sibling `mydb.map.xml`.

## Contents

The descriptor is a list of DataMaps and two project-wide switches. That is all the schema allows.

| Element/attribute | Meaning |
|---|---|
| `<map name="...">` | References a sibling DataMap file. Must match the `*.map.xml` file name minus the extension. A descriptor may list any number of maps. |
| `sharedCache="false"` | Attribute of `<project>`. Turns off the snapshot cache shared between all `ObjectContext`s. Default `true`. |
| `validateOnCommit="false"` | Attribute of `<project>`. Turns off object validation before commit. Default `true`. |

```xml
<project xmlns="http://cayenne.apache.org/schema/14/project" ...
         sharedCache="true"
         validateOnCommit="true">
    <map name="customers"/>
    <map name="orders"/>
</project>
```

All referenced `*.map.xml` files must sit in the same directory as the descriptor.

## Where the database connection goes

**Not here.** DataNodes (database connections) are not a part of the XML project. They are defined in code when the
runtime is created: `CayenneRuntimeBuilder.defaultDataNode(..)` and `addDataNode(..)`, see `runtime-api.md`.
This keeps DB credentials out of XML and lets the app pick the DataSource per environment (test, dev, prod).

The `<node>`, `<map-ref>` and `<data-source>` elements of the older descriptors are gone. An old descriptor that
still has them must be upgraded in CayenneModeler (the `cayenne-modeler` skill). The upgrade drops the nodes along
with their connection settings, so the connection has to be recreated in code.

## Anti-patterns

- Adding `<node>` or `<data-source>` elements, or a `project-version` attribute, from memory of older Cayenne
  versions — the schema rejects them.
- Referencing a DataMap that doesn't exist as a sibling file — the runtime will fail to load.
