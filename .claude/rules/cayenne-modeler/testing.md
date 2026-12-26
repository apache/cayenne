---
paths:
  - "cayenne-modeler/**"
description: CayenneModeler tests
---

# CayenneModeler Testing

Ask the user before adding a test that needs a display. The CI/CD machines have none, so such a test fails there with a
`HeadlessException`, even though it passes locally. Showing or packing a `JFrame`, `JDialog` or another window, `Robot`,
and the system clipboard all need a display.

Prefer tests that don't. Most Swing components can be created, sized with `setSize(..)`, laid out, sent events with
`dispatchEvent(..)` and painted to a `BufferedImage` with no window.

Run a new UI test without a display before calling it done:

```bash
# "-DargLine" has no effect, as the root pom.xml sets its own
JAVA_TOOL_OPTIONS=-Djava.awt.headless=true mvn test -Dtest=RecentProjectListTest \
    -Dsurefire.failIfNoSpecifiedTests=false -pl cayenne-modeler -am
```
