# Code Generation Plan: u2-first-slice

## Summary

- Builds: the Gradle build with five modules and CI, and the walking skeleton end to end: start-up, setup-file wizard with Google sign-in, library download, and one Bible passage row written into a real PPT from the template
- Touches: four added lines in `.gitignore`, `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/`, `core/`, `google/`, `esv/`, `library/`, `app/`, `.github/`, `docs/google-setup.md` in the AutoPPT repository, and six new files under `config/` in `/Users/david/Documents/AutoPPTData` by explicit path (no `presets/holy-communion.yaml`)
- Tests: about 230 JUnit tests across U2's components (5 to 12 each), test-first for `core`'s pure logic, plus WireMock adapter tests and view-model tests against hand-written fakes (raised 2026-12-05 for Step 5a and the review changes to Steps 6 to 10). (Changed 2026-12-06, simplification: S2 deletes the source-guard tests and S12 prunes the suite to the compact tests; the 80% `core` floor stays.)

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). Application code goes to the workspace root, `/Users/david/Documents/AutoPPT`. The base package is `autoppt` (`autoppt.core`, `autoppt.google`, `autoppt.esv`, `autoppt.library`, `autoppt.app`), matching the `autoppt.*` logger names in security-design S3. The existing `AGENTS.md` and `README.md` are the developer's and are not changed, and `.gitignore` gets only the four lines Step 1 names; the build's own notes go in `code-summary.md`.

Inputs: `unit-of-work.md` (U2), `functional-spec.md` and `frontend-components.md`, `performance-design.md` (D1 to D8), `security-design.md` (S1 to S8), `logical-components.md`, `tech-stack-decisions.md`, `infrastructure-specification.md` and `cicd-pipeline.md`, `contract-summary.md` (C1 to C11), `components.md`, `requirements.md`, and the Testing Contract below.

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

## Steps

### Step 1: Project structure and build skeleton (US18.7, NFR13 to NFR16)

- [x] `settings.gradle.kts` with the five modules `core`, `google`, `esv`, `library`, `app`, and the foojay toolchain resolver plugin so a Java 21 toolchain is provisioned on any machine (this computer has only JDK 25).
- [x] Gradle wrapper pinned to one Gradle 9.x release (`gradlew`, `gradlew.bat`, `gradle/wrapper/`). Gradle is not installed here, so the wrapper is created by downloading that Gradle distribution once into `build-tools/` inside the project (ignored by git, removed after), running its `gradle wrapper`, and checking in only the wrapper files.
- [x] `gradle/libs.versions.toml`: every direct dependency pinned to an exact version; Guice 7.0.0; the newest stable release supporting Java 21 for the rest (Jackson with YAML, commonmark-java, SLF4J, Logback, jul-to-slf4j, FlatLaf, the Google Slides and Drive API clients, google-oauth-client, google-http-client, JUnit 5, AssertJ, WireMock).
- [x] Root `build.gradle.kts` with shared conventions: Java 21 toolchain, Spotless with google-java-format on every module, JUnit Platform, dependency locking on (`lockAllConfigurations()`), and each `test` task finalized by its JaCoCo report (cicd-pipeline R-05).
- [x] Module build files with the one-way direction (ADR-001): `core` depends on no module; `google`, `esv`, `library` on `core`; `app` on all. `core` uses only `jakarta.inject` annotations. Each module gets a `testFixtures` source set for its fakes.
- [x] `core`'s JaCoCo verification rule: line coverage at least 0.80, wired into `check`. No floor on other modules.
- [x] `app`'s `application` plugin with `mainClass = autoppt.app.Main` and the `run` task's JVM options `-XX:-HeapDumpOnOutOfMemoryError` and `-XX:-CreateCoredumpOnCrash` (S7, NFR9.7a).
- [x] The bundled font: TeX Gyre Adventor regular and bold and its licence file under `core/src/main/resources/fonts/`, downloaded from the GUST distribution (NFR15.1). A build check task lists the bundled font files and fails on any other font.
- [x] Generate the dependency lock files (`./gradlew dependencies --write-locks`) and check them in.
- [x] **One change to the developer's `.gitignore`**, needed for the build to run in CI: it ignores `*.jar`, which would leave `gradle/wrapper/gradle-wrapper.jar` out of the repository and break `./gradlew` on every runner. Add, below the existing lines and outside the AI-DLC block: `!gradle/wrapper/gradle-wrapper.jar`, `.gradle/`, `build/` and `build-tools/`. Nothing else in the file changes.

### Step 2: Test runner and the unit-scoped command

- [x] JUnit 5, AssertJ and WireMock (in-process) on every module's test classpath; no mocking library.
- [x] A shared `@U2` meta-annotation in `core`'s `testFixtures` (a JUnit `@Tag("u2")`), and a build option: `./gradlew test -PincludeTags=u2` runs only tests tagged `u2`. Every U2 test class carries `@U2`.
- [x] One placeholder-free smoke test in `core` (`TimeLimitsTest` for `standard()` values) to prove the command runs green before Step 4.

### Step 3: Ports, shared types and failure kinds in `core` (contracts C1 to C5; US17.2)

- [x] `autoppt.core.ports`: the ten ports of C1 exactly as specified (`ConnectivityProbe`, `BibleSource`, `LibrarySyncPort`, `HymnStorePort`, `ReleaseCheckerPort`, `GoogleAuthPort`, `TemplateCopyPort`, `SlideWriterPort`, `SlidesCleanerPort`, `TemplateReaderPort`), and `SignInResult`. (Superseded by S13, 2026-12-06: `HymnStorePort` and `SlidesCleanerPort` are removed until their units.)
- [x] `PortFailure` with the 14 kinds of C2, `waitHint()` and `code()`. (Kept: S8 dropped, 2026-12-06)
- [x] `RunListener` and the run events of C3; the closed `SlidePlan` of C4 (sealed, with U2's `PassagePlan`; deleted unused in S13, 2026-12-06); the shared types of C5 (`Passage`, `Verse`, `TemplateInfo` with placeholder width, height and font size, `SlidesFile`, `SlideRef`, `PlannedRow`, `RefreshResult`, `ProgressListener`, `Hymn`, `LibraryFile`, `TemporaryLibrary`, `ReleaseInfo`, `Version`, `AccessToken`).
- [x] Hand-written fakes of every port in `core`'s `testFixtures`, behaving as the C1, C2 and C11 tables say (configurable answers, failures by kind, call recording).
- [x] Tests after: the fakes' own behaviour per contract (6 tests).

### Step 4: Pure logic in `core`, test-first (R20, D2, D3, S3, D7; US5.5, US5.6, US15.2, US17.2, US18.6)

Each item: write the failing tests, then the code, then tidy while green.

- [x] `TimeLimits` (value object, `standard()` with 5 s, 10 s, 30 s, 5 minutes, 60 s) and the scaled factory in `testFixtures` only (NFR2.10). 5 tests. (Superseded by S6, 2026-12-06)
- [x] `RetryPolicy` with an injected `Sleeper` and random source: `writeRow` only, kinds `RateLimited`, `ServerBusy`, `TimedOut`, 3 retries, 1/2/4 s plus up to 20%, the longer wait hint used, stop above 60 s. 8 tests. (Superseded by S7, 2026-12-06)
- [x] `TextMeasurer` over the bundled font (`Font.createFont`), and `Paginator` and `PassageLayout` (the thin rule R20): the six written-first cases of R20 (one short verse; exactly one slide; one verse too long; a verse taller than a slide split at a line; two pieces with two references; a missing box size gives "Couldn't measure the slide. Ask the developer."), plus the reference aligned to the end and the superscript verse number. 8 tests each.
- [x] `Redactor` (thread-safe set of registered values, `[removed]`; the fixed patterns were removed in S9), `RedactorHolder`, and `SafeThrowableFormatter` (code, kind, class names of the cause chain and suppressed exceptions, frames, no messages). 8 tests each. (Superseded by S9, 2026-12-06)
- [x] `SchemaVersionReader` and the shared safe Jackson `ObjectMapper` and YAML factory (no default typing, unknown fields ignored, 1 MB file limit, nesting 50, aliases 50, code points 1 MB; S6). Tests: version 1, version 2 is `NeedsAppUpdate`, an extra field, a deep file, a large file, a file asking for a Java type. 7 tests.
- [x] `Configuration` parsing of `app.yaml`, `slide-types.yaml` (key as identity, `tag` or ordered `tags`), the one default slide list `presets/normal.yaml` (an unknown key skipped and reported; no other preset is read, and the Holy Communion slides are only a slide type), `layout.yaml`, `fonts.yaml`, keeping the readable cached copy of a too-new file (R9). 8 tests.
- [x] `Startup`'s decision logic as a pure function of probe result, saved data and cache state to the next state of SM1 (R5 to R9, S1d, LNA, UR), with per-step timing through an injected monotonic clock and the WARN over budget (D6). 8 tests. (Superseded by S5, 2026-12-06)
- [x] `MakeSlidesRun` (thin, one row): the SM4 states and the order of R16 (check access and read, then fetch and lay out, then copy, write, finish, mark finished), "Finished, nothing made", "Finished, row failed after copy", stop conditions, `SignInExpired`, events to `RunListener` (C3). Tests against the port fakes. 8 tests.

### Step 5: Files and secrets in `core` (S1, S2, D7; US2.1, US18.5, US18.6)

Implement, then test.

- [x] `AppDataLocation` (`%APPDATA%\AutoPPT`, `~/Library/Application Support/AutoPPT`; NFR4.1).
- [x] `PlatformPermissions` with `PosixPermissions` and `WindowsPermissions` (Superseded by S10, 2026-12-06) (ACL view, then `icacls` by SID from `whoami /user /fo csv /nh` with the fallbacks, grant then `/inheritance:r`, re-read against the same SID, restore inheritance and WARN), and `PrivateFiles` (owner-only folders and temporary files, force, atomic move, stale `.autoppt-tmp-*` cleanup after the lock). 8 tests; the system-specific ones run only on their own system. (Superseded by S10, 2026-12-06)
- [x] `SecretStore` and `FileSecretStore`: the only writer of `secrets.json` (C8: the Google client id and secret, the ESV key, the library token and repository, and the refresh token, with `schemaVersion`), registering every value with the `Redactor` on load and on save. 7 tests, including the single-writer check. (Superseded by S11, 2026-12-06: no `schemaVersion` in `secrets.json`)
- [x] `SetupService`: parse the setup file (C8) safely, register every candidate value with the `Redactor` first, check the candidates through `BibleSource.checkKey` and `LibrarySyncPort.checkToken`, save only when both pass (R10), and the permanent delete (`Files.delete`, NFR9.8a). 8 tests.
- [x] `UserSettings` (the name only, `settings.json` with `schemaVersion`, C9). 5 tests. (Superseded by S11, 2026-12-06)
- [x] The in-memory caches of D4: passages for the session (500 verses, oldest first) and `TemplateInfo` for 10 minutes, cleared on sign-out. 6 tests.

### Step 5a: `core` changes from the 2026-12-05 design reviews (S-01, S-02, S-04, S-08, S-10, A-01, A-02, A-03, A-08)

Added 2026-12-05 to the approved plan by the developer's request (the design reviews). The Steps 1 to 5 code stays; these items change it. The pure logic (`RetryPolicy`, `WritePacer`, the `MakeSlidesRun` order) is test-first, as Step 4; the rest is implement then test.

- [x] Ports and types (C1, C5): `GoogleAuthPort.cancelSignIn()`; `SignInResult.MISSING_ACCESS`; `TemplateCopyPort.clearNotes(SlidesFile)`; `RefreshResult.fullDownloadNeeded`; `Hymn.extraFrontMatter` (an unmodifiable map of unknown front-matter keys). Update the port fakes to match. 4 tests.
- [x] `RetryPolicy` (test-first): `RateLimited` with no wait hint waits 10, 20 and 40 s plus up to 20%; `ServerBusy` and `TimedOut` keep 1, 2 and 4 s; a hint is used as given, and over 60 s stops. 3 more tests. (Superseded by S7, 2026-12-06)
- [x] `WritePacer` in `core` (test-first): at most 50 write calls in any rolling 60 s, with an injected monotonic clock and `Sleeper`; a call over the limit waits for the window. 5 tests. (Superseded by S7, 2026-12-06)
- [x] `MakeSlidesRun` (test-first): after `copyTemplate`, call `clearNotes` through `RetryPolicy` and `WritePacer` before `writeRow`; a failure stops the run with the copy in progress and its incomplete notice; `writeRow`, `finish` and `markFinished` also go through `WritePacer`. 3 more tests. (Superseded by S7, 2026-12-06)
- [x] `PlatformPermissions.ownerOnlyFolder` returns an `OwnerOnlyResult` (limited, or left with inherited access); `PrivateFiles.createFolders` keeps the worst result for the support details (S-08). 2 more tests. (Superseded by S10, 2026-12-06)
- [x] `FileSecretStore` and `UserSettings` keep every key they do not know and the `schemaVersion` they read when they rewrite their file (A-02). 2 more tests each. (Superseded by S11, 2026-12-06)
- [x] `Startup` decision: a refresh result with `fullDownloadNeeded` goes to S1d, and a failed full download after it opens with the cached copy and the note (functional-spec W1 step 6). 2 more tests. (Superseded by S5, 2026-12-06)

### Step 6: Google adapters in `google` (S4, S5, D2; US2.2, US12.1, US12.5, US13.1)

Implement, then test against WireMock replies that follow C11, including each error reply and its kind, replies delayed past each scaled limit, a dribbled body over twice the limit, and an 11 MB reply. (Superseded by S6 and S12, 2026-12-06: the delayed, dribbled and oversized reply tests are removed.)

- [x] `JdkHttpTransport`: an `HttpTransport` subclass whose `LowLevelHttpRequest` and `LowLevelHttpResponse` run on `java.net.http.HttpClient`, with the same limiting `BodyHandler` (10 MB, `Malformed`) and the `sendAsync` deadline cancel as the other adapters; redirects not followed. Notes (added 2026-12-05, verification of S-03; security-design S5): send `Content-Type` and `Content-Encoding` from the request's content type and encoding fields (the library sets them through `setContentType` and `setContentEncoding`, not `addHeader`); decompress a gzipped reply inside the transport with the 10 MB limit counted after decompression and report a null content encoding; override `supportsMethod` to allow `PATCH`; read the whole body through the limiting `BodyHandler`, never `ofInputStream`, so cancelling the future at the deadline stops a slow body. The 6 tests cover each of these. Every Google client is built on it (changed 2026-12-05, review S-03: `NetHttpTransport` is `final` and cannot be wrapped). 6 tests. (Superseded by S6, 2026-12-06)
- [x] `GoogleAuth` (`GoogleAuthPort`): PKCE S256 and `state` from `SecureRandom`, the JDK `HttpServer` on `127.0.0.1` port 0 with `/callback` and `/done` (303), Host check, constant-time `state` check, one answer, refusal pages, 5-minute wait ending `CANCELLED`, `cancelSignIn` ending the wait at once and stopping the server, shutdown hook, the code exchange and refresh through google-oauth-client only, the granted `scope` checked (a missing `presentations` or `drive` saves nothing and returns `MISSING_ACCESS`; the `scope` value is split on spaces and compared, case-sensitively, as list members against the full URLs `https://www.googleapis.com/auth/presentations` and `https://www.googleapis.com/auth/drive`, never as substrings; added 2026-12-05, verification of S-02), `invalid_client`, `unauthorized_client` and `deleted_client` from the token endpoint as `KeyRejected` at the exchange and at refresh, `invalid_grant` at refresh as `SignInExpired`, access tokens registered with the `Redactor` on receipt and refresh, refresh token saved only on `SIGNED_IN`, local sign-out (a `NeedsAppUpdate` from `SecretStore` is logged and the token is not removed). Tests include a fake authorization server that never redirects (Cancel ends the wait). 11 tests (changed 2026-12-05, reviews S-01, S-02). (Superseded by S8 and S11, 2026-12-06: the kind names and the `NeedsAppUpdate` case of sign-out)
- [x] `HttpsConnectivityProbe`: one HTTPS request, 5 s, a captive portal counts as not connected. 5 tests.
- [x] `TemplateReader` (`checkAccess` never cached, `read` with tags from speaker notes, placeholders with box size and font). 7 tests.
- [x] `SlideWriter` (`TemplateCopyPort` and `SlideWriterPort`), following C11 as changed 2026-12-05 (reviews S-10, A-03): copy with appProperty `autoppt=in-progress`, never retried; `clearNotes` as one `batchUpdate` of `deleteText` on every slide's notes body shape; `writeRow` as one atomic `batchUpdate` whose `duplicateObject.objectIds` maps the slide and every page element to ids derived from the source id, row id and slide index (5 to 50 characters in the allowed pattern, a long source id shortened by a stable hash), `replaceAllText` scoped with `pageObjectIds` to the row's new slides, styles on the derived shape ids; a retry that finds the ids, or gets a 400 saying an id is not unique, re-reads and returns the refs; `finish` with one `updateSlidesPosition` per slide in row order, then deletes the template slides; `markFinished` sets `autoppt=slides`; `link` from a checked file id (NFR9.17); a 403 for insufficient scope is `SignInExpired`, matched exactly on the reason `ACCESS_TOKEN_SCOPE_INSUFFICIENT` or `insufficientPermissions` (Drive's `insufficientFilePermissions` is a file-access error and stays `AccessDenied`; added 2026-12-05, verification of S-02); a `KeyRejected` from the token refresh stops the run (C2). The id map includes the children of groups, which `duplicateObject.objectIds` also accepts (added 2026-12-05, verification of S-10). 11 tests, one of them with `insufficientFilePermissions`. (Superseded by S7, 2026-12-06: duplicate-ID recovery; derived ids stay)
- [x] The whole-call deadline helper used by every adapter (future plus cancel at the deadline, `TimedOut`). 5 tests. (Superseded by S6, 2026-12-06)

### Step 7: ESV and library adapters (S5, D2, D5, D7; US5.5, US5.6, US1.1, US7.6)

Implement, then test against WireMock.

- [x] `EsvClient` (`BibleSource`): key in `Authorization: Token`, encoded query, 10 s, 10 MB `BodyHandler` cap, error mapping of C11 (`NotFound`, `TooLarge`, `KeyRejected`, `RateLimited` with hint, `ServerBusy`), `checkKey` with a candidate key. 8 tests. (Superseded by S6 and S8, 2026-12-06: the 10 MB cap and the kind names)
- [x] `LibrarySync` (`LibrarySyncPort`, reading only), following R8 and C11 as changed 2026-12-05 (reviews S-04, S-05, A-07): token in `Authorization`; the listing compared with the marker's per-file SHA index; a refresh fetches at most 20 changed blobs (up to 4 at a time on virtual threads) into `library/.staging/`, reuses staged files with the listed SHA, swaps the staged set in only when all arrived (rename `complete.json` to `complete.json.swapping`, move the files in, write the new `complete.json` by temporary file and rename, delete the `.swapping` file; a start that finds `.swapping` treats the cache as not complete; N-4), and with more than 20 returns `fullDownloadNeeded` without fetching; the listing reads the branch's commit, then `git/trees/{commit.tree.sha}?recursive=1`; `firstDownload` as one `tarball/{commit sha}` request (not the tree SHA; P-5/N-2), the 302 followed by hand without `Authorization` only to `codeload.github.com`, the archive capped at its own 50 MB (N-3) with byte progress, its single top-level folder stripped, then unpacked safely into staging (only `hymns/` and `config/`, no links, no `..`; more than one top-level folder is `Malformed`) and swapped in with the marker (changed 2026-12-05, verifications); `x-ratelimit-reset` as the wait hint; refresh 5 s, first download 60 s; one bad hymn skipped (NFR11.5); unknown hymn front-matter keys kept on `Hymn.extraFrontMatter` (A-02); `checkToken` with candidates; the cache readers. `downloadAllToTemporary` and `swapIn`, `recordWritten`, `recordDeleted` throw `Unexpected` with code `NOT_IN_U2` until U5. 14 tests, including an interrupted refresh that keeps the old set, a refresh that catches up from staged files, a redirect to another host refused, a redirect request carrying no `Authorization` header, an archive whose entries sit under `owner-repo-sha/` (stripped and kept), and a start that finds `complete.json.swapping` (full download; 2 tests added 2026-12-05). (Superseded by S3 and S5, 2026-12-06: `TarGzReader` and the 50 MB cap, and the `NOT_IN_U2` methods; the incremental refresh, staging, the SHA index and `CacheMarker` stay, S4 reverted)
- [x] `FakeReleaseChecker` in `library` (U2's `ReleaseCheckerPort`, always empty; the real one is U7's). 2 tests.

### Step 8: The `app` module: logging, background work, start-up and screens (D1, D6, D8, S3, S7; US1.1 to US1.3, US2.1 to US2.3, US3.5, US12.1, US15.2 to US15.4, US18.4, US18.10)

Implement, then test. Every interactive Swing component gets a stable `setName(...)` id (the Swing form of a test id), for example `wizard.next`, `slice.passage`, `slice.makeSlides`.

- [x] `Main` and logging (changed 2026-12-05, reviews S-06 and S-07): `Main` takes the single-copy lock, deletes stale temporary files and loads `secrets.json` (registering every value with the `Redactor`) before any call that uses a key, and sets `RedactorHolder` before anything logs. Logback is configured by `AutoPptLogConfigurator`, a `ch.qos.logback.classic.spi.Configurator` registered in `app/src/main/resources/META-INF/services/ch.qos.logback.classic.spi.Configurator`, so it applies before the first logger exists; its `configure()` returns `ExecutionStatus.DO_NOT_INVOKE_NEXT_IF_ANY`, so Logback runs neither its XML configurator nor `BasicConfigurator` (which would log to the console without redaction) after it (added 2026-12-05, verification of S-06); `SafeThrowableConverter` extends `ThrowableHandlingConverter`, so `PatternLayout` adds no default `%throwable`. The configuration has one `RollingFileAppender`, `logs/autoppt.log`, 5 x 1 MB, the thin `RedactingMessageConverter` and `SafeThrowableConverter`, no console appender, a no-op status listener, levels from `autoppt.log.level` or `AUTOPPT_LOG_LEVEL`, third-party at WARN), the JUL bridge with `LevelChangePropagator`, the default uncaught-exception handler, then build the Guice injector once with `TimeLimits.standard()`. 8 tests (redaction end to end with a token only in `secrets.json`, the NFR9.6c failing cases at INFO and DEBUG, nothing on the console from the Swing thread or a virtual thread, and an exception whose message holds a secret logged without the message or the secret). (Superseded by S9, 2026-12-06: `SafeThrowableConverter` and the pattern redaction)
- [x] `SingleInstanceGuard` (`FileChannel.tryLock` on the lock file, "AutoPPT is already open", M8a). 5 tests.
- [x] `BackgroundWork` on virtual threads (one task per kind, listener events moved with `invokeLater`, `Unexpected` on an unhandled exception) and its calling-thread fake; `ConnectionMonitor` as the long-lived task (5 s, lost and restored events). 7 tests. (Superseded by S13, 2026-12-06: the per-kind registry `TaskKind`)
- [x] View models without Swing: `StartupViewModel` (including S1d after `fullDownloadNeeded`), `WizardViewModel` (SM2, resume at the first missing step, step 3's Cancel during the wait and the lines for `CANCELLED` and `MISSING_ACCESS`, step 4 states, sign-in-again variant; changed 2026-12-05, S-01, S-02), `CoverViewModel` (SM3), `SliceViewModel` (W6, empty passage warning, status area, Copy link, Sign in again). 8 tests each, against the port fakes and the `BackgroundWork` fake. (Superseded by S5, 2026-12-06: S1d after `fullDownloadNeeded`)
- [x] Views: `StartupScreen`, `WizardWindow` (four steps, `CardLayout`), `ConnectionCover`, `SliceWindow` (temporary), with FlatLaf light, the focus orders, default buttons and Escape rules of `frontend-components.md` and D8, and the PPT link opened with `Desktop.browse`.
- [x] `ResourceBundle` `messages.properties` holding every UI string of the functional spec and frontend components. Guard test: no "GitHub", "repo", "commit", "API", "token" or "deck" (whole words, any case) in the bundles (S8, R12). 1 test class, 3 tests.

### Step 9: Guard tests across modules (NFR2.10, NFR9.3, NFR10.2)

- [x] A source scan test: no production read of a property, variable or file that sets a time limit, and no use of the scaled factory outside `testFixtures`. (Superseded by S2, 2026-12-06)
- [x] A source scan test: no class other than `FileSecretStore` writes `secrets.json`. (Superseded by S2, 2026-12-06)
- [x] A source scan test: no custom `TrustManager` or `HostnameVerifier`, and `http://` appears only in `GoogleAuth`'s loopback redirect. (Superseded by S2, 2026-12-06)
- [x] A source scan test: the only hosts in production code are the allowed list of NFR10.1 (Google, `api.github.com`, `codeload.github.com`, the ESV service, the update check), and no production code uses `NetHttpTransport` (added 2026-12-05, S-03, S-05). (Superseded by S2, 2026-12-06; S6 returns the Google clients to `NetHttpTransport`)

### Step 10: Environment and build configuration (Infrastructure Design; US18.7)

- [x] `.github/workflows/build.yml` as `cicd-pipeline.md` says: push and pull request to `main` and `workflow_dispatch`; matrix `windows-2025`, `macos-15`, `macos-15-intel` with `fail-fast: false`; Temurin 21 through `actions/setup-java`; `gradle/actions/setup-gradle` with `cache-provider: basic`; `./gradlew build`; reports uploaded on failure (7 days); concurrency that cancels only pull-request runs; 30-minute job limit; `permissions: contents: read`; `actions/checkout` with `persist-credentials: false`; every action pinned to a full commit SHA with its version in a comment.
- [x] `.github/dependabot.yml`: the `github-actions` ecosystem only, weekly.
- [x] `gradle.properties` gains `org.gradle.caching=true`, and `gradle/wrapper/gradle-wrapper.properties` gains `distributionSha256Sum` for Gradle 9.9.3, taken from the published checksum (added 2026-12-05, review S-09).
- [x] `docs/google-setup.md`: the developer's own Google Cloud project, Slides and Drive APIs, one Desktop OAuth client, consent screen External and In production without verification, scopes `presentations` and `drive`, the branding links handled as an S3 open question (publish first without homepage and privacy-policy links; only if refused, a free GitHub Pages site verified in Search Console as an authorized domain, with the privacy-policy content listed; a paid domain only as the last resort, the app's only running cost under NFR16.1; changed 2026-12-05, review R10-01), the 100-user cap and the unverified-app warning shown whenever access is granted (changed 2026-12-05, R10-02), why verification is not pursued (personal use; changed 2026-12-05, R10-03), the 6-month client deletion and how to keep it active, and that the client id and secret go only into the setup file (no secret values in the file). Also: keep every template version in one Drive folder shared as Viewer with every operator, with copying allowed for viewers, and check a new copy is there before swapping its id into `app.yaml` (A-06); the shared-library token is a fine-grained token for `AutoPPTData` with Contents read and write and no expiry, and it can rewrite the repository's history, an accepted risk (A-04). (Added 2026-12-05.)

### Step 11: The initial AutoPPTData configuration files (functional-spec "The initial AutoPPTData configuration files"; Delivery Planning choice A)

Written by explicit path into the AutoPPTData repository, outside this workspace. The developer commits them there. Each YAML file carries `schemaVersion: 1`.

- [x] `/Users/david/Documents/AutoPPTData/config/app.yaml`: the template list with the v3 id `1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E`, language `en`.
- [x] `/Users/david/Documents/AutoPPTData/config/slide-types.yaml`: the 17 slide-type entries of the functional spec (key, `tag` or ordered `tags`, layout kind, editor, default title), marked provisional.
- [x] `/Users/david/Documents/AutoPPTData/config/presets/normal.yaml`: the 25 rows of the one default slide list, marked provisional. No `presets/holy-communion.yaml` is written (the Holy Communion preset was dropped on 2026-12-04).
- [x] `/Users/david/Documents/AutoPPTData/config/layout.yaml`: spike values if they exist, otherwise `verseGap: 0`, `safetyMargin: 0`, `sourceIndent: 0`, `emptyRoleText: "N/A"` with the comment "Provisional: spike S1 has not set these values yet."
- [x] `/Users/david/Documents/AutoPPTData/config/fonts.yaml`: Century Gothic regular and bold mapped to TeX Gyre Adventor regular and bold.
- [x] `/Users/david/Documents/AutoPPTData/config/README.md`: what each file is and who edits it, and the rule that `AutoPPTData` holds only `hymns/` and `config/` (no images, archives or other documents), because the app's full download fetches the whole repository with a 50 MB cap (added 2026-12-05, verification N-3). (Superseded by S3, 2026-12-06: the 50 MB cap is removed; the rule that `AutoPPTData` holds only `hymns/` and `config/` stays) The existing `/Users/david/Documents/AutoPPTData/README.md` is the developer's and is left as it is (see Assumptions & Open Questions).
- [x] A `core` test reads copies of these six files from `core/src/test/resources/autopptdata/` and checks they parse (2 tests).

### Step 12: Documentation and traceability

- [x] Javadoc on every port, the public `core` types and each adapter's error mapping.
- [x] `code-summary.md`, `source-manifest.json` and `traceability.json` in this stage's record folder after the build, listing every created path, the six AutoPPTData files included.
- [x] Run the recorded verification command `./gradlew build` and report the result.

- Notes (Changed 2026-12-05, the developer's manual test of passages): `PassageLayout` multiplies the measured line height by the `{Text}` paragraph's line spacing, which `TemplateReader` reads from `ParagraphStyle.lineSpacing` through the slide, layout and master chain; the verse gap is written as `spaceAbove` on every paragraph after the first on a slide (new `Style.SpaceAbove`); a new chapter within a piece starts a new slide (`Verse.startsChapter`, read by `EsvClient` from `[c:v]` or a falling verse number), with one reference on the piece's last slide (V7); `EsvClient` reports a whole book or a reply shorter than `parsed` as `TooLarge`. The hanging indent (V5) stays with U3 and spike S2.
- Notes (Changed 2026-12-05, calibration): `fonts.yaml` gains optional per-font `metrics` (`lineHeight`, `widthScale`) that `PassageLayout` applies; the developer's configuration folder (`autoppt.dev.configDir`, Gradle `-PdevConfigDir`) is read through `ConfigSource` and `DevConfigFolder`; `EsvClient` removes Psalm 119's acrostic headings; `FakeGoogleServer` listens on 127.0.0.1 only.
- Notes (Changed 2026-12-05, the developer's standing principle, HLD D27): all users are trusted and not malicious, and the app is not performance sensitive; build the happy path simply and add no defences against attacks, rare edge cases or slow paths. Applied to: each chapter's own reference (`ChapterReferences`, from the book and chapters in ESV's canonical; a canonical it cannot read keeps the canonical on every chapter) and the reference's right indent (`layout.yaml` `referenceRightIndent`, `Style.AlignEnd(indentEnd)`, written as `indentEnd` with END alignment).
- Notes (Changed 2026-12-06, simplification, HLD D27): all users are trusted and the app is not performance sensitive, so build the happy path simply. The developer approved applying this to the code already built in Steps 1 to 12; the Simplification steps below remove the defences against users, rare edge cases and slow paths, and keep what prevents ordinary data loss, UI freezes, Google-account mistakes, token leakage into logs, writing outside the cache, duplicate PPTs and layout errors.

### Simplification steps (Changed 2026-12-06, simplification)

The developer approved the simplification on 2026-12-06. Principle (HLD D27): all users are trusted (fewer than 10 operators, no hostile local users) and the app is not performance sensitive; waiting is fine while the UI shows that work is in progress. Build the happy path simply. The design is in `simplification-plan.md` with `simplification-overrides.md`; where they disagree, the overrides file wins over the plan. Steps 1 to 12 stay as built history; an item they built that these steps remove is marked "Superseded by S<n>". There is no pull request: each step ends with `./gradlew build --no-daemon` green, and the developer reviews and commits it to `main`. The 80% line-coverage floor on `core` stays throughout.

- [x] S1. Approve the simpler requirements and design (this documentation change), and update the expectations in `docs/manual-test-checklist.md` without changing its recorded observations. No code changes. Build stays green.
- [x] S2. Delete the source-guard tests (`app/src/test/java/autoppt/app/guard/`: `SourceGuardTest`, `SourceGuardSelfTest`, `JavaAnalysis`, `NetworkRules`, `PrivateFilesRules`, `SecretsRules`, `TimeLimitRules`) and any fixture code used only by them. No production change. Tests removed: the Step 9 scans and every other source-scan check. Build green, the developer reviews and commits.
- [x] S3. Add Apache Commons Compress, pinned in `gradle/libs.versions.toml`, and a small archive extractor (`TarArchiveInputStream` over `GZIPInputStream`): strip the single top-level folder, keep only regular files under `config/` and `hymns/`, skip every other entry, and resolve each destination inside the temporary folder. Switch the full download to it, and drop the 50 MB archive cap. Delete `TarGzReader` and `TarGzReaderTest`. Tests added: extraction stays inside its folder, and non-regular entries are skipped. The per-file refresh is not changed and is kept (S4; Changed 2026-12-06, per-file refresh kept). Build green, the developer reviews and commits.
- [x] S4. Reverted: per-file refresh kept (Changed 2026-12-06, simplification-overrides item 12; the archive sync was built in 9ebe622 and reverted in 70f3835). The library keeps its commit and tree listing, per-file SHA index, staging, swap marker, `fullDownloadNeeded` and the `sha` fields; only `NOT_IN_U2`-only methods and dead code are removed in later steps. Commons Compress from S3 stays.
- [x] S5. Linear start-up (Changed 2026-12-06, after the S4 revert): `Startup` runs probe, update check, the wizard at the first missing step, then the refresh (with `fullDownloadNeeded` running the full download over the cache, as before), the old cache with its note on failure, the LNA retry screen when there is no cache, and the configuration load; each step shows its status. `StepTiming`, the budgets, the timing list, the clock and the over-budget WARN are removed. The `LibrarySyncPort` methods that only threw `NOT_IN_U2` (`downloadAllToTemporary`, `swapIn`, `recordWritten`, `recordDeleted`) and `TemporaryLibrary` are removed; U5 adds them back. `refresh` and `firstDownload` stay. Tests removed: the five timing and budget tests. Build green, the developer reviews and commits.
- [x] S5b. All or nothing Make slides with Try again (Changed 2026-12-06, simplification-overrides items 13 to 15). `TemplateCopyPort.trashCopy` (Drive `files.update` with `trashed=true`, never a permanent delete) in `SlideWriter`; the duplicate-id recovery in `writeRow` removed (a retried write whose ids exist is `Unexpected` `SLIDES_WRITE_400_ID_NOT_UNIQUE`). `MakeSlidesRun`: a row problem before the copy makes no PPT; any failure after the copy stops the run at once, trashes the copy and shows `run.couldNotMake` with Try again; a lost connection keeps its message and leaves the copy in progress; an expired sign-in keeps its message and Sign in again and still trashes the copy; a failed Trash is logged only. `RunOutcome.tryAgain` is true for `run.couldNotMake` and `run.newSetupFile`. The "finished with Problem rows" outcome, `run.notesFailed`, `run.incompleteCopy` and `run.incompleteCopyNoLink` are removed. `SliceViewModel` and `SliceWindow` get a Try again button, the same as Make slides with what is in the field now. Tests first: `MakeSlidesRunTest`, `SlideWriterTest` and `SliceViewModelTest`. With one row in U2, checking every row before the copy (item 15.2) is U4's work in the full run. Build green, the developer reviews and commits.
- [x] S6 as built (Changed 2026-12-06, simplification-overrides items 16 and 17): the line below, with these changes. ESV, the library and the probe use `sendAsync(...).get(limit)` and cancel the request at the limit, because the JDK request timeout covers only the headers. Limits: probe 5 s, ESV 10 s, library token check 5 s (it only validates the connection; Changed 2026-12-06, overrides item 18), every other library request (commit, listing, each file, archive) 5 minutes, Google connect 10 s and read 30 s, sign-in wait 5 minutes. `TimeLimits` and the test `TestTimeLimits` are deleted too; each adapter keeps its constants. A new `ProgressBody` (library) reports the archive's bytes for the progress bar, with no cap. A 401 from Google's token endpoint is `KeyRejected` with code `…_401`, because the standard transport does not pass a 401's body on. Drive `files.update` goes as `POST` with `X-HTTP-Method-Override: PATCH`. The 50 MB archive test, the delayed and dribbled reply tests, the 11 MB reply checks and the two held-write deadline tests are removed.
- [x] S6. Google clients use the library's `NetHttpTransport` with connect and read timeouts in the existing `HttpRequestInitializer`; ESV and the library use `HttpClient.sendAsync(...).get(limit)` with a connect timeout, the same value in `HttpRequest.timeout`, and the request cancelled when the limit is reached (Changed 2026-12-06, overrides items 16 and 17). Plain constants: connect 10 s, probe and update check 5 s, ESV 10 s, Google read 30 s, library token check 5 s (it only validates the connection; Changed 2026-12-06, overrides item 18), every other library request (commit, listing, each file, archive) 5 minutes. Redirects stay off and are followed by hand only for the archive. Delete `JdkHttpTransport`, `JdkLowLevelRequest`, `JdkLowLevelResponse`, `LimitedBodyHandler`, `ReplyTooLargeException`, `CallDeadline`, the reply-size caps, the scaled test `TimeLimits` factory and their tests, including the delayed and dribbled reply tests. Build green, the developer reviews and commits.
- [x] S7. Add `RetryOnce` for `clearNotes` and `writeRow` (Changed 2026-12-06, simplification): one retry when Google answers 429 (`RateLimited`) or 5xx (`ServerBusy`), after the service's hint capped at 5 s, or 2 s without one; any other failure, a timeout included, is thrown at once; the template copy is never retried; derived object ids stay; the duplicate-ID recovery was already removed in S5b. `MakeSlidesRun` calls `finish` and `markFinished` directly: writes are not paced. Deleted `RetryPolicy`, `WritePacer`, `JitterSource`, `RetryPolicyTest` and `WritePacerTest`. `Sleeper` and `MonotonicClock` stay, because the connection monitor, the start-up screen and the template cache use them; `RetryOnce` takes the `Sleeper` so tests do not wait. Tests added: `RetryOnceTest` (6). Tests removed: retry permutations and pacing tests. Build green, the developer reviews and commits.
- [x] S8. Dropped: kinds kept (Changed 2026-12-06, S8 dropped; simplification-overrides item 19). `PortFailure` keeps its 14 kinds and every message the user sees stays as it is. The five-kind collapse was built once and discarded uncommitted: it moved the distinctions into code endings and helpers (net +190 lines) and lost messages such as "Your Google Drive is full" and "The download took too long…". The design documents were restored to the 14 kinds (contract C2 and C11, functional-spec, NFR and design, HLD D31); the old copies are in archive/2026-12-06-s8-dropped. Do not do S8 again. The steps after it (S9 to S13) run only if they delete code without changing behaviour the user can see.
- [x] S9 (Changed 2026-12-06, S9: done partly, per override item 20. `Redactor` now only replaces registered values; `LogRef.canonical` always logs `canonical="..."` quoted. `SafeThrowableFormatter`, `SafeThrowableConverter`, the 100-character cut and the one-line cleaning stay, so stack frames are logged and exception messages never.) Simpler logging: one rolling file in `logs/`, no console, third-party loggers at WARN; a converter replaces every known secret value with `[removed]` (no pattern redaction); references logged with line breaks removed; an exception logged as its code, kind and class names only. Delete `SafeThrowableFormatter`, `SafeThrowableConverter`, the 100-character cut and the canonical shape check. "Copy details for support" holds version, operating system, Java version, error code, exception class and the affected row. Tests kept: one end-to-end test that a known secret never reaches the log. Build green, the developer reviews and commits.
- [x] S10. Simpler permissions (Changed 2026-12-06, S10; simplification-overrides item 20): macOS folders `0700` and files `0600`; Windows uses the profile's inherited permissions under `%APPDATA%\AutoPPT`. Atomic writes, stale temporary file cleanup, path checks and the single-instance lock stay. `PlatformPermissions` is one final class holding the POSIX code (`forThisSystem()` only chooses whether the file system has POSIX permissions); `WindowsPermissions`, `PosixPermissions`, `OwnerOnlyResult`, `PrivateFiles.folderResult` and the test-only `isOwnerOnly` are deleted, and `createFolders` and `ownerOnlyFolder` return nothing. Tests removed: `WindowsPermissionsTest` and the scripted-result test; tests changed: the POSIX test reads the modes directly, and one test checks folders and writes on any system. Build macOS locally and Windows through CI; build green, the developer reviews and commits.
- [x] S11 (Changed 2026-12-06, S11: done. `FileSecretStore` and `UserSettings` write no `schemaVersion` and read an old file that still has it; the three `SecretStore` mutations no longer throw `PortFailure`; the dead catch in `GoogleAuth.signOut` is gone). No `schemaVersion` in `secrets.json` or `settings.json`; Jackson ignores unknown fields, so an older file with the field still reads. Remove the too-new `secrets.json` rule that refuses every change. Shared files (hymns, configuration) and the setup file keep `schemaVersion`. Build green, the developer reviews and commits.
- [x] S12 (Changed 2026-12-06, S12: done partly, per override item 20. Deleted `LibrarySpeedTest` and `PortFakesTest`; `PortCallsOffUiThreadTest` keeps the guard self-check and the slice-window flow (Make slides, Sign in again, a lost connection); `MakeSlidesRunTest` keeps three log-line tests (no passage text, a secret removed, a row id on one line) and `EsvClientTest` two. The layout, pagination, template style, sign-in, library sync and message tests stay. Core line coverage 90.9%, the 80% floor passes.) Prune the tests to the compact suite: per adapter, one successful request, its main credentials failure and one service failure; per view model, the successful transition and one failure that keeps what was typed; compact PKCE, OAuth state, scope and loopback tests; atomic writes. Keep `PassageLayout`, `Paginator`, `TextMeasurer` and `ChapterReferences` tests thorough. Shrink `PortCallsOffUiThreadTest` to one end-to-end slow-action check. Remove size matrices, deadline and dribble cases, retry permutations, ACL matrices and duplicated message-shape tests. Build green with the 80% `core` floor, the developer reviews and commits.
- [x] S13 (Changed 2026-12-06, S13: done partly, per override item 20. Only the unused `SlidePlan` record was deleted; the ports, the task registry and `MakeSlidesRun` stay.) Remove the future-only ports (`HymnStorePort`, `SlidesCleanerPort`) and the task registry (`TaskKind`); the button that starts a task is disabled while it runs. `MakeSlidesRun` becomes a linear pipeline with one outer failure exit, one terminal row event and one run-end event; a listener exception is no longer absorbed. `WizardViewModel` and `PresentationReading` are not refactored unless a failing test needs it. Build green, the developer reviews and commits.
- [x] S14 (Changed 2026-12-06, S14: done partly, per override item 20. Only `JulBridge` was inlined into `Main`; the files and packages stay.) Code layout, no behaviour change: merge tiny one-type files and near-empty packages into fewer well-named files, flatten packages of one or two classes, remove layers that only forward calls; keep the five modules and the core port interfaces, so a reader follows "Make slides" from the button to Google in a handful of files. One commit per module, each with the build green and reviewed and committed by the developer:
  - [ ] S14a. `core`.
  - [ ] S14b. `google`.
  - [ ] S14c. `esv`.
  - [ ] S14d. `library`.
  - [ ] S14e. `app`.
- [ ] S15. Push to `main`; CI must pass on `windows-2025`, `macos-15` and `macos-15-intel`. Compare line counts with the plan's ranges (about 10,800 to 11,500 production and 6,000 to 7,000 test lines) without making a change only to meet them.
- [ ] S16. Manual acceptance: run the revised `docs/manual-test-checklist.md` against the real Google, ESV and library services and record failures there.

Traceability (Changed 2026-12-06, simplification). `traceability.json` has no field for a step or for planned removal, and each `OK` row must name an existing file, so its rows stay on the files built today. The step that deletes a row's file moves that row to the file that now carries the rule, in the same commit:

| Rows in `traceability.json` | Evidence that will be deleted | Step |
|---|---|---|
| NFR2.10, NFR9.3, NFR10.1, NFR10.2, AC18.5.2 | guard tests (`TimeLimitRules`, `SecretsRules`, `NetworkRules`) | S2 |
| NFR11.3 | none: `CacheMarker.java` stays, because S4 was reverted and the row keeps naming it (Changed 2026-12-06, per-file refresh kept) | none |
| NFR2.4, NFR9.16 | `CallDeadline.java`, `LimitedBodyHandler.java` | S6 |
| NFR9.6a | `SafeThrowableFormatter.java` | S9 |
| NFR9.2a | `WindowsPermissions.java` | S10 |

No row names the tar-reader, retry or pacer tests. Requirements changed by the simplification map to: library refresh and full download (AC1.1.6, AC18.1.3, NFR3.1 to NFR3.3, NFR11.3, NFR11.5, NFR12.2) to S3 (Commons Compress for the full download) and S5 (start-up runs the refresh, and the full download on `fullDownloadNeeded` or with no complete cache); S4 was reverted, so the per-file refresh, the marker and the staging stay as built (Changed 2026-12-06, per-file refresh kept); start-up (AC1.1.1, AC1.1.3, AC18.1.2, NFR2.1 to NFR2.3) to S5; time limits and replies (NFR2.4 to NFR2.10, NFR9.16) to S6; failures and messages (AC15.3.1 to AC15.3.3) stay with Steps 4 and 8, because S8 was dropped (Changed 2026-12-06, S8 dropped); logging (AC15.2.1, AC15.2.2, NFR9.5 to NFR9.6c) to S9; local files (NFR9.2, NFR9.2a) to S10; `schemaVersion` (AC7.6.3, AC18.6.2, NFR12.1) to S11; tests (NFR13.1 to NFR13.3) to S12.

## Story to step map

| Story | Steps |
|---|---|
| US1.1 start-up and refresh | 4 (`Startup`), 7 (`LibrarySync`, `FakeReleaseChecker`), 8 (`StartupViewModel`, `StartupScreen`); S3, S5 (archive extraction, linear `Startup`; S4 reverted, per-file refresh kept; Changed 2026-12-06) |
| US1.2 no connection | 4 (`Startup`), 6 (`HttpsConnectivityProbe`), 8; S5, S6 (Changed 2026-12-06, simplification) |
| US1.3 connection cover | 8 (`ConnectionMonitor`, `CoverViewModel`, `ConnectionCover`) |
| US2.1 setup file | 5 (`SetupService`, `SecretStore`), 8 (wizard step 1) |
| US2.2 name and sign-in | 5 (`UserSettings`), 6 (`GoogleAuth`), 8 (wizard steps 2 and 3) |
| US2.3 wizard flow | 8 (`WizardViewModel`, `WizardWindow`) |
| US3.5 single copy | 8 (`SingleInstanceGuard`) |
| US5.5 not-found row | 4 (`MakeSlidesRun`), 7 (`EsvClient`) |
| US5.6 500 verses, no stored text | 5 (passage cache), 7 (`EsvClient`) |
| US7.6 refresh and schema refusal | 4 (`SchemaVersionReader`, `Configuration`), 7 (`LibrarySync`); S11 (S4 reverted, per-file refresh kept; Changed 2026-12-06) |
| US12.1 one PPT from the template | 4 (`MakeSlidesRun`, `PassageLayout`), 6 (`SlideWriter`), 8 (`SliceWindow`); S7, S13 (`RetryOnce`, linear `MakeSlidesRun`; Changed 2026-12-06, simplification) |
| US12.5 template access message | 4 (`MakeSlidesRun`), 6 (`TemplateReader`) |
| US13.1 template found by tag | 6 (`TemplateReader`), 11 (`slide-types.yaml`) |
| US13.2 configuration read-only, text in resources | 4 (`Configuration`), 8 (resource bundle) |
| US15.2 log and redactor | 4 (`Redactor`, `SafeThrowableFormatter`), 8 (`Main` logging); S9 (Changed 2026-12-06, simplification) |
| US15.3 messages and sign-in again | 8 (view models), 4 (`MakeSlidesRun`); the 14 failure kinds are kept (S8 dropped; Changed 2026-12-06, S8 dropped) |
| US15.4 plain words | 8 (resource bundle guard) |
| US17.2 thin first slice | 3 to 8, 11 |
| US18.1 speed | 4 (`Startup` timing), 7 (`LibrarySync` parallel download); S5 (no timing budgets; the UI shows progress; S4 reverted, so the per-file refresh and its parallel download stay; Changed 2026-12-06) |
| US18.4 keyboard and contrast | 8 (views, D8) |
| US18.5 secrets, privacy, destinations | 5, 6, 8, 9; S2, S9, S10 (Changed 2026-12-06, simplification) |
| US18.6 reliable writes, compatibility | 4 (`SchemaVersionReader`), 5 (`PrivateFiles`), 7 (marker); S11 (S4 reverted, the marker stays; Changed 2026-12-06) |
| US18.7 build, Spotless, coverage | 1, 2, 10; S12, S15 (Changed 2026-12-06, simplification) |
| US18.10 no "deck" | 8 (resource bundle guard) |

## Sources

- [scope] U2's scope and stories from `unit-of-work.md` and `functional-spec.md`; module placement from `logical-components.md`; build and CI from `tech-stack-decisions.md`, `infrastructure-specification.md` and `cicd-pipeline.md`; ports from `contract-summary.md`.
- [scope] Testing Posture, Code Style and Way of Working from `team.md`; the Testing Contract from `aidlc engine testing-posture render`.

## Assumptions & Open Questions

- [assumption] `/Users/david/Documents/AutoPPTData/README.md` already exists and is the developer's. The developer note goes to `config/README.md` instead (the functional spec now says so), and the existing file is not changed.
- [decided] Simplification approved by the developer on 2026-12-06 (simplification-plan.md with simplification-overrides.md); steps S1 to S16.
- [decided] Changed after approval on 2026-12-05 by the developer's request (the two design reviews, S-01 to S-10 and A-01 to A-10): Step 5a is added for the `core` changes to code already built, and Steps 6 to 10 follow the revised C1, C11, R8, S3 to S5 and the CI pipeline: `JdkHttpTransport` replaces the unbuildable `LimitedHttpTransport`, sign-in gets Cancel, the scope check and the token-endpoint errors, the row write gets derived ids for every element, scoped replace and a notes clear after the copy, the library uses staging and a one-request tarball download, Logback is configured through a `Configurator` service file, and CI uses the basic cache with a wrapper checksum. The review items for U4 and U5 (A-01 `ShareHymn`, A-05 the hymn picker and test hymns, A-09 no remembered id) change nothing in U2 beyond the port and type changes of Step 5a.
- [decided] Changed after approval on 2026-12-04 by the developer's decision: the Holy Communion preset is dropped, so Step 11 writes six AutoPPTData files and no `presets/holy-communion.yaml`, and `Configuration` reads only `presets/normal.yaml` (FR3.3). The other two decisions of that day (no counter on a one-slide hymn, H5; the hymn migration source, FR8) are U3's and U5's work and change nothing in this plan.
- [assumption] Only JDK 25 and no Gradle are installed on this computer. The foojay toolchain resolver downloads a Java 21 toolchain on the first build, and the Gradle distribution used to create the wrapper is downloaded into the project's ignored `build-tools/` folder and removed afterwards. Both need the network once.
- [assumption] The TeX Gyre Adventor files are downloaded from the GUST site during the build step and checked in with their licence (GUST Font License).
- [assumption] The unit-scoped test command uses a JUnit tag `u2`, because U2 is the first Unit and its tests share the five modules with later Units.
- [assumption] The real Google, ESV and shared-library services are not called in any test (NFR13.2). The end-to-end demo for the skeleton checkpoint is a manual run of `./gradlew :app:run` with a real setup file, which only the developer holds.
- None otherwise.
