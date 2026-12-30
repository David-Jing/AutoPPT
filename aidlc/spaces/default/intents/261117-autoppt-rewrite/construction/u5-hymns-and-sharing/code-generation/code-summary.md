# Code Summary: u5-hymns-and-sharing

Covers every step of `code-generation-plan.md` (63 of 63 tasks) and the Step 22 changes. In Step 22 the migration is done (below), and David finished the walk-through and the demo: "Everything looks good and seems to be working."

## What was built

### core

- New package `autoppt.core.hymns`: `HymnIds` (a new hymn's id, with `-2`, `-3` for a taken one), `HymnLyrics` (typed text to blocks and back), `HymnShareRequest`, `ShareKind`, `ShareOutcome`, `ShareHymn` (Save, Add and Delete for everyone, the first save wins, the messages the shared library records, one log line per action) and `ReloadAllHymns` (all or nothing).
- `service`: `LocalHymnEdit` and `HymnRowState`; `RowSnapshot` holds the row's `hymnEdit`; `ServiceStore` keeps it in `service.json`; `ServiceBuilder` owns the rules for the edit, the "newer version" badge, the buttons, the "Type the lyrics." warning, New hymn, Discard, Use my text, clearing, the share request and its result.
- `model`: `Written` (path, bytes sent and SHA). `ports`: `HymnStorePort` returns `Written`; `LibrarySyncPort` gains `recordWritten` and `recordDeleted`.
- Test fixtures: `FakeHymnStore` and `FakeLibrarySync` follow the ports.

### library

- `HymnFileWriter` writes a hymn file the app reads back, keeping unknown front-matter keys; `writeProposed` leaves out `updated` and `updatedBy`.
- `HymnStore` sends one request per save, add or delete to `hymns/<id>.md`, maps the replies to failure kinds and logs the kind and code only.
- `LibrarySync.recordWritten` and `recordDeleted` change this computer's copy at once; `FileService` changed for the new requests.

### app

- Main window: `MainWindowViewModel` handles editing, New hymn, Discard, Use my text, the question before choosing over changes, Save, Add and Delete for everyone, the action line and the problem dialogs. `TaskKind` gains `HYMN_SHARE` and `HYMN_RELOAD`.
- Editor: `HymnEditor` replaces the read-only `HymnPicker` (deleted with its test), with `HymnAsker` and `WrapRow`. New hymn is the "⊕" button beside the drop-down (`hymn.new`, tooltip and accessible name "New hymn…"), not a drop-down entry (Step 22 feedback 1).
- Dialogs: New hymn (and `NewHymnViewModel`), the hymn questions, the hymn problem, Reload progress and Reload failed.
- Settings: Reload all hymns (`SettingsViewModel`, `HymnReloads`, `SettingsDialog`).
- `AppModule` binds `HymnStorePort` to `HymnStore`. New lines in both `messages.properties`.

### app migration (developer only)

Source sets `app/src/migration` and `app/src/migrationTest`, the `migrationTest` task (part of `check`) and the `migrateHymns` task in `app/build.gradle.kts`.

- `MigrateHymnsMain`: stops before reading when the archive or database is missing or the output folder is not empty (hidden entries such as `.DS_Store` do not count), then reads, writes the files and the report, and prints one line per Sunday folder.
- `ArchiveReader`, `HymnSlides`, `HymnCollection`: find hymns in the past PPTs by their titles; the newest Sunday wins.
- `TitleCase`, `LegacyDatabase`, `ProposedFiles`, `ReviewReport`: title case, the database fallback, the `hymns/<id>.md` files and `report.md`.

## Key implementation decisions

- `ServiceBuilder` owns every rule about a hymn row; the view model only starts the tasks and shows their state.
- A save sends the version the edit was based on, never the version now in this computer's copy.
- The app and the migration write hymn files with the same `HymnFileWriter`. It writes front-matter text in double quotes and drops YAML comments, so the first app save of a hand-written hymn file shows quoting changes in the shared library's history.
- The lyrics box is rewritten only when the row's blocks differ from the box's blocks, so typing back to the shared text keeps the caret and scroll position.

### The migration (Step 20)

- **Title case.** Words are split at spaces. The first Latin letter of a word is the capital unless a digit comes before it ("1st" stays "1st"). A hyphenated word is one word ("Spirit-filled"). "First" is the first word holding a letter or digit.
- **Other titles.** The PPT spellings that still differ from the proposed title after title case.
- **Database layout** (Step 22: the real schema, read by the orchestrator). The table `Hymn` has one row per slide: `HymnName`, `Version`, `Number`, `End`, `Lyrics`, `Comments`. One hymn per `HymnName`, from its highest `Version`, one block per row in `Number` order. The console prints `Database: <n> hymns read from table Hymn` (distinct names, including those also in a PPT). When there is no `Hymn` table with `HymnName`, `Version`, `Number` and `Lyrics`, the console and the report list the tables and columns found, and the PPT hymns are still written.
- **Database rows.** A name with no title or no lyrics is listed in the report. An empty line inside one row's text is dropped, so the row stays one block.
- **Report.** `report.md` has these sections, each "None." when empty: Hymns; Title variants merged; Possible duplicates (same first line); Blocks that differ between PPTs; PPTs and slides it could not read (database problems are listed here too); Folders with no PPT to read; Hymns split or repeated in one PPT.
- **Log file.** The SQLite driver starts the app's logging, so `migrateHymns` points it at `app/build/migration-logs`, away from the app's own log folder.

## How to run U5's tests

Gradle runs in the scratch copy, synced first, as `unit-test-instructions.md` says. Each command runs on its own.

```
./gradlew :core:test --no-daemon --tests 'autoppt.core.hymns.*' --tests 'autoppt.core.service.LocalHymnEditTest' --tests 'autoppt.core.service.ServiceStoreTest' --tests 'autoppt.core.service.ServiceBuilderTest' --tests 'autoppt.core.fakes.FakeHymnStoreTest'
./gradlew :library:test --no-daemon --tests 'autoppt.library.HymnFileWriterTest' --tests 'autoppt.library.HymnStoreTest' --tests 'autoppt.library.LibrarySyncTest'
./gradlew :app:test --no-daemon --tests 'autoppt.app.main.MainWindowViewModelTest' --tests 'autoppt.app.log.LoggingTest' --tests 'autoppt.app.dialogs.NewHymnViewModelTest' --tests 'autoppt.app.dialogs.HymnDialogsTest' --tests 'autoppt.app.editor.HymnEditorTest' --tests 'autoppt.app.settings.SettingsViewModelTest' --tests 'autoppt.app.ui.WordingTest'
./gradlew :app:migrationTest --no-daemon
./gradlew build --no-daemon
```

## How to run the migration

Download the archive to the Mac first ("Always Keep on This Device"). Use a new, empty output folder. Relative paths are resolved against the project folder.

```
./gradlew :app:migrateHymns -Parchive=<archive folder> -Pdatabase=<HymnDatabase.db> -Pout=<new empty folder>
```

Review `report.md` and `hymns/`, edit or delete as needed, then commit the files to AutoPPTData by hand. The tool writes nothing to the shared library.

## Test results

Final `./gradlew build --no-daemon --rerun-tasks` in the scratch copy, 2026-12-30, after Step 22 feedback 1 to 4, the database layout and the lyrics in text boxes: successful.

| Module and task | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| core `test` | 866 | 0 | 0 | 0 |
| google `test` | 82 | 0 | 0 | 0 |
| esv `test` | 26 | 0 | 0 | 0 |
| library `test` | 52 | 0 | 0 | 0 |
| app `test` | 435 | 0 | 0 | 0 |
| app `migrationTest` | 44 | 0 | 0 | 0 |
| Total | 1505 | 0 | 0 | 0 |

Core line coverage: 96.55% (3810 of 3946 lines).

One `migrateHymns` run was made on a made-up sample (an empty Sunday folder and a one-hymn database) in the scratch copy: exit 0, one proposed file and the report.

## Runtime dependencies (NFR15.1, NFR16.1)

Checked 2026-12-29 with `./gradlew :app:dependencies --configuration runtimeClasspath` in the scratch copy: `:app:runtimeClasspath` holds no `poi`, `xmlbeans` or `sqlite` artifact. Its only `commons-compress` is the 1.28.0 that the library module already brought. The migration configurations use `poi-ooxml` 6.0.1 and `sqlite-jdbc` 3.55.0.0.

## The migration run (Step 22)

Done on 2026-12-30. `migrateHymns` ran once on the real archive and `HymnDatabase.db`, after the text-box and database-layout fixes.

| | Count |
|---|---|
| PPTs read | 252 |
| Hymns taken from the database (in no PPT) | 116 |
| Proposed hymn files | 205 |
| After merging 30 duplicate groups and one more pair | 172 |
| After removing one reading that was not a hymn | 171 |
| Committed to AutoPPTData (ab91e85) | 171 |

The duplicates were merged by agents reviewing the proposed files, not by the tool. David accepted the result: "That's fine, the users can edit the hymns as they see fit. We can mark the migration as completed."

## Tests written but not executed in this stage, and checks not made

- The Step 22 walk-through was done by David by hand, on screen ("Everything looks good and seems to be working."); it is not an automated test.
- The real migration run is done (see "The migration run" below); it is not an automated test.
- The demo and the check of a real PPT in Google Drive (NFR13.3): done by David by hand in Step 22.
- No test opens a Swing window; look, contrast (NFR8.2, AC18.4.2) and real focus order were checked only in David's walk-through. No screen reader was used.
- The Settings row and the reload dialogs have no headless layout test.
- No call was made to the real shared library; `HymnStore` is tested against WireMock.
- No test run was made with the network blocked.

## Deviations from the plan and orchestrator rulings

- **New hymn button (Step 22 feedback 1, David).** "New hymn…" is no longer the drop-down's last entry, as Step 16 planned; it is the "⊕" button beside the drop-down. Since Step 22 feedback 2 the button shows no text: it paints a filled disc in the theme's accent colour (`Component.accentColor`: `#2675BF` light, `#4B6EAF` dark; white plus at 4.80:1 and 5.06:1) with a white plus, square at the drop-down's height (23 px on this Mac, disc 19 px), so no font is needed on any system. The empty-library hint now says "or choose ⊕ to add one". A search that matches nothing closes the list.
- **Database layout (Step 22).** The column guessing of Step 20 is replaced by the real `Hymn` table layout.
- **Settings reset row (Step 22 feedback 3, David).** The Reload all hymns button reads "Reset all local hymn edits"; its hint moved into the tooltip "Downloads every hymn again from the shared library. Unsaved hymn changes are lost."; the dialogs and lines say "Reset all local hymn edits?", "Resetting local hymn edits", "⚠ Couldn't reset the hymns. Nothing was changed." and "✔ Every hymn now matches the shared library.". Check for updates' line and the reset line each keep a fixed two-line space (34 px here), so the reset row no longer moves; `SettingsDialogTest` (new) lays the rows out headless through `SettingsDialog.addHymnRows`. Internal names still say reload.
- **Hymn messages in one place (Step 22 feedback 4, David).** Every hymn message sits under the three buttons, 4 px apart, in this order: the action line; "● Unsaved changes" (named "● Only on this computer" until feedback 5); "⚠ A newer shared version is available"; "This hymn is no longer in the shared library. Its lyrics are kept for this service."; "To delete this hymn, first choose Use my text on the newer version or Discard my changes.". The mark and the badge were beside the Lyrics label; the gone note was under the drop-down; the delete hint was in the newer-version panel. The mark and badge are now status lines that wrap (`StatusLine.showDot`). The row's warning line stays under the heading.
- **Edit mark text (Step 22 feedback 5, David).** The mark reads "● Unsaved changes", where it read "● Only on this computer" (8eb2f7e tried "Not saved for everyone yet" first; 4b1ce1e settled on "Unsaved changes"). frontend-components.md and functional-spec.md were changed to match and marked Step 22 feedback 5. Build after it: core 866, google 82, esv 26, library 52, app `test` 435, app `migrationTest` 44 (1,505).
- **Changed directly at David's request, outside AI-DLC (no AI-DLC record):**
  - 4380803: the main window's passed-date message is one line under the date selector (`MainWindow.java`, listed in the source manifest).
  - c7a01f8: Settings' Check for updates shows its result beside the button, with a checkmark when hymns are up to date.
  - 42f58f6: Settings has no gap between Check for updates and Reset all local hymn edits; the reset success line reads "✔ Every hymn was reset.".
  - 764553a: opening the hymn drop-down shows every hymn; typing filters it.
  - 9fea05d: the hymn list stays closed after a pick.
  - 32d578a: a pick's two-step text change no longer reopens the hymn list.

- **422 on add.** Every 422 on an add is a conflict; contract C2 and C11 were changed to match (archived first).
- **Arrow keys.** In the open hymn list they only move the highlight; Enter picks.
- **Empty-library hint.** It mentions New hymn (FR3.8).
- **Mid-swap disk failure.** Not handled. From reading the code, a disk error while the downloaded copy is swapped in leaves this computer's copy without hymns until a full download, and Reload all hymns would say nothing changed.
- **Reload with an unreadable configuration.** The old configuration stays, the edits are still cleared and the line says the hymns were reloaded.
- **Log results.** The hymn action log line also uses `deleted` and `reloaded` (design documents changed in Step 9).
- **Full-width counter.** "（n/N）", with full-width digits and slash, counts like "(n/N)".
- **Output folder.** Hidden entries are ignored by the not-empty check.
- **Split or repeated hymns.** No change to which lyrics are kept (the longer part, or the first when equal). The report gains a section naming them.
- **Lyrics in text boxes (Step 22, the real migration run).** When a hymn slide has no body or content placeholder with text, as in the PPTs exported from Google Slides, its lyrics come from the other text shape with the most text, split into blocks as a body is. Plan Step 19 named the body placeholder only. Footer, date and slide-number placeholders count as text shapes here, and text inside a grouped shape is not read.
- **Not changed.** "&" and "and" still make two hymns.
