# Unit Test Instructions: u5-hymns-and-sharing

Unit U5 `u5-hymns-and-sharing` (kind `ui`). These instructions cover U5's tests only. They follow the Testing Contract in `code-generation-plan.md`: test-first for `HymnIds`, `HymnLyrics`, the hymn rules in `ServiceBuilder`, `ShareHymn` and `ReloadAllHymns` in `core`; test-after for `ServiceStore`, the port fakes, `HymnFileWriter`, `HymnStore`, `LibrarySync`, the `app` view models and views, and the migration tool (U5 NFR Requirements NFR13.1). Standard strategy: 5 to 8 tests per component.

## Test framework setup

| Part | Setup |
|---|---|
| Runner | JUnit Jupiter (as pinned in `gradle/libs.versions.toml`) on the JUnit Platform, through Gradle's `test` task in each module. Already in place from U2. The migration's tests run in the new `migrationTest` task of `app`, which Step 18 adds (cicd-pipeline.md, "How the migration joins the build") before the migration's first test |
| Assertions | AssertJ |
| HTTP | WireMock in-process in `library` (already a test dependency there), for `HymnStoreTest` (Step 11) and `LibrarySyncTest` (Step 12) |
| Fakes | The hand-written port fakes in `core`'s `testFixtures`: `FakeHymnStore` and `FakeLibrarySync`, changed in Step 6, and the rest as they are; no mocking library |
| Files | JUnit `@TempDir` for every cache folder, app-data folder, log folder, sample archive, SQLite file and migration output folder |
| PPTX and SQLite fixtures | Built in each migration test with Apache POI and the SQLite JDBC driver inside its `@TempDir`; no binary fixture is committed |
| Headless | `app` tests and `migrationTest` run with `java.awt.headless=true` and log into the build folder; no U5 test opens a window or writes the user's app-data folder |
| Unit filter | U5's tests are selected by their exact test classes with Gradle's `--tests` option (below), and the whole `migrationTest` task. There is no U5 test tag |
| Java | A Java 21 toolchain, provisioned by Gradle |

## Where Gradle runs

Gradle runs **only** in the scratch copy `/Users/david/Documents/AutoPPT-u3-scratch`, never in the project folder. The scratch copy is synced from the project **one operation at a time**: each sync is its own command, run on its own, and each Gradle command is its own command, run on its own after the sync. Sync again before every Gradle command:

```
rsync -ac --delete --exclude .git --exclude aidlc --exclude .kiro --exclude .vscode --exclude build --exclude .gradle --exclude '*/build' /Users/david/Documents/AutoPPT/ /Users/david/Documents/AutoPPT-u3-scratch/
```

Then, from `/Users/david/Documents/AutoPPT-u3-scratch`, run one Gradle command, always with `--no-daemon`. After a formatting failure, `./gradlew spotlessApply --no-daemon` in the scratch copy rewrites the files; copy each changed file back to the project, then sync again. After Step 18's `--write-locks` run, copy `app/gradle.lockfile` back to the project the same way. Run `./gradlew --stop` on its own afterwards.

## How to run THIS UNIT's tests

U5's test classes, by module (each exists from the step that writes it; a `--tests` filter that matches no class fails the run, so name only classes that exist at that point):

| Module | Test classes |
|---|---|
| `core` | `autoppt.core.hymns.HymnIdsTest` (Step 1); `autoppt.core.hymns.HymnLyricsTest`, `autoppt.core.service.LocalHymnEditTest` (Step 2); `autoppt.core.service.ServiceStoreTest` (Step 3; existing, extended); `autoppt.core.service.ServiceBuilderTest` (Steps 4 and 5; existing, extended); `autoppt.core.fakes.FakeHymnStoreTest` (Step 6); `autoppt.core.hymns.ShareHymnTest` (Steps 7 and 8); `autoppt.core.hymns.ReloadAllHymnsTest` (Step 9) |
| `library` | `autoppt.library.HymnFileWriterTest` (Step 10); `autoppt.library.HymnStoreTest` (Step 11); `autoppt.library.LibrarySyncTest` (Step 12; existing, extended) |
| `app` | `autoppt.app.main.MainWindowViewModelTest` (Steps 13, 14, 17; existing, extended); `autoppt.app.log.LoggingTest` (Step 14; existing, extended); `autoppt.app.dialogs.NewHymnViewModelTest`, `autoppt.app.dialogs.HymnDialogsTest` (Step 15); `autoppt.app.editor.HymnEditorTest` (Step 16, replacing `HymnPickerTest`); `autoppt.app.settings.SettingsViewModelTest` (Step 17; existing, extended); `autoppt.app.ui.WordingTest` (existing, unchanged) |
| `app` `migrationTest` | `autoppt.app.migration.*` (Steps 18 to 20), the whole task |

1. Step 1's test; run once before the first test-first cycle to confirm the command works (its first run is the expected failing run):

   ```
   ./gradlew :core:test --no-daemon --tests 'autoppt.core.hymns.HymnIdsTest'
   ```

2. U5's `core` tests, from Step 9 on (before then, name only the classes that exist; the first run of each test-first cycle is the expected failing run):

   ```
   ./gradlew :core:test --no-daemon --tests 'autoppt.core.hymns.*' --tests 'autoppt.core.service.LocalHymnEditTest' --tests 'autoppt.core.service.ServiceStoreTest' --tests 'autoppt.core.service.ServiceBuilderTest' --tests 'autoppt.core.fakes.FakeHymnStoreTest'
   ```

3. U5's `library` tests, from Step 12 on:

   ```
   ./gradlew :library:test --no-daemon --tests 'autoppt.library.HymnFileWriterTest' --tests 'autoppt.library.HymnStoreTest' --tests 'autoppt.library.LibrarySyncTest'
   ```

4. U5's `app` tests, from Step 17 on:

   ```
   ./gradlew :app:test --no-daemon --tests 'autoppt.app.main.MainWindowViewModelTest' --tests 'autoppt.app.log.LoggingTest' --tests 'autoppt.app.dialogs.NewHymnViewModelTest' --tests 'autoppt.app.dialogs.HymnDialogsTest' --tests 'autoppt.app.editor.HymnEditorTest' --tests 'autoppt.app.settings.SettingsViewModelTest' --tests 'autoppt.app.ui.WordingTest'
   ```

5. The migration's tests, from Step 18 on:

   ```
   ./gradlew :app:migrationTest --no-daemon
   ```

6. The coverage floor, as its own command with nothing after it (see Expected coverage targets):

   ```
   ./gradlew :core:test :core:jacocoTestCoverageVerification --no-daemon
   ```

7. The end-of-step check. Each plan step ends with the full build green, run as its own command (the recorded Construction Verification Command, the same command CI runs; from Step 18 it includes `migrationTest`):

   ```
   ./gradlew build --no-daemon
   ```

## Expected coverage targets

- `core`: at least 80% line coverage (team.md, NFR13.1, the `mvp` floor), which now includes `HymnIds`, `HymnLyrics`, `ShareHymn`, `ReloadAllHymns`, `LocalHymnEdit` and the `ServiceBuilder` and `ServiceStore` changes. The floor covers all of `core`, so **Build and Test checks it on the full suite** with command 6. A U5 run that fails only on this threshold, with every selected test passing, is recorded with U5's test results and is not a failed test. The threshold is never lowered to make a run pass. Every plan step still keeps the full `./gradlew build` (command 7), which includes this floor, green.
- `library`, `app`, the migration: no floor (team.md).

## Tests by component

| Module | Component | Tests | Order |
|---|---|---|---|
| `core` | `HymnIds` | about 8 | Test-first |
| `core` | `HymnLyrics`, `LocalHymnEdit` | about 8 | Test-first |
| `core` | `ServiceStore` (`hymnEdit`) | about 6 | Test-after |
| `core` | `ServiceBuilder` (the local edit, the badge, the buttons, the warning) | about 8 | Test-first |
| `core` | `ServiceBuilder` (new hymn, discard, Use my text, clearing, the share request and its result) | about 8 | Test-first |
| `core` | `FakeHymnStore` | about 4 | Test-after |
| `core` | `ShareHymn` (save, add, messages, the log line) | about 8 | Test-first |
| `core` | `ShareHymn` (delete) | about 5 | Test-first |
| `core` | `ReloadAllHymns` | about 5 | Test-first |
| `library` | `HymnFileWriter` | about 6 | Test-after |
| `library` | `HymnStore` | about 8 | Test-after, WireMock |
| `library` | `LibrarySync` (`recordWritten`, `recordDeleted`) | about 5 | Test-after, temporary cache folder |
| `app` | `MainWindowViewModel` (editing, New hymn, Discard, Use my text, the question) | about 8 | Test-after, fakes |
| `app` | `MainWindowViewModel` (Save, Add, Delete), `LoggingTest` | about 10 | Test-after, fakes |
| `app` | `NewHymnViewModel`, the hymn dialogs | about 8 | Test-after, headless |
| `app` | `HymnEditor` | about 8 | Test-after, headless |
| `app` | `SettingsViewModel` and `MainWindowViewModel` (Reload all hymns) | about 6 | Test-after, fakes |
| `app` migration | `MigrateHymnsMain` (stops, empty run) | about 4 | Test-after |
| `app` migration | `ArchiveReader`, `HymnSlides`, `HymnCollection` | about 10 | Test-after, POI fixtures |
| `app` migration | `TitleCase`, `LegacyDatabase`, `ProposedFiles`, `ReviewReport`, end to end | about 10 | Test-after, POI and SQLite fixtures |

Integration tests at the key boundaries: `ShareHymn` against the port fakes, `HymnStore` against recorded file-service requests, `LibrarySync`'s bookkeeping against a real temporary cache folder, the main window's view model against the fakes, and the migration end to end on a sample archive and database it builds itself.

## Mocking and stubbing guidance

- Use the port fakes and WireMock; never call the real shared library (NFR10.1, NFR13.2). A test run with the network blocked must pass.
- `HymnStoreTest` checks each request's method, path, SHA, message and Base64 content, and answers with the status the case needs (200 or 201, 404, 409, 422, 401, 403 with rate-limit headers, 500).
- Known secret values, lyrics, titles and names for the log tests are made up in the test (for example `test-secret-abc`, "Love Incarnate"); never read a real `secrets.json` or setup file.
- `MigrateHymnsMainTest` calls `run(...)` and checks the exit code it returns; no test calls `System.exit`. No test reads the real archive of past services or the real `HymnDatabase.db`.
- Never write a test that passes whatever the code does.

## Test data management

| Data | Where |
|---|---|
| Hymns for `core` and `app` tests | Built in each test with the `Hymn` and `HymnBlock` constructors and the fakes |
| Copies of the AutoPPTData configuration files | `core/src/test/resources/autopptdata/config/` (existing, read only by U5's tests); AutoPPTData itself is not edited |
| Cache, app-data, log and output folders | A JUnit `@TempDir` per test |
| Recorded file-service replies | Written in each `HymnStoreTest` case |
| Sample archive and legacy database | Built by each migration test in its `@TempDir` with POI and the SQLite JDBC driver |
