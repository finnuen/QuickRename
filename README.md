Direct download latest

Android        :  https://github.com/finnuen/QuickRename/releases/latest/download/QuickRename.apk

# QuickRename

Bulk-renames files and folders on Android without a computer. Pick a folder, build one rename
recipe — a prefix, a number, a word to drop, a find and replace — watch every new name in the
list before anything happens, then rename them all in one go. Undo puts the whole batch back.

![QuickRename on Android](docs/quickrename.png)

## What it does

- **Prefix and suffix** around the name, with `{date}`, `{time}`, `{name}` and `{ext}`
  tokens filled in per file.
- **Numbering** with a chosen digit count, start, step, separator, and before or after
  the name. Drag a row and the numbers follow the new order.
- **Find and replace**, literally or as a regular expression, with an optional match-case
  switch.
- **Delete words** from every name, kept in a list you can reuse between folders.
- **Clear the current name** and start from your own text.
- **Clean up case and spaces** — UPPER, lower or Title Case; trim, tighten, underscore or
  remove spaces.
- **Include the format** when find, replace and word removal should reach the extension, so
  `.zip` can become `.cbz`; leave it off and the extension is never touched.
- **Files and folders** — the picked folder opens as a list of its entries, both files and
  subfolders selectable from the start. Tick a file or a folder and that kind is locked in
  for the batch; the other kind's checkboxes dim. A folder row still opens when tapped, and
  its checkbox renames that folder on its own, never its contents.
- **Select what you like** — every row carries its number within its kind; tick rows one by
  one, long-press and slide to take a whole range at once, or open *Select…* for all, none,
  odd, even, or positions like `1-3, 7`. Sort once by name, date or size, or drag rows into
  your own order.
- **Undo** the last batch, including one interrupted by the app being closed.

Nothing is renamed until the button at the bottom is pressed, and the button says how many
files it will rename. A name that already exists, or that Android would refuse, is flagged
in the list and skipped rather than guessed at.

## How it works

QuickRename asks Android for one folder through the system folder picker. It has no storage
permission of its own: everything it can see and rename is inside the folder you picked. The
list shows that folder's files and subfolders one level at a time; tap a folder to open it and
the back arrow to return. Renames go through the folder's own provider, and the name is read
back afterwards, so what the list shows is what the entries are called.

A selection is one kind: files or folders, never both. The first row ticked chooses the kind;
after that the other kind's checkboxes are dimmed until the selection is cleared. The
numbered rows, *Select all*, *Odd*, *Even* and the positions field all count the active
kind's rows in the order shown. The picked folder is the workspace — to rename it, pick its
parent instead.

A batch that includes a swap or a case-only change renames through a temporary name first,
so two files can never be collapsed into one. A batch in progress is written to the app's
settings before the first rename; if the app is killed half way, the next launch offers to
put back what it got to.

Requires Android 8.0 or newer.

## Building

The build needs JDK 21 and the Android SDK (compile SDK 36). From a clean clone:

    build.bat --keep-version

It runs the unit tests and writes `build\QuickRename_v<version>.apk`. Without
`keystore.properties` the APK is debug-signed and named `-debug`, for testing only.
`build.bat` with no arguments bumps the version before building.

The rename rules are pure Kotlin in `app/src/main/java/com/finnuen/quickrename/rename/`
and are covered by unit tests; `gradlew.bat test` runs them on their own.

## Licence

Apache License 2.0 — see `LICENSE`.
