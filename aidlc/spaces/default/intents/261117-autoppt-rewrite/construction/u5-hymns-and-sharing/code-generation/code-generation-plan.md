# Code Generation Plan: u5-hymns-and-sharing

## Summary

- Builds: hymn editing in the service (the local edit, "Only on this computer", the newer-version badge, Use my text on the newer version), Save, Add, Delete and Discard for a hymn with first-save-wins (`ShareHymn`, `HymnStore`, `HymnFileWriter`), the library copy's bookkeeping after a save, Reload all hymns in Settings (`ReloadAllHymns`), the hymn editor, New hymn and the hymn dialogs, and the one-time hymn migration tool (`migrateHymns`) in a developer-only part of the build
- Touches: `core/src/main/java/autoppt/core/` (new `hymns/`; `service/` `RowSnapshot`, `ServiceBuilder`, `ServiceStore`, new `LocalHymnEdit`; `ports/` `HymnStorePort`, `LibrarySyncPort`; `model/` new `Written`), `core/src/testFixtures` (`FakeHymnStore`, `FakeLibrarySync`), `library/src/main/java/autoppt/library/` (new `HymnStore`, `HymnFileWriter`; `LibrarySync`), `app/src/main/java/autoppt/app/` (`AppModule`, `work/TaskKind`, `main/MainWindowViewModel`, `editor/` the hymn editor replacing `HymnPicker`, `dialogs/` new hymn dialogs, `settings/`), new `app/src/migration/` and `app/src/migrationTest/`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/gradle.lockfile`, both `messages.properties`, and their tests
- Tests: about 140 new or changed JUnit tests (5 to 8 per component): test-first for `HymnIds`, `HymnLyrics`, the `ServiceBuilder` hymn rules, `ShareHymn` and `ReloadAllHymns` in `core`; test-after for `ServiceStore`, `HymnFileWriter`, `HymnStore` (WireMock), `LibrarySync`, the `app` view models and views (headless, no window) and the migration tool (its own fixtures, in the `migrationTest` task)

## Scope and working rules

Unit U5 `u5-hymns-and-sharing` (kind `ui`). Application code goes to the workspace root, `/Users/david/Documents/AutoPPT`. The existing `.gitignore`, `AGENTS.md` and `README.md` are the developer's and are not changed. Nothing under `/Users/david/Documents/AutoPPTData` is edited, and U5 needs no AutoPPTData change (`infrastructure-design-questions.md`). No secret file is read. The archive of past services and `HymnDatabase.db` are read only by the developer's own migration run (Step 22), never by a test. Gradle runs only in the scratch copy `/Users/david/Documents/AutoPPT-u3-scratch` (`unit-test-instructions.md`).

**Each step stands on its own.** Every step below leaves the project compiling, formatted and green under the full `./gradlew build` (compile, Spotless, every module's tests, `migrationTest` once it exists, the 80% line floor on `core`, the lock and font checks), so the orchestrator can check, build and commit it before the next step starts. A step's tests are written in the same step as its code. New code that nothing calls yet is allowed; the switch from U4's read-only picker to the hymn editor is one step (Step 16), so the app keeps working at every step.

**Running the app between steps.** Until Step 16 the app looks and behaves as U4 left it; Reload all hymns appears in Settings at Step 17. From Step 11, `HymnStore` is bound in Guice but nothing calls it until Step 16. Save, Add and Delete write to the real shared library only when the developer runs the app and uses them; no test does.

Inputs: `unit-of-work.md` (U5), `functional-spec.md` (W1 to W9, SM1, SM2, R1 to R18, M1 to M8) and `frontend-components.md` (Functional Design), `performance-requirements.md`, `security-requirements.md` and `tech-stack-decisions.md` (NFR Requirements), `performance-design.md` (D1 to D8), `security-design.md` (S1 to S9) and `logical-components.md` (NFR Design), `infrastructure-specification.md`, `monitoring-design.md` and `cicd-pipeline.md` (Infrastructure Design), `contract-summary.md` (C1, C2, C6, C9, C11), `components.md`, `requirements.md` (FR7, FR8, FR14.5), `unit-of-work-story-map.md`, `stories.md`, and the Testing Contract below.

## Testing Contract

```json
{
  "version": 1,
  "methodology": "custom",
  "source": "team",
  "ordering": "Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: custom\n- **Methodology evidence**: the interview (Q3) chose test-first (TDD) for the paginator and other pure logic, and test-after for the rest, so no single methodology fits.\n- These test and style practices apply to the AutoPPT repository only. The AutoPPTData repository holds only hymn Markdown and YAML config, with no code.\n- \"core\" is the Gradle module named in the design document, section 9 (the modules are core, google, esv, library and app). It holds the pure layout and pagination logic.\n- **Ordering**: Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.\n- We enforce an 80% line-coverage floor on the `core` module only (layout, pagination and other pure logic), checked in the automated build before merge. There is no coverage floor on the Swing UI or on the Google, ESV and shared-library adapters.\n- Network clients (Google, GitHub, ESV) are tested against fakes. The real services are used only in the spikes and the manual check.\n- Before each release we manually check one real PPT built in Google Drive."
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "custom",
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
      "Custom ordering - Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.",
      "Implementation and tests - preserve that exact ordering; do not convert it to layer-local TDD.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:ecc79e9afa1d2c0e831efbc8c0355a85c55b36410d589d97d21b7a327b167aee",
  "contract_sha256": "sha256:743ada8f045164912af94d18137bf9edf047d04eb96b9f980cbbe33694817c73"
}
```

Applied here (U5 NFR Requirements NFR13.1): test-first (a failing test, then the code, then tidying while green) for U5's pure rules in `core`: `HymnIds`, `HymnLyrics`, the local-edit rules in `ServiceBuilder`, `ShareHymn` and `ReloadAllHymns` (Steps 1, 2, 4, 5, 7, 8 and 9). Implement then test for `ServiceStore` (Step 3), the port and fake changes (Step 6), `HymnFileWriter`, `HymnStore` and `LibrarySync` (Steps 10 to 12), everything in `app` (Steps 13 to 17) and the migration tool (Steps 18 to 20). The runner is already in place (JUnit Jupiter through Gradle in every module, U2); the first test-first run is the exact command in `unit-test-instructions.md`, and no runner bootstrap step is needed, except the new `migrationTest` task, which Step 18 sets up before the migration's first test. Standard strategy: 5 to 8 tests per component, unit tests plus integration tests at the key boundaries (`ShareHymn` against the port fakes, `HymnStore` against recorded file-service requests, `LibrarySync`'s bookkeeping against a real temporary cache folder, the main window's view model against the fakes, and the migration on a sample archive it builds itself). The 80% line floor on `core` stays as it is. No test opens a window (`cicd-pipeline.md`). The project's existing patterns are reused: records with checks in the compact constructor, Guice constructor injection, `BackgroundWork` tasks with results posted to the Swing thread, hand-written fakes in `testFixtures`, `setName(...)` on every interactive component, no registries, no listeners on `ServiceBuilder`, and no mocking library.

## Decisions

Low-level choices this plan makes within the approved design (the orchestrator decides these under the developer's delegation; none changes what the operator sees):

- **Packages.** The hymn use cases go in a new `autoppt.core.hymns` package: `HymnIds`, `HymnLyrics`, `HymnShareRequest`, `ShareOutcome`, `ShareHymn`, `ReloadAllHymns`. `LocalHymnEdit` goes in `autoppt.core.service` beside U4's `HymnCopy`, because it is row data. `Written` goes in `autoppt.core.model`, because it crosses two ports. The migration goes in `autoppt.app.migration` in the new `migration` source set.
- **One block splitter in `core`.** `HymnLyrics` splits typed lyrics into blocks the way U2's `HymnFile` reads a hymn file (one or more blank or white-space-only lines end a block; other lines kept as written) and joins blocks back with one blank line. U2's `HymnFile` is left as it is (it stays package-private in `library`).
- **`ServiceBuilder` owns the row rules, the view model owns the work.** Every rule about a hymn row (changes, the badge, which buttons are on, the request a save sends, what a result does to the row) is a `ServiceBuilder` method, so it is tested first in `core` and counts toward the floor. `MainWindowViewModel` only starts the tasks and shows their state (performance-design D2 to D4).
- **`HymnShareRequest` is built by `ServiceBuilder.shareRequest(RowId, ShareKind, String userName)`** on the Swing thread, and `ShareOutcome` is applied by `ServiceBuilder.applyShare(HymnShareRequest, ShareOutcome)`, which checks that the row is still there with the same hymn (D4) and returns whether it was touched.
- **The migration reuses `core`.** `HymnIds` (R7, for M7's ids) and `HymnLyrics` (blocks) come from `main`'s output, which the `migration` source set compiles against (cicd-pipeline.md). Its hymn files are written with `library`'s `HymnFileWriter`, so the app and the migration write the same bytes.
- **PPTX test fixtures are built with POI in the test**, and the SQLite fixture with the JDBC driver in the test, each in a JUnit `@TempDir`; no binary fixture is committed (infrastructure-design "Decided without asking").

## Steps

### Step 1: `HymnIds`, the new hymn id, test-first (R7; FR7.6; S3; US7.4; AC7.4.2, AC7.4.3)

- [x] Tests first in new `autoppt.core.hymns.HymnIdsTest`: `HymnIds.make(String title, Set<String> takenIds, RandomGenerator random)`: accents removed (NFD, then combining marks dropped), lower case, every run of characters other than ASCII letters and digits turned into one hyphen, hyphens trimmed from both ends (`Love Incarnate` → `love-incarnate`); an id that matches one in `takenIds` ignoring case gets `-2`, `-3` and on until free (AC7.4.2); nothing left gives `hymn-` and six random lower-case letters and digits (a Chinese title; AC7.4.3), retried while taken; a title that differs only by case counts as a clash. `HymnIds.isValid(String)`: true only for `[a-z0-9]+(-[a-z0-9]+)*` (S3).
- [x] Then the code. About 8 tests.

### Step 2: `HymnLyrics` and `LocalHymnEdit`, test-first (R1, R2; FR7.1, FR7.6; functional-spec "Data the Unit keeps"; US7.1, US7.4; AC7.1.2, AC7.4.1)

- [x] Tests first in new `autoppt.core.hymns.HymnLyricsTest`: `HymnLyrics.blocks(String typed)` → `List<HymnBlock>` (one or more empty or white-space-only lines end a block; leading and trailing blank lines dropped; every other line kept as written, CRLF read as LF); `HymnLyrics.text(List<HymnBlock>)` → the blocks with one blank line between them; `HymnLyrics.sameBlocks(String typed, List<HymnBlock>)`; `HymnLyrics.showsSomething(String typed)` (false for empty or white space only; R5).
- [x] Tests first in new `autoppt.core.service.LocalHymnEditTest`: new record `autoppt.core.service.LocalHymnEdit(String lyrics, Optional<String> basedOnSha, Optional<String> title)`: `lyrics` the lyrics box text as typed, `basedOnSha` the version the edit was made from (absent for a new hymn), `title` only for a new hymn (functional-spec "Data the Unit keeps"); the compact constructor requires a `title` exactly when `basedOnSha` is absent. `isNewHymn()`.
- [x] Then the code. About 8 tests.

### Step 3: The row's `hymnEdit`, kept in `service.json`, test-after (R1; C9; S6; NFR11.3, NFR12.2; US7.1, US7.6; AC7.6.2)

- [x] `RowSnapshot` gains `Optional<LocalHymnEdit> hymnEdit` (functional-spec "Data the Unit keeps", the row's local edit) and `withHymnEdit(Optional<LocalHymnEdit>)`; `RowSnapshot.empty` and every existing `with...` method keep it as it is, and `withHymn` keeps it too.
- [x] `ServiceStore` reads and writes the `hymnEdit` settings key as an object `{ "lyrics": text, "basedOnSha": text (left out for a new hymn), "title": text (only for a new hymn) }`; `hymnEdit` joins `SETTINGS_KEYS`; a `hymnEdit` that is not an object, or whose `lyrics` is not text, or that has neither `basedOnSha` nor `title`, is dropped and logged by the row's index and the key, like the other dropped keys (review-03 rule); unknown keys inside it are not kept (it is the app's own data).
- [x] Tests after in `ServiceStoreTest`: a round trip of an edit of a shared hymn and of a new hymn, each malformed case dropped, a row with no `hymnEdit` unchanged, and a `service.json` written by U4 (no `hymnEdit`) read as before. About 6 tests.

### Step 4: `ServiceBuilder`: the local edit, the badge and what a row hands the run, test-first (W1, W7, R1 to R5, R9's order, R12; D4; SM1; US7.1, US7.6; AC7.1.2, AC7.6.2)

- [x] Tests first in `ServiceBuilderTest`: `editLyrics(RowId, String typed)`: the first change makes an edit based on the copy's version (`basedOnSha` is the shared hymn's `sha` in the library as last read); while the edit's blocks differ from the copy's, the row `hasChanges`; typing back to the same blocks drops the edit (the row follows the shared version again, or shows its own copy when the hymn is gone; R1); an edit of a new hymn is never dropped by typing. `matchHymns` no longer refreshes the copy of a row with an edit; it keeps the edit's version (R1, W7).
- [x] Tests first: `HymnRowState state(RowId)` with `hasChanges`, `isNewHymn`, `gone`, `newerVersion` (`Optional<Hymn>`: the library's version when the row has changes and that version's `sha` is not the edit's `basedOnSha`; none for a gone hymn or a row with no changes; R12), and the buttons of R3: `canSave` (changes or a new hymn, the hymn in the library or new, lyrics that show something, no action running), `canDiscard` (changes or a new hymn), `canDelete` (the hymn in the library, no badge, not a new hymn). The "no action running" part is a parameter, kept by the view model (D3).
- [x] Tests first: `hymnOf(row)` (what a row hands the run, R4) applies the edit: the title is the shared one, the copy's, or a new hymn's typed title; the blocks are the typed lyrics' blocks. The row's warning: "⚠ Type the lyrics." straight after "Choose a hymn" in R9's order when the lyrics show nothing (R5), as a new `core` message key; the slide list's summary of a new hymn is its typed title.
- [x] Then the code. About 8 tests.

### Step 5: `ServiceBuilder`: new hymn, discard, Use my text, clearing, the share request and its result, test-first (W3, W4, W7 step 3, W8 step 5, R6 to R9, R13, R15; D2, D4; SM1; US7.2 to US7.5, US14.3; AC7.2.3 to AC7.2.5, AC7.3.2, AC7.4.1, AC7.4.4, AC7.5.2, AC14.3.3)

- [x] Tests first in `ServiceBuilderTest`: `addNewHymn(RowId, String title, String lyrics)`: the row's hymn id and copy cleared, an edit with the title and lyrics and no `basedOnSha` (W4 step 3). `discardHymnEdit(RowId)`: the edit dropped; a new hymn's row has no hymn (R9, Q1 A). `useMyTextOnNewer(RowId)`: the edit's `basedOnSha` and the row's copy become the newer version; the edit dropped when its blocks equal the newer version's (W7 step 3). `clearHymnEdits()`: every row's edit dropped, a new hymn's row left with no hymn (R15). `unsavedHymnTitle(RowId)`: the title for W6's question when the row has changes or a new hymn, else empty (R13).
- [x] Tests first: new record `autoppt.core.hymns.HymnShareRequest(RowId row, ShareKind kind, Hymn hymn, Optional<String> versionSha, String userName)` and enum `ShareKind { SAVE, ADD, DELETE }` (performance-design D2). `shareRequest(RowId, ShareKind, String userName)` builds it: for SAVE, the shared version the edit is based on with the edit's blocks in place of its own, so `language`, `aliases` and unknown front-matter keys are kept, and `versionSha` the edit's `basedOnSha`; for ADD, the typed title and blocks, `language` `en`, no aliases, and no `versionSha` (the id is made later, in the task); for DELETE, the hymn on screen and `versionSha` the edit's `basedOnSha` or, with no edit, the shown version's `sha` (R8).
- [x] Tests first: new sealed interface `autoppt.core.hymns.ShareOutcome` with `Saved(String sha)`, `Added(String hymnId, String sha)`, `Deleted`, `Refused`, `Failed(PortFailure.Kind kind)`. `applyShare(HymnShareRequest, ShareOutcome)` → `boolean touched`: when the row is still there with the same hymn (same id, or for ADD the same new-hymn edit), Saved drops the edit, Added sets the row's hymn id and drops the edit, Deleted leaves the row as it is (it becomes gone at the next `matchHymns`), Refused and Failed keep the edit; otherwise it touches nothing (D4).
- [x] Then the code. About 8 tests.

### Step 6: The ports return what was written; the fakes follow, test-after (D4, S4, S6; C1 ownership rules; NFR3.3; US7.2, US7.4, US7.5)

- [x] New record `autoppt.core.model.Written(String path, byte[] content, String sha)` (performance-design D4: the exact bytes sent and the SHA the shared library returned; a defensive copy of `content`).
- [x] `HymnStorePort.save` and `create` return `Written` instead of `String` (D4); `delete` is unchanged. `LibrarySyncPort` gains `recordWritten(Written written)` and `recordDeleted(String path)`. The javadoc of `LibrarySyncPort.firstDownload` says each request has a 5-minute limit, as `FileService.LIMIT` is (it said 60 s; NFR Design review-01 side note).
- [x] `FakeHymnStore` returns a `Written` with the path `hymns/<id>.md`, bytes of the hymn's id and blocks, and its next SHA, and keeps its `Conflict` rules; it records each call (kind, hymn id, the SHA sent, the user name). `FakeLibrarySync` implements `recordWritten` (adds or replaces the hymn in `cachedHymns()`, read from a `Hymn` the test gives with `onWritten(...)`, or by id and SHA) and `recordDeleted`, keeps the calls, and its `firstDownload` can be scripted to fail. `LibrarySync` gets the two methods as `UnsupportedOperationException` placeholders until Step 12, marked `TODO(Step 12)`; nothing calls them before then.
- [x] Tests after: new `autoppt.core.fakes.FakeHymnStoreTest` (a stale save and a taken id are `Conflict`, a save returns the new SHA) and the existing tests that call the fakes still green. About 4 tests.

### Step 7: `ShareHymn`: save and add, test-first (W2, W4 steps 4 to 6, R6, R7, R10; D2, D4, D6, D7; S1, S9; NFR3.1, NFR9.2, NFR11.2; US7.2, US7.4; AC7.2.2 to AC7.2.6, AC7.4.2 to AC7.4.4)

- [x] Tests first in new `autoppt.core.hymns.ShareHymnTest` with `FakeHymnStore` and `FakeLibrarySync`: `ShareHymn.run(HymnShareRequest)` → `ShareOutcome`. SAVE calls `HymnStorePort.save(hymn, versionSha, userName)` with the request's SHA, never the library's current one (AC7.2.4), passes the `Written` to `recordWritten`, and returns `Saved(sha)`; a save based on the version just saved works (AC7.2.5). ADD makes the id with `HymnIds.make` from `cachedHymns()` at that moment, calls `create`, records, and returns `Added(id, sha)`; after a refused add and a refresh that brings the taken id, the next add gets `-2` (AC7.4.4). `Conflict` returns `Refused` and records nothing; every other `PortFailure` returns `Failed(kind)`; nothing is retried.
- [x] Tests first: `ShareHymn.message(ShareKind, String title, String name)`, a static method built from fixed patterns: "Update hymn: <title> (by <name>)", "Add hymn: <title> (by <name>)" and "Delete hymn: <title> (by <name>)" (FR7.3; S9). The port takes only the name, so `HymnStore` (Step 11) calls this method to make the message it sends.
- [x] Tests first: one INFO line per action: `action=save|add hymn=<id> result=saved|refused|<kind> seconds=<n>`, timed with U2's `MonotonicClock`; a test with known lyrics, title and name finds none of them in the line (D7, NFR9.2).
- [x] Then the code. About 8 tests.

### Step 8: `ShareHymn`: delete, test-first (W5, R8, R10; D4, D7; S4; NFR11.2; US7.5; AC7.5.2, AC7.5.3)

- [x] Tests first in `ShareHymnTest`: DELETE calls `HymnStorePort.delete(hymnId, versionSha, userName)` with the request's SHA (the edit's base or the version shown), then `recordDeleted("hymns/<id>.md")`, and returns `Deleted`; `Conflict` returns `Refused` and records nothing; another failure returns `Failed(kind)`; the INFO line with `action=delete`.
- [x] Then the code. About 5 tests.

### Step 9: `ReloadAllHymns`, test-first (W8, R15; D5, D7; NFR3.2; US14.3; AC14.3.3 to AC14.3.6)

- [x] Tests first in new `autoppt.core.hymns.ReloadAllHymnsTest` with `FakeLibrarySync`: `ReloadAllHymns.run(ProgressListener)` → `Reloaded` or `Failed(kind)`: it calls `LibrarySyncPort.firstDownload` with the listener, passes its progress on, never calls `HymnStorePort`, and returns `Failed` for any `PortFailure` (a lost connection included); the INFO line `action=reload result=... seconds=...`. It clears no edit itself: the caller clears them after `Reloaded` (D5).
- [x] Then the code. About 5 tests.

### Step 10: `HymnFileWriter`, test-after (S5; C6; FR7.9; NFR12.1; US7.2; AC7.2.6)

- [x] New `autoppt.library.HymnFileWriter`, beside U2's `HymnFile`: `byte[] write(Hymn hymn, LocalDate updated, String updatedBy)`: front matter from an ordered Jackson YAML tree with `schemaVersion: 1`, `id`, `title`, `language`, `aliases` (left out when empty), `updated`, `updatedBy`, then every key of `extraFrontMatter` in its order; then `---` and the blocks, one blank line between them, each line as written; UTF-8 with no byte-order mark, `\n` only, exactly one newline at the end. `byte[] writeProposed(Hymn hymn)` for the migration: the same with no `updated` and no `updatedBy` (M7).
- [x] Tests after in new `autoppt.library.HymnFileWriterTest`: the raw bytes (no BOM, no CR, the key order with an unknown key after the known ones, one final newline), a round trip through `HymnFile.parse` with the unknown key unchanged and `schemaVersion: 1`, empty aliases left out, a value with a colon or a quote kept, `writeProposed` without the update fields. About 6 tests.

### Step 11: `HymnStore`, test-after (D6; S2 to S5; C2, C11; NFR3.1, NFR9.1, NFR10.1, NFR11.1, NFR11.2; US7.2, US7.4, US7.5; AC7.2.2, AC7.2.3, AC7.4.4, AC7.5.2, AC7.5.3)

- [x] New `autoppt.library.HymnStore implements HymnStorePort`, with U2's `SecretStore`, `LibraryEndpoints`, `FileService` and `Clock`: `save` and `create` send one `PUT` to `repos/<owner>/<repo>/contents/hymns/<id>.md` with the Base64 content from `HymnFileWriter` (today's local date, the name), the message from `ShareHymn.message`, the branch `main`, and for `save` the SHA; `delete` sends one `DELETE` with the SHA and the message. Each request: connect 10 s, request 30 s, no retry; the token only in the `Authorization` header (S2). Before any request, `HymnIds.isValid` refuses another id as `Unexpected` with code `HYMN_ID_INVALID` (S3). Status mapping (S4): 409 on a save or delete and 422 on a create → `Conflict`; 404 on a delete → success (already gone); 404 on a save → `Conflict`; 403 or 429 with the rate-limit headers → `RateLimited`, as `LibrarySync` does; any other 401 or 403 → `KeyRejected`; 5xx → `ServerBusy`; a timeout → `TimedOut`; a network failure → `ConnectionLost`; anything else → `Unexpected`. The `Written` holds the exact bytes sent and the returned blob SHA. Failures are logged with the kind and code only.
- [x] `AppModule` binds `HymnStorePort` to `HymnStore`, and `ShareHymn` and `ReloadAllHymns` as plain injected classes. Nothing calls them yet.
- [x] Tests after in new `autoppt.library.HymnStoreTest`, against WireMock: one success each for save, add and delete (checking the path, the method, the SHA sent, the message, the Base64 content and the header), a stale save (409) and a taken id (422) as `Conflict`, a delete answered 404 as success, `KeyRejected` (401), a rate-limited 403, one server failure (500), and an invalid id that sends nothing; a test with a known token finds it in no log line (NFR9.1). About 8 tests.

### Step 12: `LibrarySync`: the copy learns a save or a delete, test-after (D4; S6; NFR3.3, NFR11.3; US7.2, US7.5, US7.6; AC7.2.5, AC7.5.2)

- [x] `LibrarySync.recordWritten(Written)` and `recordDeleted(String path)` replace Step 6's placeholders: under `LibrarySync`'s existing lock, the hymn file's exact bytes are written into the cache with `PrivateFiles.writeAtomically` (or the file deleted), then the marker with the path's new SHA in its per-file index (or the path removed), also atomically; the new marker is kept as checked (`markerChecked`), and the in-memory hymn list is cleared, so the next `cachedHymns()` reads the new version. No request is sent. A path that is not `hymns/<id>.md` is refused. A failure is logged with the path and kind (monitoring-design) and leaves U2's start-up repair to fix an incomplete copy.
- [x] Tests after in `LibrarySyncTest`, against a temporary cache folder: after `recordWritten`, `cachedHymns()` holds the new version and `cacheComplete()` is true; after `recordDeleted`, the hymn is gone and the cache is still complete; in both, no request reached WireMock; a write whose bytes do not match the SHA given makes the cache count as not complete (the start-up repair case). About 5 tests.

### Step 13: The main window's view model: editing, New hymn, Discard, Use my text, the choose-over-changes question, test-after (W1, W3, W4 steps 1 to 3, W6, W7, R1 to R3, R12 to R14; D2, D3; NFR2.1; US7.1, US7.3, US7.4, US7.6; AC7.1.2, AC7.3.1, AC7.3.2, AC7.4.1, AC7.6.2)

- [ ] `MainWindowViewModel` gains, each calling `ServiceBuilder` and then refreshing as today (U4 D5): `editHymnLyrics(RowId, String)` (a run of typing is one undo step, R14), `chooseHymn` that first reports the row's unsaved title when `unsavedHymnTitle` is not empty, so the view asks W6's question, and `chooseHymnConfirmed` (an undo step), `askNewHymn` (the same check before the New hymn dialog), `addNewHymn(title, lyrics)` (an undo step), `discardHymnEdit` (clears the undo history, R14), `useMyTextOnNewer` (an undo step). `EditorView` gains the row's `HymnRowState` and the action line's text.
- [ ] Tests after in `MainWindowViewModelTest` with `CallingThreadBackgroundWork`, `TestUiThread` and the fakes: an edit marks the row and is saved with the service; typing back removes the mark; choosing another hymn over changes asks first and Cancel keeps the row; undo after a confirmed pick brings the edit back; Add hymn shows the new hymn with the mark; Discard on a new hymn leaves "Choose a hymn" and an empty undo history; Use my text removes the badge and turns Delete on. About 8 tests.

### Step 14: The main window's view model: Save, Add and Delete for everyone, test-after (W2, W4 steps 4 to 6, W5, W7 step 6, R6 to R11, R14, R16; D1 to D4, D7; S1; NFR2.1, NFR2.2, NFR9.2; US7.2, US7.4, US7.5; AC7.2.1 to AC7.2.5, AC7.4.4, AC7.5.1 to AC7.5.3)

- [ ] `TaskKind` gains `HYMN_SHARE` and `HYMN_RELOAD` (D1).
- [ ] `MainWindowViewModel.shareHymn(RowId, ShareKind)` (called after the view's confirmation): builds the request with `shareRequest` and the saved name, marks "a hymn action runs" (D3: Save and Delete off in every row, the row's box and buttons off, the action line "Saving for everyone…" or "Deleting for everyone…"), runs `ShareHymn` on `HYMN_SHARE`, and on the Swing thread calls `applyShare`, then `matchHymns(cachedHymns())`, then sets the action line ("✔ Saved for everyone." or "✔ Deleted for everyone." when the row was touched by a success; empty otherwise) and, for `Refused` or `Failed`, the problem to show (R10's text, title and buttons). A success clears the undo history (R14). The action line empties when the operator types, chooses another hymn or selects another row. `checkForUpdatesFromProblem()` runs U4's Check for updates on `CHECK_FOR_UPDATES` with the action line "Checking for updates…", then empties it or shows that check's failure line (W7 step 6).
- [ ] Tests after in `MainWindowViewModelTest`: a save that works (the mark goes, the line, the copy is the new version, other rows of the hymn follow or show the badge), a stale save refused (the edit kept, the save message's text), an add that works and one refused for a taken id then saved after Check for updates with `-2`, a delete that works (every row keeps its lyrics with the gone note), a refused delete, `KeyRejected` and `ConnectionLost` texts, Save and Delete off in another row while one runs, a late result for a removed row touching no row (D4), and Check for updates from the problem dialog. A `LoggingTest` case runs a save, an add and a delete with known lyrics, a two-word title with capitals and a name, and finds none of them in the log; the hymn id is allowed (NFR9.2). About 10 tests.

### Step 15: The hymn dialogs (Swing views), test-after (M3e, M7; frontend-components NewHymnDialog, HymnConfirmDialog, HymnProblemDialog; W2 to W6, R10, R13, R18; S8; NFR8.1; US7.2 to US7.5, US18.4; AC7.2.1, AC7.3.1, AC7.4.1, AC7.5.1, AC18.4.1)

- [ ] New `NewHymnDialog` (520 by 420; Title stopping at the hymn slide type's `titleMaxLength`, trimmed; Lyrics with its hint; Add hymn off until both show something, then the default; Escape and Cancel change nothing; Tab moves the focus) with a small `NewHymnViewModel` for the Add button's rule; `HymnConfirmDialog` with the six texts of frontend-components (Cancel the default and focused; Escape cancels); `HymnProblemDialog` ("Hymn not saved" or "Hymn not deleted", R10's texts, Check for updates and Close or OK). Each sets its default button with `JRootPane.setDefaultButton` and Escape with `OrderedFocus.onEscape`, and gives the focus back to the control that opened it (R18). Every new line in `app` `messages.properties`; U2's `WordingTest` covers them. Nothing opens them yet.
- [ ] Tests after: new `NewHymnViewModelTest` (Add off with an empty or white-space title or lyrics, on with both, the title cut at the limit) and `HymnDialogsTest`, built headless (each dialog's default button, its texts for each case, Escape's action). About 8 tests.

### Step 16: The hymn editor replaces the read-only picker (Swing view), test-after (M3e; frontend-components HymnEditor; W1, W3 to W7, R2, R3, R11, R12, R18; S8; NFR8.1; US7.1 to US7.6, US18.4; AC7.1.2, AC7.6.2, AC18.4.1)

- [ ] New `autoppt.app.editor.HymnEditor` replaces `HymnPicker` (and its test): U4's drop-down with "New hymn…" as its last entry whatever is typed in the search; the "Lyrics" label with "● Only on this computer" (a painted dot, read as "Only on this computer") and "⚠ A newer shared version is available"; an editable lyrics box (word-wrapped, vertical scroll only, Tab moves the focus, off while an action runs) with the hint "Leave a blank line between parts."; the newer-version panel ("Newer shared version (read only)", a read-only selectable text area, "Use my text on the newer version", and "To delete this hymn, first choose Use my text on the newer version or Discard my changes."); the buttons Discard my changes, Save for everyone and Delete for everyone, on and off from `HymnRowState`; the action line with U4's green tick. Component names as frontend-components lists them.
- [ ] The buttons and the drop-down open Step 15's dialogs, and a confirmed choice calls the view model (Steps 13, 14).
- [ ] Tests after in new `autoppt.app.editor.HymnEditorTest`, built headless without a window as `HymnPickerTest` was: the components for each state of frontend-components (no hymn, shared, edited, edited with a newer version, new hymn, gone, gone and edited, lyrics that show nothing, an action running), "New hymn…" always last, the Tab key moving the focus. About 8 tests.

### Step 17: Reload all hymns in Settings, test-after (W8, R15, R16; D1, D5, D7; M6, M7; NFR2.2, NFR3.2; US14.3; AC14.3.1 to AC14.3.6)

- [ ] `SettingsViewModel` gains Reload all hymns: off while Check for updates runs and while a hymn action runs, and Check for updates off while a reload runs; after the confirmation, `ReloadAllHymns` on `HYMN_RELOAD` with progress; on `Reloaded`, the main window's view model calls `clearHymnEdits()`, clears the undo history and does what a Check for updates that works does (U4 W8 steps 4 and 6), and the result line says "✔ Every hymn was reloaded."; on `Failed`, nothing changes and the failure message shows. The result line starts empty each time Settings opens.
- [ ] `SettingsDialog` gains the row of frontend-components (button `settings.reloadHymns`, result line `settings.reloadResult`, the hint) after Sign out of Google; new `ReloadProgressDialog` (blocking; Close off and Escape doing nothing until the download ends) and `ReloadFailedDialog` (OK the default; Escape closes); the confirmation through `HymnConfirmDialog`.
- [ ] Tests after in `SettingsViewModelTest` and `MainWindowViewModelTest`: a reload that works clears every edit (a new hymn's row warns "Choose a hymn") and shows the line; a failed reload changes nothing (edits and hymns as they were); the button off while Check for updates runs and the other way round; Cancel changes nothing. About 6 tests.

### Step 18: The migration's place in the build, test-after (cicd-pipeline "How the migration joins the build"; tech-stack-decisions; W9 steps 1 and 2; S7; NFR11.5, NFR15.1, NFR16.1; US8.1; AC8.1.6)

- [ ] `gradle/libs.versions.toml` gains `poi-ooxml` (Apache POI) and `sqlite-jdbc` (`org.xerial`), current releases that support Java 21. `app/build.gradle.kts` adds the `migration` source set (compiling against `main`'s output and runtime classpath, with POI and the SQLite driver in `migrationImplementation`), the `migrationTest` source set (with the `migration` output and the test libraries), a `migrationTest` `Test` task on JUnit Platform with the same headless and log-folder settings as `test`, which `check` depends on, and the `migrateHymns` `JavaExec` task (`classpath = sourceSets["migration"].runtimeClasspath`, `-Parchive`, `-Pdatabase`, `-Pout`). `app/gradle.lockfile` is written once with `--write-locks`, so only the `migration*` configurations gain entries.
- [ ] New `autoppt.app.migration.MigrateHymnsMain` with `int run(Path archive, Path database, Path out, PrintStream console)`: stops before reading anything, with one plain line, when the archive or the database is missing or the output folder holds anything (W9 step 2); creates the output folder when missing; no Guice network modules, no access to `secrets.json` (S7). The reading comes in Steps 19 and 20; until then a run reads no PPT and writes an empty `report.md`.
- [ ] Tests after in new `autoppt.app.migration.MigrateHymnsMainTest` (in `migrationTest`): each stop case writes nothing; a run on an empty archive writes only `report.md` into the output folder. A check that `:app:runtimeClasspath`'s dependency list holds no POI or SQLite library, read with `./gradlew :app:dependencies --configuration runtimeClasspath` and recorded in the code summary (NFR15.1, NFR16.1). About 4 tests.

### Step 19: The migration reads the archive, test-after (W9 steps 3 and 4, M1 to M4; FR8.1 to FR8.4, Q2 A; NFR3.4; US8.1; AC8.1.1 to AC8.1.4)

- [ ] `autoppt.app.migration.ArchiveReader`: the Sunday folders (named `year.month.day`, which gives the date; every other entry skipped and not listed), in date order; in each, every `.pptx` except those whose name, in any case and with any extra words, holds "Stream", "Streaming", "Projected", "Projection", "projector" or "Announcements", and the `~$` lock files; one PPT open at a time with POI, closed after reading (NFR3.4); a PPT or slide it cannot read noted for the report and skipped; a folder with no PPT to read noted for the report; one console line per folder (`2024.7.7: 2 PPTs read, 4 hymns`) and a totals line.
- [ ] `autoppt.app.migration.HymnSlides`: a slide's title from its title placeholder and its text from its body placeholder; a hymn slide by a title ending in "(n/N)" (spaces allowed); consecutive hymn slides with the same title, ignoring the counter, case, spaces and punctuation, as one hymn (M1); a bare title only when the same title appears with a counter elsewhere in the archive, which takes a first pass collecting the counted titles (M2); blocks split on empty paragraphs, in slide and paragraph order, a repeated block written again, lines kept as written with only end spaces removed (M3, with `HymnLyrics`). `autoppt.app.migration.HymnCollection`: the same hymn across PPTs by the M1 title comparison; the newest folder's lyrics win, and within one folder the PPT changed last by its last-modified time; the dates whose blocks differ kept for the report (M4).
- [ ] Tests after in `migrationTest` (new `ArchiveReaderTest`, `HymnSlidesTest`, `HymnCollectionTest`), with PPTX files built by POI in a `@TempDir`: one folder with Regular, Stream and Projected files, one with `Worship-<date>.pptx` and an Announcements file, one with only Stream and Projected files (listed), a lock file ignored, an unreadable PPT listed while the rest go on, hymns in different positions before and after the mid-2024 change, a wrong counter "(1/1)" on five slides giving one hymn, two hymns on adjacent slides, a slide with two blocks, a chorus written out each time, a bare-title hymn found and one not found, the newer of two PPTs winning, and two PPTs in one folder. About 10 tests.

### Step 20: The migration's titles, database fallback, files and report, test-after (M5 to M8; FR8.5, FR8.6, Q4 B; S7; US8.1; AC8.1.5, AC8.1.6, AC8.1.7)

- [ ] `autoppt.app.migration.TitleCase` (M5): the counter removed, each word starting with a capital and the rest lower case, the small words a, an, and, as, at, but, by, for, from, in, into, nor, of, on, or, the, to and with lower case unless first, a word with no Latin letters kept as written; the variants seen kept, and those still different after title case become `aliases`.
- [ ] `autoppt.app.migration.LegacyDatabase` (M6): opens `HymnDatabase.db` read only (`mode=ro`), reads each hymn's title and lyrics from the tables it finds (their names read from the file itself in this step), splits blocks on blank lines, and gives only the hymns whose title, compared as in M1, no PPT hymn has.
- [ ] `autoppt.app.migration.ProposedFiles` (M7): one `hymns/<id>.md` per hymn with `HymnIds.make` (clashes among the proposed hymns given `-2`, `-3`), `language: zh-Hant` when the lyrics hold Chinese characters and `en` otherwise, written with `HymnFileWriter.writeProposed`. `autoppt.app.migration.ReviewReport` (M8): `report.md` with its sections (every hymn with its id, title and source date or "database"; merged title variants; possible duplicates by first line; blocks that differ between PPTs; PPTs and slides it could not read; folders with no PPT to read), each "None." when empty. `MigrateHymnsMain` puts Steps 19 and 20 together.
- [ ] Tests after in `migrationTest` (new `TitleCaseTest`, `LegacyDatabaseTest` with a tiny SQLite file made in the test, `ProposedFilesTest`, `ReviewReportTest`, and an end-to-end `MigrateHymnsMainTest` case on the sample archive and database): title case and small words, a hymn in both sources taken from the PPT and one only in the database taken from it, a Chinese hymn's language, two hymns with the same id, each report section, every proposed file starting with `schemaVersion: 1`, its id, title and language and naming the file it is in (`HymnFileWriter`'s bytes are checked against U2's reader in Step 10), nothing written outside the output folder, and the database file unchanged. About 10 tests.

### Step 21: Code summary and traceability

- [ ] Write `code-summary.md` (what was built, by module; how to run U5's tests and the migration; the runtime dependency list from Step 18; tests not executed in this stage, with the reason) and `traceability.json`; write `source-manifest.json` listing every source path this Unit created, changed or deleted (including `HymnPicker.java` and `HymnPickerTest.java`, removed in Step 16, and `app/gradle.lockfile`).
- [ ] Check that no new or changed file has a line that is only a backslash followed by the digit one.

### Step 22: The walk-through, the migration run and the U5 demo (the developer runs these himself; NFR8.1, NFR8.2, NFR13.3; team.md Testing Posture)

- [ ] Walk-through: edit a hymn and see "● Only on this computer"; type it back; close and reopen the app with the edit kept; Save for everyone, then save again from the same row; Discard; New hymn… and Save for everyone; a second client saving first and the "Hymn not saved" dialog, then Check for updates, Use my text on the newer version and save; Delete for everyone and the gone note on another row; Reload all hymns (and once with the connection cut, to see nothing change); every new screen by keyboard alone; the contrast of the new lines in both themes, by hand.
- [ ] Migration: download the archive ("Always Keep on This Device"), run `./gradlew :app:migrateHymns -Parchive=<archive> -Pdatabase=<HymnDatabase.db> -Pout=<empty folder>` once, review `report.md` and the proposed files, edit or delete as needed, and commit them to AutoPPTData by hand (FR8.6). This run is the one before operators first use the new app (NFR Requirements Q2).
- [ ] Demo: Make slides for a service with an edited hymn and a migrated hymn; check the PPT in Google Drive by hand as the release check does (NFR13.3).

## Story-to-step traceability

| Story | Steps |
|---|---|
| US7.1 | 2, 3, 4, 13, 16 |
| US7.2 | 5, 6, 7, 10, 11, 12, 14, 15, 16 |
| US7.3 | 5, 13, 15, 16 |
| US7.4 | 1, 2, 5, 7, 11, 13, 14, 15, 16 |
| US7.5 | 5, 8, 11, 12, 14, 15, 16 |
| US7.6 | 3, 4, 5, 12, 13, 16 |
| US8.1 | 18, 19, 20, 22 |
| US14.3 | 5, 9, 17 |
| US15.4, US18.10 | 7, 15, 16, 17 |
| US18.4 | 15, 16, 17, 22 |
