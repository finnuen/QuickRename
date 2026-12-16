# QuickRename — notes for the next change

A bulk renamer for Android files and folders. One recipe (prefix, suffix, numbering,
find/replace, words to delete, case and space cleanup) is applied to the entries the user
ticks in a folder they picked, with every new name previewed first and the whole batch
undoable. It has no storage permission; the system folder picker's grant is the app's only
reach.

## Build and run

    build.bat                 bump the version, run tests, build the APK
    build.bat --keep-version  build the version in version.txt unchanged
    build.bat --version 1.4   build as 1.4 and remember that

The version lives in `version.txt` and only `build.bat` writes it; it also feeds
`versionName`, `versionCode` and the APK name (`build\QuickRename_v<version>.apk`). The
build ends by printing the APK path. With `keystore.properties` present the APK is
release-signed; without it the build is debug-signed, named `-debug`, and not shippable.

Install and run: `adb install -r build\QuickRename_v<version>.apk`, then
`adb shell am start -n com.finnuen.quickrename/.MainActivity`. No folder can be opened
without the system picker, so a first-run check needs one tap on a folder.

Tests alone: `gradlew.bat test`. The tests are plain JVM tests and cover the rename rules
(including folder names, which have no extension), conflict detection, the temporary-name
planner and the positions parser used by the Select dialog; there is no device test.

The unit tests run on desktop Java, which is more forgiving than the regex engine Android
uses (ICU rejects an unescaped `}` that Java accepts). A change that touches a pattern is
worth one launch on a device or emulator before it is called done.

Build inputs: JDK 21 at `%LOCALAPPDATA%\Programs\jdk21` and the Android SDK. The build
prefers `E:\Android\Sdk` when it exists and falls back to `%LOCALAPPDATA%\Android\Sdk`;
`JAVA_HOME` / `ANDROID_HOME` override both.

The Gradle heap is deliberately 1536 MB. On this machine a build that runs while the emulator
is up can fail with "Failed to reserve memory for new overflow mark stack" and a test worker
that never writes results; that is the OS running out of commit, not a test failure. Stop the
emulator (or any JVM-heavy app) and rebuild. Do not raise `org.gradle.jvmargs` back to 4g.

## Where things live

| Path | What is in it |
| --- | --- |
| `app/src/main/java/com/finnuen/quickrename/rename/` | The rename rules, pure Kotlin, no Android imports |
| `rename/RenameRecipe.kt` | Every field of a recipe, and `Numbering` |
| `rename/RenameEngine.kt` | `buildName`: one name in, the new name and a problem out; folders have no extension |
| `rename/RenamePlanner.kt` | Applies the engine to the list, numbers only the selected, finds conflicts |
| `rename/TempPlanner.kt` | Which renames need a temporary name (swaps, chains, case-only) |
| `rename/FileName.kt` | Split name/extension, natural order, what makes a name unusable |
| `storage/FolderAccess.kt` | One-level listing of files and subfolders, and `renameDocument`; reads the name back |
| `storage/BatchRunner.kt` | Runs a batch, two-phase where needed, and builds the reverse batch |
| `data/Prefs.kt` | Every persisted setting: recipe, saved words, recent folders, split, batches |
| `data/RenameBatch.kt` | A batch as JSON (folder, items, finished flag) |
| `RenameViewModel.kt` | Screen state, order/selection, rename and undo orchestration |
| `ui/RenameScreen.kt` | Folder bar, split layout, divider, footer button and dialogs |
| `ui/FileListPane.kt` | Files and folders, folder open/back, drag-select, sort menu, drag handle; `ui/DragReorder.kt` is the drag |
| `ui/SelectionRange.kt` | The positions parser behind the Select dialog (`1-3, 7`) |
| `ui/Theme.kt` | Light teal, dark Night Owl (OpenChamber palette), status-bar icons |
| `ui/RecipePanel.kt` | The tools pane: compact rows, dropdowns for find/words/advanced |
| `ui/Components.kt` | Shared small widgets: compact fields, number steppers, chips, icon actions |
| `ui/SavedWordsSheet.kt` | Saved words, insert at the caret of the last focused field |
| `ui/Dialogs.kt` | Folder sheet, outcome, interrupted-batch, update and settings dialogs |
| `update/UpdateCheck.kt` | The once-a-day GitHub release check; API JSON, no self-download |
| `util/AppLog.kt` | The one log: `quickrename.log` in the app's external files folder |
| `tools/make_icon.ps1` | Draws `res/drawable-nodpi/ic_launcher_foreground.png` |
| `version.txt` | The version; written by `build.bat`, read by `app/build.gradle.kts` |

## What must keep working

- **The extension is always re-appended, and only "Include the format" lets edits reach
  it.** Off, find/replace and word removal see the base alone. On, they see the whole name,
  so `.zip` can become `.cbz` (or a deleted word can remove the extension); the edited result
  is split again and clear/prefix/suffix/numbering still act on the base. Clearing a name on
  its own can never drop the extension. A folder has no extension: `NameSource.isDirectory`
  makes the whole name the base, so dots in a folder name are ordinary characters and
  "Include the format" is moot.
- **The picked folder is the workspace; folders are opened, not recursed into.** The top bar
  shows the current folder; tapping a folder row opens it, and the back arrow pops a stack of
  visited directories (no parent lookups — they fail on opaque providers). The picked root
  itself is not in the list: to rename it, pick its parent. Navigation clears the selection.
- **A selection is one kind: files or folders, never both.** Both kinds are listed with a
  checkbox and start selectable; the first tick locks the kind and the other kind's checkboxes
  dim and stop taking taps (its rows stay visible, and a folder row still opens when tapped;
  a disabled checkbox carries an invisible tap-consumer overlay so a tap on it cannot open
  the folder). Folder checkboxes select the folder alone, never its contents. Numbers count
  each kind from 1 in the shown order — folders first, then files — and the Select dialog
  acts on the active kind: folders once a folder is ticked (or straight away when the folder
  holds no files), files otherwise. Folders sort before files within every sort mode.
- **Numbering follows the visible list order, not the file system.** `order` in the view
  model is the authority; `RenamePlanner` numbers only selected rows, in that order, so
  unselecting an entry renumbers without gaps.
- **Drag-select is one contiguous range rebuilt from a snapshot.** Long-press starts it and
  toggles the anchor; every move recomputes `anchor..hover` from `preDrag`, so sliding back
  restores the rows the finger has left. Only rows of the anchor's kind change, so a drag
  started on a folder never collects the files it passes. `userScrollEnabled = !dragActive` is
  what stops the list's own scroll from stealing the first move — the auto-scroll loop scrolls
  programmatically instead. A press in the last 40dp (the reorder handle) must not start a
  selection drag, and the tap that ends a drag is suppressed for 180ms so it cannot toggle
  the anchor twice.
- **The Select dialog acts on the active kind.** *All files* (or *All folders*), *Deselect
  all*, *Odd* and *Even* sit in a slim 2×2 grid; *Odd* and *Even* replace the selection with
  every other numbered row of the active kind, while a positions range adds to it and never
  removes anything, matching Lemon MTL. The positions count the active kind's rows in the
  order shown, from the number beside each checkbox, and the field's placeholder is the live
  `1-<total>`. Each action closes the dialog.
- **A row with a problem is never renamed.** `PlanRow.active` is the only thing the rename
  button counts, and it requires selected, no problem, not unchanged. The reason is shown by
  a 3dp red edge on the row alone — the text keeps its normal colours — and the footer counts
  how many were skipped; tapping that line opens `SkippedNamesDialog` with the entries and
  reasons. Do not colour the names red or add the reason text back as a third line.
- **A swap or a case-only rename goes through a temporary name.** `TempPlanner` decides;
  `BatchRunner` moves to `~qrtmp…` first. Removing that loses one of the two entries.
- **The batch is written to settings before the first rename** (finished = false), and the
  next launch offers Undo for it. Undo finds each entry by its recorded name in its recorded
  folder (`BatchRunner.undo` with `FolderAccess.children`), never by a stored document URI:
  the URI changes when the entry is renamed, so a batch interrupted half way could not be
  reversed otherwise. Each folder is read once for the whole batch, not once per entry, so a
  folder with a thousand entries still undoes in seconds. It reverses only entries still
  carrying the name the batch gave them, and reads the real name back after each rename
  because some providers dedupe silently.
- **No storage permission is ever added.** Listing and renaming go through the tree URI the
  picker returned, kept with `takePersistableUriPermission`.
- **The picker must stay a folder picker.** Renaming a document changes its URI, and a
  per-file `ACTION_OPEN_DOCUMENT` grant does not move with it: the app loses access to the
  file it just renamed, so the list cannot be reloaded and Undo cannot work. Only the tree
  grant covers renamed children. A multi-file picker was tried and reverted for this reason;
  do not reintroduce it without a different storage authority.
- **The tools pane scrolls on its own**, and the footer button stays visible. The split
  ratio is remembered; the chevron collapses the tools, the bar reopens them.
- **The update check never interrupts.** A failure is silence, never a dialog or an error
  at launch; only a newer tag shows anything.
- **Nothing is pushed from a build or a test.**

## Recipes

### Add a rename step

1. A field on `RenameRecipe` in `rename/RenameRecipe.kt` (and, if it is a choice, an enum).
2. Apply it in `RenameEngine.buildName` at the right point in the chain — find/replace →
   delete words → clear → case → spaces → prefix/suffix → numbering, with the extension
   split off first and re-appended last. The order is the feature.
3. A control in `ui/RecipePanel.kt`, calling `vm.updateRecipe { it.copy(...) }`.
4. Persist it: a key in `Prefs.recipeToJson` and the matching read in `recipeFromJson`, with a
   default that keeps old settings working.
5. A test in `rename/RenameEngineTest.kt` for the rule, and one in `RenamePlannerTest.kt` if
   it can create conflicts.

### Add a setting

1. A `var` with a key in `data/Prefs.kt` (one file, one `SharedPreferences` file).
2. State and a setter in `RenameViewModel.kt` that writes through to `Prefs`.
3. The control in `ui/RecipePanel.kt` (settings that shape names) or `ui/Dialogs.kt`
   (`SettingsSheet`, app behaviour).

### Change the layout

`ui/RenameScreen.kt` owns the vertical split: `FileListPane` above, `DividerBar`, then
`ToolsHeader` + `RecipePanel` below, with `Footer` outside the split. Heights are weights,
so the divider works by changing `splitRatio` (0.28–0.80) and committing it on drop.

The tools pane is deliberately short: `Include the format` and `Clear the current name` are
single rows at the top, and every other section is one folded row until it is needed — Name
(open by default, with `Saved words` in its header so the sheet is reachable while folded),
Numbers (its switch opens the fields; Digits, Start and Step carry `<` `>` steppers,
Separator does not), Find and replace, Words to remove and Advanced
(`Expander` in `RecipePanel.kt`). A new section should follow that shape: a `titleSmall`
header with a one-line summary of its state while closed, and its fields only while open. Do
not put an always-visible card back in; that is what made the pane scroll.

The list header carries the selected count, *Select…* (all files/folders, none, odd, even or
positions), the sort menu and refresh; a tap on a file toggles it, a tap on a folder opens
it, a folder's checkbox selects it, and a long-press starts a drag range of the same kind.

## Marked ground

- `build/` and `app/build/` are output; `build.bat` copies the APK into `build/`.
- `app/src/main/res/drawable-nodpi/ic_launcher_foreground.png` is generated by
  `tools/make_icon.ps1`; edit the script, not the PNG.
- `keystore.properties` and `_Keys/*.jks` are signing material. `keystore.properties` is
  gitignored and the key lives outside the repository; never commit either.
- `version.txt` is written by the build, never by hand.
- `gradle/wrapper/`, `gradlew`, `gradlew.bat` come from the Gradle wrapper; do not hand-edit.
- `.env` and anything secret is gitignored; there is no `.env` in use here.
