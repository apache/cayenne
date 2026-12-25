# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Apache Cayenne is a Java ORM and persistence framework. This is a multi-module Maven project targeting Java 21+.
When generating code, if appropraite use the latest Java syntax vs old (multiline-strings, new switches, etc.)

## Build Commands

```bash
# Full build
mvn clean verify

# Skip tests
mvn clean verify -DskipTests

# Build a single module and its dependencies
mvn clean verify -pl cayenne -am
```

## License Headers

Every source file needs an ASF license header. Apache Rat enforces this:

```bash
# Scans the whole source tree in a single pass from the root module. Skipped in every other
# module, so a recursive run costs nothing extra.
mvn apache-rat:check
```

The report lands in `target/rat.txt`. Exclusions live in `build-tools/rat-excludes` — the single
canonical list, also mirrored in regex form in `rat.sh` (the standalone-jar fallback).

Rat classifies generated files, binaries, archives, README-style notice files and anything matched
by `.gitignore` on its own, so those need no exclusion entry. Prefer adding a header over adding an
exclusion.

## Testing

Tests split into two suites driven by different plugins, and **selecting a single test uses a different property for each**:

- `*Test.java` — unit tests, run by Surefire on `mvn test`. Selector: `-Dtest=`
- `*IT.java` — integration tests, run by Failsafe on `mvn verify` (not `mvn test`). Selector: `-Dit.test=`

Passing `-Dtest=SomeIT` to `mvn test` will fail with "No tests matching pattern" because Surefire's default include patterns exclude `*IT.java`. Always pair `-Dit.test=` with `mvn verify`.

The `cayenneTestConnection` property selects the database backend for tests. Default is HSQL. HSQL, H2, Derby and
SQLite run in-process, the rest in Docker via TestContainers.

```bash
# Run all tests, unit + integration (HSQL)
mvn verify

# Run against a specific database
mvn verify -DcayenneTestConnection=h2
mvn verify -DcayenneTestConnection=derby
mvn verify -DcayenneTestConnection=sqlite       # not in CI
mvn verify -DcayenneTestConnection=mysql
mvn verify -DcayenneTestConnection=mariadb      # weekly CI run
mvn verify -DcayenneTestConnection=postgres
mvn verify -DcayenneTestConnection=sqlserver
mvn verify -DcayenneTestConnection=oracle       # weekly CI run
mvn verify -DcayenneTestConnection=db2          # x86 image; weekly CI run

# Skip tests
mvn verify -DskipITs        # skip integration tests, still run unit tests
mvn verify -DskipTests      # skip both

# --- Run a single UNIT test (*Test.java) — Surefire ---
mvn test -Dtest=PoolingDataSourceTest -Dsurefire.failIfNoSpecifiedTests=false -pl cayenne -am
mvn test -Dtest=PoolingDataSourceTest#testConnection -Dsurefire.failIfNoSpecifiedTests=false -pl cayenne -am
mvn test -Dtest=PoolingDataSourceTest -DcayenneTestConnection=h2 -Dsurefire.failIfNoSpecifiedTests=false -pl cayenne -am

# --- Run a single INTEGRATION test (*IT.java) — Failsafe ---
# Runs the IT plus all unit tests in the module (simple form):
mvn verify -Dit.test=Cay2412IT -Dfailsafe.failIfNoSpecifiedTests=false -pl cayenne -am
mvn verify -Dit.test=Cay2412IT#disjointByIdPrefetch -Dfailsafe.failIfNoSpecifiedTests=false -pl cayenne -am

# Runs only the IT, skipping unit tests in the same module (faster for iteration):
mvn verify -Dit.test=Cay2412IT \
    -Dtest='__nothing__' \
    -Dsurefire.failIfNoSpecifiedTests=false \
    -Dfailsafe.failIfNoSpecifiedTests=false \
    -pl cayenne -am
```

Why the `failIfNoSpecifiedTests=false` flags are needed when using `-am`: Surefire and Failsafe are bound in the parent `<pluginManagement>` and inherit into every reactor module, including upstream JAR modules that have no matching test class. Without these flags the build fails on the first such module. If you instead `cd` into the target module and the dependencies are already installed, you can omit both `-pl ... -am` and the flags.

## Module Structure

- **cayenne** — Core ORM library (main module to work with)
- **cayenne-di** — Lightweight DI container used internally
- **cayenne-project-tools** — Tools for saving, upgrading and validating Cayenne project files
- **cayenne-cgen** — Code generation from database schemas
- **cayenne-dbsync** — Database schema synchronization
- **cayenne-gradle-plugin**, **cayenne-maven-plugin**, **cayenne-ant** — Build tool integrations
- **cayenne-crypto**, **cayenne-commitlog**, **cayenne-jcache**, **cayenne-cache-invalidation** — Optional extension modules
- **cayenne-modeler** — CayenneModeler GUI application (Swing)


## Test Style

Test naming: `*Test.java` = unit tests (Surefire), `*IT.java` = integration tests (Failsafe).
All new tests must use JUnit 5. Test classes and methods must be `public`. Method names must not use the `test` prefix (e.g. `someFeature()` not `testSomeFeature()`).
Do not add `@since` tags to test classes — version tags are only meaningful on public API.

## Documentation Code Examples

The docs live in `docs/*` as Asciidoc. Java examples must not be typed inline in the `.adoc` files. They are tagged
regions of compiled (and, where possible, run) code, included in the docs by tag, so that they can not get out of sync
with the Cayenne API:

- `docs/cayenne-guide` — examples are in the JUnit tests under `src/test/java/org/apache/cayenne/docs` (`BaseTest`
  provides a runtime over an in-memory DB and the Artist / Painting / Gallery model). Whole-class examples are separate
  files in the subpackages (`lifecycle`, `customize`, etc.). Non-Java examples that can be checked (QL queries,
  expression Strings) are tagged in `src/test/resources/org/apache/cayenne/docs/*.txt` and read by the tests via
  `BaseTest.example(..)`.
- `docs/getting-started-guide` — examples are in the tutorial app under `src/main/java`. It is only compiled, as it
  needs a MySQL DB to run. The model and the generated classes there are the real output of the tutorial steps
  (DB import and class generation in CayenneModeler).

```java
// tag::where[]
List<Artist> objects = ObjectSelect.of(Artist.class).where(Artist.ARTIST_NAME.like("Pablo%")).select(context);
// end::where[]
```

```asciidoc
[source,java,indent=0]
----
include::{java-examples}/ObjectSelectTest.java[tags=where]
----
```

The docs build fails if an included tag is missing, and the guide examples fail to compile if they use deprecated API.

```bash
# Build the guide and run its example tests only
mvn verify -pl docs/cayenne-guide -am -Dtest='org/apache/cayenne/docs/**' -Dsurefire.failIfNoSpecifiedTests=false -DskipITs
```

## `pom.xml` Style

All POM plugins from submodules must be delcared in the parent module `<pluginManagement>`. All plugin versions should be 
declared as properties in the root pom.xml

Do not set `<scope>` inside `<dependencyManagement>` (except `<scope>import</scope>` for BOMs). `<dependencyManagement>`
pins versions only — each consuming `<dependency>` declares its own scope explicitly.


## Java Style

Never use fully-qualified class names inline in code. Always add a proper `import` statement and use the simple name.

Line width is 120 characters — applies to code, Javadoc, and other comments.

Avoid `var` — only use it when the type is immediately obvious from the right-hand side of the assignment
(e.g., `var list = new ArrayList<String>()`). Never use `var` for method return values, streams, or anything
that requires reading the right-hand side carefully to determine the type.

## CI Matrix

GitHub Actions runs on push to master/STABLE-* branches:
- JDK: 21, 25
- Databases: hsql, h2, derby, mysql, postgres, sqlserver

The less common databases (mariadb, oracle, db2) are tested weekly on master with JDK 21, or on demand, by the
"verify other databases" workflow (`.github/workflows/verify-other-dbs.yml`).

## Issue Tracker

JIRA: https://issues.apache.org/jira/browse/CAY — Ticket format: `CAY-XXXX`
