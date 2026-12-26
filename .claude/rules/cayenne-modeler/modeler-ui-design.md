---
paths:
  - "cayenne-modeler/**"
description: CayenneModeler UI design patterns (work in progress)
---

# CayenneModeler UI Design Patterns

**Work in progress.** These patterns started with the DB Import tab redesign (CAY-3103) and the validation
redesign. Most Modeler screens do not follow them yet. Apply them to new UI and to screens being reworked. Don't
retrofit an untouched screen as a side effect of an unrelated change, and don't copy an older screen's pattern
into new code just because it's nearby. The reference implementation is the `dbimport` package (`FilterRuleRow`,
`ImportFiltersPanel`, `DbImportTab`, `PreviewTree`, `DbPreviewPanel`).

## 1. Code reads as code

Code that the user reads or edits as code is set in a monospaced font: SQL, qualifiers and other expressions,
regexes, DB types and joins, logs. Names of project objects (DataMaps, entities, attributes, relationships, etc.) in
trees, lists and tables are labels, and stay in the UI font, same as prose (messages, hints). This includes the project
tree and the docked tools. The two fonts are a bundled pair designed to be used together, Inter and JetBrains Mono, so
they match in letter height and weight. Code set among UI-font text uses `Fonts.monospacedBeside(c, style)`,
half a point smaller than the component's font, as monospaced letters are wider and look larger. All-code blocks
(editors, logs) use `Fonts.monospaced(style, size)`.

## 2. Actions sit on what they act on

Prefer small flat glyph buttons on the row or section header over a toolbar whose buttons act on "the current
selection". Glyphs: `+` add (on a section header), `×` remove (on a row), `↕` sort, `▾` choose or open a menu,
`↗` go to, `⊘` turn off. Every glyph button gets a tooltip that names the exact target, e.g.
`Turn off "Java package not set"`. A glyph must be in the bundled UI font, which falls back to no other font: check
a new one with `Font.canDisplay`. The `▾` of a menu button and the arrows of collapsible rows are the tree icons
(`Tree.expandedIcon`, `Tree.collapsedIcon`), as the font has no `▾` or `▸`. The `⊘` is `TurnOffIcon`, as the font's
glyph is too wide for a glyph button. Don't use right-click menus as the only way to reach an action.

## 3. Lists are rows, not grids

For new lists, use a vertical box of row components (`BoxLayout` rows under section headers) instead of a
`JTable`. This gives per-row controls, inline errors and draft rows. A section header is a bold title, plus its
`+` and other glyphs. It may collapse. A section whose only item is about the section's own object is one row, not a
header over a row. Existing `CMTable` screens stay as they are until reworked.

Show a count only if the number tells the user something they need there, e.g. how many problems are left to fix, or how
many changes "Apply" will make. The number of items in a short list that is all visible, like the recent projects, is
noise. This goes for any count, wherever it is placed.

Column widths in a row list:
- Auto columns measure their widest cell, clamped to a min and a max.
- One fill column takes the remaining width.
- When space is short, columns shrink in a fixed order, and low-value columns hide first.
- Names are cut at the end, paths in the middle, at the folder boundaries, so that the start and the
  file name stay.

## 4. Edit in place, never in a modal

Text fields commit on Enter and on focus loss, and revert on Escape. Guard against the blur that follows an
Enter or Escape, so the field doesn't commit twice. An invalid value is shown on the field itself: FlatLaf
`FlatClientProperties.OUTLINE_ERROR` plus a tooltip with the message. Don't show a `JOptionPane` for validation
or confirmation of a routine edit.

## 5. One picker, one menu

Choosing among named things (a DataMap, a config, a target) is a `name ▾` button that opens a popup menu. It is
not a combo box next to separate add/rename/delete buttons; those actions go in the same menu.

## 6. Status is quiet

- No popup for success ("project is valid", "saved").
- Report outcomes in place: on the row, field or tree node they concern. There is no status bar.
- An operation with no visible result of its own (e.g. class generation) reports success with
  `MainFrame.showSuccess(..)`, a toast above the dock that goes away by itself.
- Take colors from `UIManager` keys (`Actions.Red`, `Label.disabledForeground`, `Component.borderColor`,
  `Table.gridColor`). Don't hard-code `new Color(..)`.

## 7. Validation

- **One level only.** There is no error/warning split. An inspection that isn't worth fixing gets turned off, not
  demoted.
- **Marks in the editors.** Going to a problem marks all the problems of that object and its members. So does an edit of
  the open object, once the live check runs. An object that is just opened has no marks. A form field gets the FlatLaf
  error outline, a table row a light red tint; either has the messages as its tooltip. A problem with no field of its
  own is not marked.
- **The initiator of the navigation decides how its target looks.** It passes the editor part and the highlights to
  `ProjectSession.navigateTo(..)`; the editors know nothing about validation or search.
- **Going to a problem** lands on what the inspection checks: the tab, the field, or the table cell, not just the
  object.
- **Full runs** cover the whole project and happen only on open, on save and on Validate (⇧⌘V). Their results go
  to the docked Problems panel. A run that finds problems opens the Problems panel (without taking
  the focus); Validate opens it either way. They never open a popup.
- **Live checks** cover only the object open in the editor and its members. For an open DataMap, that's the map's
  own fields, not its entities. Their results never show in the panel, only as
  marks in the editor: `LiveValidator` passes them to `ProjectSession.displayHighlights(..)`.
- **No checks for bulk changes.** DB import, entity sync and paste trigger no validation. A live check runs only
  when a model event's source is the open object or one of its members.

## 8. Docked tool windows

Long-lived output (log, validation problems, search results, import changes) goes in the bottom dock,
not in a modeless dialog. The dock is `ui.dock.Dock`, from `MainFrame.getDock()`. A tool implements `DockTool`;
`LogConsole` is the reference implementation.

- `id()` is stable and is saved in preferences.
- `title()` and `icon()` are shown on the tab. Call `Dock.titleChanged(id)` when either changes, e.g. a count in the
  title.
- `toolbar()` holds the tool's actions. The dock shows it, aligned right, in the tab strip while the tool is
  selected. Put tool actions there, not inside the tool's component.
- Register the tool in `Application` on startup. Open it with `show(id)`. Its menu or shortcut action
  calls `toggle(id)`.
- A tool that lists project objects (Problems, Search) shows them with `toolkit.rows.ObjectRowList`: the icon and the
  name of an object, then, right after the name and muted, the message or details. Counts are shown only in the
  toolbar, not on the rows. Members have the icons of `IconFactory.iconForObject(..)`. The icons with a "+" are only for
  the actions that create objects.

One tool is visible at a time. The dock is mounted in the frame only while a tool is open. A `−` glyph at the right end
of the tab strip closes all tools at once. Esc in a tool returns the focus to the editor. `DockPrefs` saves the open tools and the
selected tool.

The dock belongs to the project. With no project open it is hidden. When a project opens, the tools that were open
before come back (not for a new project), plus any tool with something to report (e.g. Problems after a validation
that finds problems). Closing the project hides the dock, but doesn't forget its tools.

## 9. Navigation

- **Whoever starts an operation decides where it ends.** An action, an undo edit or an import adds or removes all its
  objects first, and then goes to the result with one `ProjectSession.navigateTo(..)`, no matter how many objects it
  changed.
- **Model events don't navigate.** The project tree and the editors update what they show on `fire..Event(..)`, but
  adding or removing an object never opens another one.
- **There is one way to open an object: `ProjectSession.navigateTo(..)`**, or `navigateToAll(..)` for several
  ones. A created object is opened on its name field, with `EditorPart.NAME`. Only the project tree and the tables of
  the editors call `navigateWithinTree(..)` and `navigateWithinTable(..)`, when the user selects something in them.
- After removing one object, go to its neighbor with `ProjectSession.navigateFromRemoved(..)`; after removing many, go
  to their parent.
