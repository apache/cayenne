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

## One file per project

A Cayenne project is a single XML file, the **project descriptor**. Root element `<project>` in namespace
`http://cayenne.apache.org/schema/15/project`. The file name is up to the user: CayenneModeler and `create_project` save
a project under any `.xml` name, and the runtime loads a descriptor of any name passed to `addProject(..)`. Many projects
follow the old `cayenne-*.xml` naming (e.g. `cayenne-mydb.xml`), but don't rely on it: recognize a project by its
content (the namespace), not by its file name.

The project's **DataMaps** are stored inline, as `<dataMap name="...">` children of `<project>`. A project has one or
more of them. Each contains entities, relationships, queries and the embedded `<dbImport>` / `<cgen>` configs. The
`name` attribute is the DataMap name used by the MCP tools and the build plugins.

A project in an older format keeps its DataMaps in separate `*.map.xml` files next to the descriptor, referenced by
`<map name="..."/>` elements. If a descriptor has `<map>` elements, upgrade it with the `cayenne-upgrade` skill before
doing anything else; the upgrade merges the map files into the descriptor and deletes them.

## Where to look

Common locations, in order of likelihood:

1. **`src/main/resources/`** of the module that bootstraps `CayenneRuntime`. This is the typical placement for a runtime-bundled project.
2. **`src/main/resources/<package>/`** — a subdirectory if the user wants to keep project files namespaced.
3. **Repo root or `cayenne/` subdir** — small projects sometimes keep mapping at the top.

To find them, grep all XML files for the Cayenne project namespace. This also finds the projects in older formats
(`<domain>` root), which need the `cayenne-upgrade` skill first:

```bash
grep -rlE --include='*.xml' --exclude-dir=target --exclude-dir=build --exclude-dir=node_modules --exclude-dir=.git \
    'cayenne\.apache\.org/schema/[0-9]+/(project|domain)|<domains? project-version=' .
```

To list the DataMaps of a project, grep their names. Don't read the whole descriptor for this: it holds the whole
model and can be large.

```bash
grep -oE '<dataMap name="[^"]*"' path/to/cayenne-mydb.xml
```

Cayenne writes `name` as the first attribute of `<dataMap>`. If a hand-edited file has fewer matches than
`grep -c '<dataMap[ >]'` reports, look at the lines around each `<dataMap` (`grep -n -A3 '<dataMap[ >]'`).

Filter out `target/`, `build/`, and any test-resource paths unless the user is explicitly editing test fixtures.

If there is no project yet, create it with the `create_project` MCP tool (see `mcp-tools.md`), usually in
`src/main/resources/`. Don't write a new descriptor by hand. Use the file name the user asks for; if they don't care,
use `cayenne.xml`, the default of CayenneModeler.

## Identifying the active project

If multiple project descriptors exist, identify the one the application actually uses:

- Search the Java code for `CayenneRuntime.of().addProject("...")` (or the deprecated `addConfig("...")`) — the string argument is the descriptor file name (e.g. `"cayenne-mydb.xml"`).
- Or look for `addProjects("...")` (or the deprecated `addConfigs("...")`) for multi-project setups.
- If none is found, the location may come from the configuration of a framework integration (e.g. Bootique YAML): search the config files for the descriptor file name. Cayenne itself has no default project name and loads nothing that isn't passed to it.

When ambiguous, ask the user which project they mean. Cache the answer for the rest of the session.

## What goes where

Everything is in the project descriptor:

| Change | Where in the descriptor |
|---|---|
| Add/remove an `ObjEntity`, `DbEntity`, attribute, relationship, embeddable, named query | Inside the `<dataMap>` element |
| Change a DataMap's `defaultPackage` or `defaultSuperclass` | Attributes of `<dataMap>` |
| Add/remove a DataMap from the project | A `<dataMap name="...">` child of `<project>` |
| Embedded code-generation config (`<cgen>`) | Inside the `<dataMap>` element |
| Embedded reverse-engineering config (`<dbImport>`) | Inside the `<dataMap>` element |
| Comment on a mapping element | `<comment>` element, first in the commented element |
| Validation inspections disabled in CayenneModeler | `<validation>` element, after the `<dataMap>` elements |

Schema details live in `datamap-schema.md` and `project-descriptor-schema.md`.
