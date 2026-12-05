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
# Cayenne project layout

How a Cayenne project lays out on disk and how to locate the relevant files in a user's repo.

## Two file types

A Cayenne project consists of two kinds of XML files:

1. **Project descriptor** — one per project. File name pattern: `cayenne-*.xml` (e.g. `cayenne-mydb.xml`). Root element `<project>` in namespace `http://cayenne.apache.org/schema/15/project`. Lists DataMaps and DataNodes.
2. **DataMap files** — one or more per project. File name pattern: `*.map.xml` (commonly `<name>.map.xml`, where `<name>` matches the `<map name="...">` reference in the project descriptor). Root element `<dataMap>` in namespace `http://cayenne.apache.org/schema/15/dataMap`. Contains entities, relationships, queries.

The descriptor and its DataMaps live in the **same directory**. The descriptor references DataMaps by name only (no path), so they must be siblings on the classpath.

## Where to look

Common locations, in order of likelihood:

1. **`src/main/resources/`** of the module that bootstraps `CayenneRuntime`. This is the typical placement for a runtime-bundled project. Scan for `cayenne-*.xml` here first.
2. **`src/main/resources/<package>/`** — a subdirectory if the user wants to keep mapping files namespaced.
3. **Repo root or `cayenne/` subdir** — small projects sometimes keep mapping at the top.

To find them programmatically:

```bash
find . -name "cayenne-*.xml" -not -path "*/target/*" -not -path "*/build/*"
find . -name "*.map.xml" -not -path "*/target/*" -not -path "*/build/*"
```

Filter out `target/`, `build/`, and any test-resource paths unless the user is explicitly editing test fixtures.

If there is no project yet, create it with the `create_project` MCP tool (see `mcp-tools.md`), usually in
`src/main/resources/`. Don't write a new descriptor or DataMap by hand.

## Identifying the active project

If multiple `cayenne-*.xml` files exist, identify the one the application actually uses:

- Search the Java code for `CayenneRuntime.of().addConfig("...")` — the string argument is the descriptor file name (e.g. `"cayenne-mydb.xml"`).
- Or look for `addConfigs("...")` for multi-config setups.
- If none is found, the runtime may rely on auto-loading (`cayenne-project.xml` is *not* a Cayenne convention — Cayenne does not auto-load by a default name).

When ambiguous, ask the user which project they mean. Cache the answer for the rest of the session.

## What goes where

| Change | File to edit |
|---|---|
| Add/remove an `ObjEntity`, `DbEntity`, attribute, relationship, embeddable, named query | DataMap (`*.map.xml`) |
| Change a DataMap's `defaultPackage` or `defaultSuperclass` | DataMap (`*.map.xml`) — attributes of `<dataMap>` |
| Add/remove a DataMap from the project | Project descriptor (`cayenne-*.xml`) — `<map>` element |
| Add/configure a DataNode (DB connection) | Project descriptor (`cayenne-*.xml`) — `<node>` element |
| Embedded code-generation config (`<cgen>`) | DataMap (`*.map.xml`) |
| Embedded reverse-engineering config (`<dbImport>`) | DataMap (`*.map.xml`) |
| Comment on a mapping element | DataMap (`*.map.xml`) — `<comment>` element, first in the commented element |
| Validation inspections disabled in CayenneModeler | Project descriptor (`cayenne-*.xml`) — `<validation>` element |

Schema details live in `datamap-schema.md` and `project-descriptor-schema.md`.
