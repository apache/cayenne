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
# Runtime API reference

How to bootstrap Cayenne in a Java application and use `ObjectContext` for CRUD.

**Availability: Cayenne 5.0 and later.** `CayenneRuntime` and `CayenneRuntimeBuilder` are 5.0 names — they were called `ServerRuntime` and `ServerRuntimeBuilder` (in package `org.apache.cayenne.configuration.server`) in Cayenne 4.x. If the user's project is on 4.x, the patterns below won't compile — this plugin is targeted at 6.0.

## CayenneRuntime — top-level container

`org.apache.cayenne.CayenneRuntime` is the entry point. One per application lifetime (or per data domain in multi-DB setups).

The project XML lists the DataMaps only. The databases (`org.apache.cayenne.db.Database`, called DataNodes before
6.0) are defined in code, on the builder. A Database is either a bare `DataSource`, or a `Database.of(name)` builder
when it needs a stable name or custom settings.

### 1. With the built-in connection pool

```java
import javax.sql.DataSource;
import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.datasource.CayenneDataSource;

DataSource dataSource = CayenneDataSource.of("jdbc:postgresql://localhost:5432/mydb")
        .userName("cayenne")
        .password("secret")
        .pool(1, 10)
        .build();

CayenneRuntime runtime = CayenneRuntime.of()
        .addProject("cayenne-mydb.xml")
        .defaultDatabase(dataSource)
        .build();
```

`CayenneDataSource.of(url)` detects the driver from the URL; `driverClass(String)` pins it. Other pool settings:
`maxQueueWaitTime(long)`, `validationQuery(String)` (by default, pooled connections are validated with
`Connection.isValid(..)`), `noValidation()`. `CayenneDataSource.fromProperties(Map)` reads the `cayenne.jdbc.*`
properties.

### 2. With an external DataSource (Spring, HikariCP, Bootique, etc.)

```java
DataSource ds = ...; // created elsewhere in your app

CayenneRuntime runtime = CayenneRuntime.of()
        .addProject("cayenne-mydb.xml")
        .defaultDatabase(ds)
        .build();
```

This path is preferred in production — your existing DI framework manages the pool, and Cayenne uses it.

### 3. Customized or multiple Databases

Use `Database.of(name)` (`org.apache.cayenne.db.Database`) to name a Database, pin its SQL dialect, or set the schema
update strategy. Pass the returned `Database.Builder` to the runtime builder as is (no `build()` call): the runtime
creates the Database on the first access to it. Link a Database to its DataMaps by name with `addDatabase(..)`; the default Database picks up every DataMap not
linked explicitly:

```java
import org.apache.cayenne.db.Database;
import org.apache.cayenne.db.Dialects;

Database.Builder node = Database.of("main")
        .dataSource(dataSource)
        .dialect(Dialects.POSTGRES)  // optional, detected from the DB if not set
        .createSchemaIfNeeded();  // create tables on first connection if the schema is missing

CayenneRuntime runtime = CayenneRuntime.of()
        .addProject("cayenne-project.xml")
        .addDatabase(ds1, "map1", "map2")
        .addDatabase(node, "map3")
        .defaultDatabase(ds3)
        .build();
```

### CayenneRuntimeBuilder methods

From `cayenne/src/main/java/org/apache/cayenne/CayenneRuntimeBuilder.java`:

| Method | Purpose |
|---|---|
| `addProject(String)` | Add a Cayenne project descriptor location. Resolved via classpath. Replaces the deprecated `addConfig(String)`. |
| `addProjects(String...)` / `addProjects(Collection)` | Add multiple descriptors. Replaces the deprecated `addConfigs(..)`. |
| `defaultDatabase(DataSource)` | The Database for every DataMap not linked to another Database. Named automatically. |
| `defaultDatabase(Database.Builder)` | The same, with a named and customized Database. |
| `addDatabase(DataSource, String... maps)` | A Database serving the named DataMaps. |
| `addDatabase(Database.Builder, String... maps)` | The same, with a named and customized Database. |
| `addModule(Module)` / `addModules(Collection)` | Add Cayenne DI modules to override defaults. |
| `disableModulesAutoLoading()` | Skip the `META-INF/services/CayenneRuntimeModuleProvider` auto-load — for tightly-controlled DI. |
| `build()` | Construct the `CayenneRuntime`. |

`Database.Builder` settings: `dataSource(DataSource)`, `dialect(String)` (a name from
`org.apache.cayenne.db.Dialects`, e.g. `"postgres"`),
`schemaUpdateStrategy(Class)`, `createSchemaIfNeeded()`, `throwOnPartialSchema()`, `pkGenerator(PkGenerator)`.

## Lifecycle

`CayenneRuntime` is **expensive** to create — it parses XML, validates the model, sets up the connection pool. Create it **once**, share it for the application lifetime, and call `shutdown()` on app exit:

```java
runtime.shutdown();
```

Never create a new `CayenneRuntime` per request.

## ObjectContext — the unit of work

`org.apache.cayenne.ObjectContext` is the per-request handle for CRUD. Get one from the runtime:

```java
ObjectContext ctx = runtime.newContext();
```

Each `ObjectContext`:

- Has its own session-level cache of loaded objects.
- Tracks modifications until you call `commitChanges()`.
- While ObjectContext is thread-safe, objects within in are **not thread-safe**. So read-only contexts can be used across threads, whereas read/write ones (those that change object state) would require a new context per request/thread.

### Core methods

```java
// Insert
Artist a = ctx.newObject(Artist.class);
a.setArtistName("Picasso");
ctx.commitChanges();

// Read by ID
Artist a = ObjectSelect.of(Artist.class).byId(42).selectOne(ctx);

// Update
a.setArtistName("Pablo Picasso");
ctx.commitChanges();

// Delete
ctx.deleteObject(a);
ctx.commitChanges();

// Rollback uncommitted changes
ctx.rollbackChanges();
```

### Transactions

`commitChanges()` runs inside an implicit transaction by default. For multi-step transactions, use `Cayenne.transactional`:

```java
import org.apache.cayenne.tx.BaseTransaction;
import org.apache.cayenne.tx.TransactionalOperation;

runtime.performInTransaction(() -> {
    Artist a = ctx.newObject(Artist.class);
    a.setArtistName("Picasso");
    ctx.commitChanges();

    Painting p = ctx.newObject(Painting.class);
    p.setArtist(a);
    p.setTitle("Guernica");
    ctx.commitChanges();
    return null;
});
```

If any step throws, the whole transaction rolls back.

## DI: integrating with external containers

Cayenne ships its own lightweight DI (`cayenne-di`). It does not require Spring, etc. To use Cayenne inside an application DI container (Spring, Bootique), bind `CayenneRuntime` as a singleton and decide how you want to create `ObjectContext` (request-scoped, method scoped, etc.)

## Common mistakes

- **Creating `CayenneRuntime` per request.** It's a heavyweight singleton. Cache it.
- **Sharing `ObjectContext` that change object state across threads.** Not safe. New context per thread.
- **Mixing objects across contexts.** A `Painting` loaded in context A cannot be assigned to an `Artist` in context B. Use `ctx.localObject(otherObject)` to copy across.
- **Forgetting `commitChanges()`.** Mutations to persistent objects stay in memory until commit.
