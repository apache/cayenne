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
# apache-cayenne-6 — Claude Code plugin

Apache Cayenne ORM workflows for Claude Code.

This plugin teaches Claude how to:

- Edit Cayenne DataMap (`*.map.xml`) and project descriptor (`cayenne-*.xml`) files a-la-carte (add entities, relationships, queries, embeddables). The DB layer (DbEntity / DbAttribute / DbRelationship) is left to DB import, and is only edited by hand if you explicitly say you don't use DB import.
- Reverse-engineer a database schema into a DataMap by driving CayenneModeler.
- Polish the reverse-engineered Object-layer names (entities, attributes, relationships) into idiomatic Java, fixing the few cases the deterministic name generator can't.
- Regenerate Java entity classes from a DataMap.
- Run a full DB sync — import, name cleanup, and class regeneration — as a single end-to-end workflow.
- Upgrade a project saved by an older Cayenne version, and make the code changes the upgrade requires.
- Bootstrap `CayenneRuntime` in a Java application and write `ObjectSelect` / `SQLQuery` queries.

The plugin assumes downstream **users of Cayenne** writing their own Java apps. It does *not* cover contributor workflows for hacking on Cayenne itself.

## Install

**Cayenne 6.0.** The plugin is versioned with Cayenne: `apache-cayenne-6` targets Cayenne 6.0, and its XML-editing, runtime, and query skills teach 6.0 idioms and API. Projects on Cayenne 5.0 should install `apache-cayenne-5` instead, which is the same plugin from the `STABLE-5.0` branch. There is no unversioned plugin; pick the one matching the project's Cayenne major version. The skills that drive the Cayenne MCP server (`cayenne-cgen`, `cayenne-modeler`, `cayenne-db-import`, `cayenne-full-db-sync`, `cayenne-upgrade`) will not work against Cayenne versions earlier than 5.0. For Cayenne 4.x and older, this plugin is not the right tool.

The plugin is distributed from the Apache Cayenne GitHub repository: **https://github.com/apache/cayenne**. Inside Claude Code:

```
# register the "marketplace"
/plugin marketplace add apache/cayenne

# install the plugin for Cayenne 6.0
/plugin install apache-cayenne-6@apache-cayenne

# or, for a project on Cayenne 5.0
/plugin install apache-cayenne-5@apache-cayenne
```

That's it. The plugin comes with the Cayenne MCP server: on the first start it downloads the server jar of its Cayenne version from Maven Central and caches it. The only requirement is **Java 21 or newer** on the `PATH`. The `apache-cayenne-5` plugin is different: it needs its MCP server set up by hand, as described in its own README.

Opening a project in CayenneModeler needs no install either: the first time, the server downloads the CayenneModeler jar of the same version from Maven Central (unless the server itself came from a Modeler download, in which case it uses that Modeler). Both jars are cached in the plugin's data directory (`${CLAUDE_PLUGIN_DATA}`), which Claude Code removes with the plugin.

When working on Cayenne itself, `mvn install` of `cayenne-mcp-server` and `cayenne-modeler` is enough: the jars of the plugin's version found in the local Maven repository (`~/.m2`) are used instead of the downloaded ones.

If the server can't start, the skills point at `/mcp` for the error instead of falling back to Maven or Gradle goals.

## What's in here

```
ai-plugin/
├── .claude-plugin/plugin.json   # manifest, incl. the MCP server declaration
├── mcp/CayenneMcpLauncher.java  # downloads, caches and starts the Cayenne MCP server
├── README.md                    # this file
├── skills/                      # auto-triggering workflows
│   ├── cayenne-modeling/        # edit *.map.xml and cayenne-*.xml
│   ├── cayenne-db-import/       # import a DB schema into the DataMap (model only)
│   ├── cayenne-model-naming/    # polish Obj-layer names after import / on request
│   ├── cayenne-cgen/            # regenerate Java classes via MCP
│   ├── cayenne-full-db-sync/    # orchestrate import → name cleanup → cgen
│   ├── cayenne-upgrade/         # upgrade an old project via MCP, fix the code
│   ├── cayenne-modeler/         # open the GUI on a project
│   ├── cayenne-runtime/         # bootstrap CayenneRuntime in an app
│   └── cayenne-query/           # write ObjectSelect / SQLQuery queries
└── references/                  # source-of-truth docs loaded by skills
    ├── project-layout.md
    ├── datamap-schema.md
    ├── project-descriptor-schema.md
    ├── dbimport-config.md
    ├── model-naming-conventions.md
    ├── model-naming-rename-safety.md
    ├── cgen-config.md
    ├── runtime-api.md
    ├── query-api.md
    └── mcp-tools.md
```

Each skill is a thin trigger that loads the right reference docs and walks Claude through the workflow.

ORM workflows go through:

1. Direct XML edits — primary path for a-la-carte Object-layer model changes (and DB-layer changes only when you explicitly don't use DB import).
2. MCP `dbimport_run` — the DB layer of the model, of any size, imported from the database.
3. MCP `cgen_run` — class generation.
4. MCP `upgrade_project` — upgrading projects saved by an older Cayenne version.
5. MCP `create_project` — creating a new empty project.
6. MCP `open_project` → CayenneModeler GUI — first-time DB connection setup, and visual editing.

and will NOT use Maven or Gradle plugins
