# Code Generation Plan: u2-first-slice

## Summary

- Builds: the Gradle build with five modules and CI, and the walking skeleton end to end: start-up, setup-file wizard with Google sign-in, library download, and one Bible passage row written into a real PPT from the template
- Touches: four added lines in `.gitignore`, `settings.gradle.kts`, `build.gradle.kts`, `gradle/`, `core/`, `google/`, `esv/`, `library/`, `app/`, `.github/`, `docs/google-setup.md` in the AutoPPT repository, and six new files under `config/` in `/Users/david/Documents/AutoPPTData` by explicit path (no `presets/holy-communion.yaml`)
- Tests: about 190 JUnit 5 tests over 30 components (5 to 8 each), test-first for `core`'s pure logic, plus WireMock adapter tests and view-model tests against hand-written fakes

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

- [x] `autoppt.core.ports`: the ten ports of C1 exactly as specified (`ConnectivityProbe`, `BibleSource`, `LibrarySyncPort`, `HymnStorePort`, `ReleaseCheckerPort`, `GoogleAuthPort`, `TemplateCopyPort`, `SlideWriterPort`, `SlidesCleanerPort`, `TemplateReaderPort`), and `SignInResult`.
- [x] `PortFailure` with the 14 kinds of C2, `waitHint()` and `code()`.
- [x] `RunListener` and the run events of C3; the closed `SlidePlan` of C4 (sealed, with U2's `PassagePlan`); the shared types of C5 (`Passage`, `Verse`, `TemplateInfo` with placeholder width, height and font size, `SlidesFile`, `SlideRef`, `PlannedRow`, `RefreshResult`, `ProgressListener`, `Hymn`, `LibraryFile`, `TemporaryLibrary`, `ReleaseInfo`, `Version`, `AccessToken`).
- [x] Hand-written fakes of every port in `core`'s `testFixtures`, behaving as the C1, C2 and C11 tables say (configurable answers, failures by kind, call recording).
- [x] Tests after: the fakes' own behaviour per contract (6 tests).

### Step 4: Pure logic in `core`, test-first (R20, D2, D3, S3, D7; US5.5, US5.6, US15.2, US17.2, US18.6)

Each item: write the failing tests, then the code, then tidy while green.

- [x] `TimeLimits` (value object, `standard()` with 5 s, 10 s, 30 s, 5 minutes, 60 s) and the scaled factory in `testFixtures` only (NFR2.10). 5 tests.
- [x] `RetryPolicy` with an injected `Sleeper` and random source: `writeRow` only, kinds `RateLimited`, `ServerBusy`, `TimedOut`, 3 retries, 1/2/4 s plus up to 20%, the longer wait hint used, stop above 60 s. 8 tests.
- [x] `TextMeasurer` over the bundled font (`Font.createFont`), and `Paginator` and `PassageLayout` (the thin rule R20): the six written-first cases of R20 (one short verse; exactly one slide; one verse too long; a verse taller than a slide split at a line; two pieces with two references; a missing box size gives "Couldn't measure the slide. Ask the developer."), plus the reference aligned to the end and the superscript verse number. 8 tests each.
- [x] `Redactor` (thread-safe set plus the fixed patterns, `[removed]`), `RedactorHolder`, and `SafeThrowableFormatter` (code, kind, class names of the cause chain and suppressed exceptions, frames, no messages). 8 tests each.
- [x] `SchemaVersionReader` and the shared safe Jackson `ObjectMapper` and YAML factory (no default typing, unknown fields ignored, 1 MB file limit, nesting 50, aliases 50, code points 1 MB; S6). Tests: version 1, version 2 is `NeedsAppUpdate`, an extra field, a deep file, a large file, a file asking for a Java type. 7 tests.
- [x] `Configuration` parsing of `app.yaml`, `slide-types.yaml` (key as identity, `tag` or ordered `tags`), the one default slide list `presets/normal.yaml` (an unknown key skipped and reported; no other preset is read, and the Holy Communion slides are only a slide type), `layout.yaml`, `fonts.yaml`, keeping the readable cached copy of a too-new file (R9). 8 tests.
- [x] `Startup`'s decision logic as a pure function of probe result, saved data and cache state to the next state of SM1 (R5 to R9, S1d, LNA, UR), with per-step timing through an injected monotonic clock and the WARN over budget (D6). 8 tests.
- [x] `MakeSlidesRun` (thin, one row): the SM4 states and the order of R16 (check access and read, then fetch and lay out, then copy, write, finish, mark finished), "Finished, nothing made", "Finished, row failed after copy", stop conditions, `SignInExpired`, events to `RunListener` (C3). Tests against the port fakes. 8 tests.

### Step 5: Files and secrets in `core` (S1, S2, D7; US2.1, US18.5, US18.6)

Implement, then test.

- [x] `AppDataLocation` (`%APPDATA%\AutoPPT`, `~/Library/Application Support/AutoPPT`; NFR4.1).
- [x] `PlatformPermissions` with `PosixPermissions` and `WindowsPermissions` (ACL view, then `icacls` by SID from `whoami /user /fo csv /nh` with the fallbacks, grant then `/inheritance:r`, re-read against the same SID, restore inheritance and WARN), and `PrivateFiles` (owner-only folders and temporary files, force, atomic move, stale `.autoppt-tmp-*` cleanup after the lock). 8 tests; the system-specific ones run only on their own system.
- [x] `SecretStore` and `FileSecretStore`: the only writer of `secrets.json` (C8: the Google client id and secret, the ESV key, the library token and repository, and the refresh token, with `schemaVersion`), registering every value with the `Redactor` on load and on save. 7 tests, including the single-writer check.
- [x] `SetupService`: parse the setup file (C8) safely, register every candidate value with the `Redactor` first, check the candidates through `BibleSource.checkKey` and `LibrarySyncPort.checkToken`, save only when both pass (R10), and the permanent delete (`Files.delete`, NFR9.8a). 8 tests.
- [x] `UserSettings` (the name only, `settings.json` with `schemaVersion`, C9). 5 tests.
- [x] The in-memory caches of D4: passages for the session (500 verses, oldest first) and `TemplateInfo` for 10 minutes, cleared on sign-out. 6 tests.

### Step 6: Google adapters in `google` (S4, S5, D2; US2.2, US12.1, US12.5, US13.1)

Implement, then test against WireMock replies that follow C11, including each error reply and its kind, replies delayed past each scaled limit, a dribbled body over twice the limit, and an 11 MB reply.

- [ ] `LimitedHttpTransport` wrapping `NetHttpTransport`: 10 MB reply cap as `Malformed`, and disconnect at the deadline. 6 tests.
- [ ] `GoogleAuth` (`GoogleAuthPort`): PKCE S256 and `state` from `SecureRandom`, the JDK `HttpServer` on `127.0.0.1` port 0 with `/callback` and `/done` (303), Host check, constant-time `state` check, one answer, refusal pages, 5-minute wait ending `CANCELLED`, shutdown hook, the code exchange and refresh through google-oauth-client only, access tokens registered with the `Redactor` on receipt and refresh, refresh token saved only on `SIGNED_IN`, local sign-out. 8 tests.
- [ ] `HttpsConnectivityProbe`: one HTTPS request, 5 s, a captive portal counts as not connected. 5 tests.
- [ ] `TemplateReader` (`checkAccess` never cached, `read` with tags from speaker notes, placeholders with box size and font). 7 tests.
- [ ] `SlideWriter` (`TemplateCopyPort` and `SlideWriterPort`): copy with appProperty `autoppt=in-progress`, never retried; `writeRow` as one atomic `batchUpdate` with object ids from the row id and position, `{Text}` filled, notes cleared; `finish` orders slides and deletes the template slides; `markFinished` sets `autoppt=slides`; `link` from a checked file id (NFR9.17). 8 tests.
- [ ] The whole-call deadline helper used by every adapter (future plus cancel at the deadline, `TimedOut`). 5 tests.

### Step 7: ESV and library adapters (S5, D2, D5, D7; US5.5, US5.6, US1.1, US7.6)

Implement, then test against WireMock.

- [ ] `EsvClient` (`BibleSource`): key in `Authorization: Token`, encoded query, 10 s, 10 MB `BodyHandler` cap, error mapping of C11 (`NotFound`, `TooLarge`, `KeyRejected`, `RateLimited` with hint, `ServerBusy`), `checkKey` with a candidate key. 8 tests.
- [ ] `LibrarySync` (`LibrarySyncPort`, reading only): token in `Authorization`, listing then changed files, up to 4 downloads in parallel on virtual threads, temporary files renamed in place, `library/complete.json` written last (R8), refresh 5 s, first download 60 s with progress, one bad hymn skipped (NFR11.5), `checkToken` with candidates, the cache readers; `downloadAllToTemporary` and `swapIn`, `recordWritten`, `recordDeleted` throw `Unexpected` with code `NOT_IN_U2` until U5. 8 tests.
- [ ] `FakeReleaseChecker` in `library` (U2's `ReleaseCheckerPort`, always empty; the real one is U7's). 2 tests.

### Step 8: The `app` module: logging, background work, start-up and screens (D1, D6, D8, S3, S7; US1.1 to US1.3, US2.1 to US2.3, US3.5, US12.1, US15.2 to US15.4, US18.4, US18.10)

Implement, then test. Every interactive Swing component gets a stable `setName(...)` id (the Swing form of a test id), for example `wizard.next`, `slice.passage`, `slice.makeSlides`.

- [ ] `Main`: set `RedactorHolder`, configure Logback in code (one `RollingFileAppender`, `logs/autoppt.log`, 5 x 1 MB, the thin `RedactingMessageConverter` and `SafeThrowableConverter`, no console appender, a no-op status listener, levels from `autoppt.log.level` or `AUTOPPT_LOG_LEVEL`, third-party at WARN), the JUL bridge with `LevelChangePropagator`, the default uncaught-exception handler, then build the Guice injector once with `TimeLimits.standard()`. 7 tests (redaction end to end with a token only in `secrets.json`, the NFR9.6c failing cases at INFO and DEBUG, nothing on the console from the Swing thread or a virtual thread).
- [ ] `SingleInstanceGuard` (`FileChannel.tryLock` on the lock file, "AutoPPT is already open", M8a). 5 tests.
- [ ] `BackgroundWork` on virtual threads (one task per kind, listener events moved with `invokeLater`, `Unexpected` on an unhandled exception) and its calling-thread fake; `ConnectionMonitor` as the long-lived task (5 s, lost and restored events). 7 tests.
- [ ] View models without Swing: `StartupViewModel`, `WizardViewModel` (SM2, resume at the first missing step, step 4 states, sign-in-again variant), `CoverViewModel` (SM3), `SliceViewModel` (W6, empty passage warning, status area, Copy link, Sign in again). 8 tests each, against the port fakes and the `BackgroundWork` fake.
- [ ] Views: `StartupScreen`, `WizardWindow` (four steps, `CardLayout`), `ConnectionCover`, `SliceWindow` (temporary), with FlatLaf light, the focus orders, default buttons and Escape rules of `frontend-components.md` and D8, and the PPT link opened with `Desktop.browse`.
- [ ] `ResourceBundle` `messages.properties` holding every UI string of the functional spec and frontend components. Guard test: no "GitHub", "repo", "commit", "API", "token" or "deck" (whole words, any case) in the bundles (S8, R12). 1 test class, 3 tests.

### Step 9: Guard tests across modules (NFR2.10, NFR9.3, NFR10.2)

- [ ] A source scan test: no production read of a property, variable or file that sets a time limit, and no use of the scaled factory outside `testFixtures`.
- [ ] A source scan test: no class other than `FileSecretStore` writes `secrets.json`.
- [ ] A source scan test: no custom `TrustManager` or `HostnameVerifier`, and `http://` appears only in `GoogleAuth`'s loopback redirect.

### Step 10: Environment and build configuration (Infrastructure Design; US18.7)

- [ ] `.github/workflows/build.yml` as `cicd-pipeline.md` says: push and pull request to `main` and `workflow_dispatch`; matrix `windows-2025`, `macos-15`, `macos-15-intel` with `fail-fast: false`; Temurin 21 through `actions/setup-java`; `gradle/actions/setup-gradle`; `./gradlew build`; reports uploaded on failure (7 days); concurrency that cancels only pull-request runs; 30-minute job limit; `permissions: contents: read`; `actions/checkout` with `persist-credentials: false`; every action pinned to a full commit SHA with its version in a comment.
- [ ] `.github/dependabot.yml`: the `github-actions` ecosystem only, weekly.
- [ ] `docs/google-setup.md`: the developer's own Google Cloud project, Slides and Drive APIs, one Desktop OAuth client, consent screen External and In production without verification, scopes `presentations` and `drive`, the 100-user cap and the one-time warning, the 6-month client deletion and how to keep it active, and that the client id and secret go only into the setup file (no secret values in the file).

### Step 11: The initial AutoPPTData configuration files (functional-spec "The initial AutoPPTData configuration files"; Delivery Planning choice A)

Written by explicit path into the AutoPPTData repository, outside this workspace. The developer commits them there. Each YAML file carries `schemaVersion: 1`.

- [ ] `/Users/david/Documents/AutoPPTData/config/app.yaml`: the template list with the v3 id `1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E`, language `en`.
- [ ] `/Users/david/Documents/AutoPPTData/config/slide-types.yaml`: the 17 slide-type entries of the functional spec (key, `tag` or ordered `tags`, layout kind, editor, default title), marked provisional.
- [ ] `/Users/david/Documents/AutoPPTData/config/presets/normal.yaml`: the 25 rows of the one default slide list, marked provisional. No `presets/holy-communion.yaml` is written (the Holy Communion preset was dropped on 2026-12-04).
- [ ] `/Users/david/Documents/AutoPPTData/config/layout.yaml`: spike values if they exist, otherwise `verseGap: 0`, `safetyMargin: 0`, `sourceIndent: 0`, `emptyRoleText: "N/A"` with the comment "Provisional: spike S1 has not set these values yet."
- [ ] `/Users/david/Documents/AutoPPTData/config/fonts.yaml`: Century Gothic regular and bold mapped to TeX Gyre Adventor regular and bold.
- [ ] `/Users/david/Documents/AutoPPTData/config/README.md`: what each file is and who edits it. The existing `/Users/david/Documents/AutoPPTData/README.md` is the developer's and is left as it is (see Assumptions & Open Questions).
- [ ] A `core` test reads copies of these six files from `core/src/test/resources/autopptdata/` and checks they parse (2 tests).

### Step 12: Documentation and traceability

- [ ] Javadoc on every port, the public `core` types and each adapter's error mapping.
- [ ] `code-summary.md`, `source-manifest.json` and `traceability.json` in this stage's record folder after the build, listing every created path, the six AutoPPTData files included.
- [ ] Run the recorded verification command `./gradlew build` and report the result.

## Story to step map

| Story | Steps |
|---|---|
| US1.1 start-up and refresh | 4 (`Startup`), 7 (`LibrarySync`, `FakeReleaseChecker`), 8 (`StartupViewModel`, `StartupScreen`) |
| US1.2 no connection | 4 (`Startup`), 6 (`HttpsConnectivityProbe`), 8 |
| US1.3 connection cover | 8 (`ConnectionMonitor`, `CoverViewModel`, `ConnectionCover`) |
| US2.1 setup file | 5 (`SetupService`, `SecretStore`), 8 (wizard step 1) |
| US2.2 name and sign-in | 5 (`UserSettings`), 6 (`GoogleAuth`), 8 (wizard steps 2 and 3) |
| US2.3 wizard flow | 8 (`WizardViewModel`, `WizardWindow`) |
| US3.5 single copy | 8 (`SingleInstanceGuard`) |
| US5.5 not-found row | 4 (`MakeSlidesRun`), 7 (`EsvClient`) |
| US5.6 500 verses, no stored text | 5 (passage cache), 7 (`EsvClient`) |
| US7.6 refresh and schema refusal | 4 (`SchemaVersionReader`, `Configuration`), 7 (`LibrarySync`) |
| US12.1 one PPT from the template | 4 (`MakeSlidesRun`, `PassageLayout`), 6 (`SlideWriter`), 8 (`SliceWindow`) |
| US12.5 template access message | 4 (`MakeSlidesRun`), 6 (`TemplateReader`) |
| US13.1 template found by tag | 6 (`TemplateReader`), 11 (`slide-types.yaml`) |
| US13.2 configuration read-only, text in resources | 4 (`Configuration`), 8 (resource bundle) |
| US15.2 log and redactor | 4 (`Redactor`, `SafeThrowableFormatter`), 8 (`Main` logging) |
| US15.3 messages and sign-in again | 8 (view models), 4 (`MakeSlidesRun`) |
| US15.4 plain words | 8 (resource bundle guard) |
| US17.2 thin first slice | 3 to 8, 11 |
| US18.1 speed | 4 (`Startup` timing), 7 (`LibrarySync` parallel download) |
| US18.4 keyboard and contrast | 8 (views, D8) |
| US18.5 secrets, privacy, destinations | 5, 6, 8, 9 |
| US18.6 reliable writes, compatibility | 4 (`SchemaVersionReader`), 5 (`PrivateFiles`), 7 (marker) |
| US18.7 build, Spotless, coverage | 1, 2, 10 |
| US18.10 no "deck" | 8 (resource bundle guard) |

## Sources

- [scope] U2's scope and stories from `unit-of-work.md` and `functional-spec.md`; module placement from `logical-components.md`; build and CI from `tech-stack-decisions.md`, `infrastructure-specification.md` and `cicd-pipeline.md`; ports from `contract-summary.md`.
- [scope] Testing Posture, Code Style and Way of Working from `team.md`; the Testing Contract from `aidlc engine testing-posture render`.

## Assumptions & Open Questions

- [assumption] `/Users/david/Documents/AutoPPTData/README.md` already exists and is the developer's. The developer note goes to `config/README.md` instead (the functional spec now says so), and the existing file is not changed.
- [decided] Changed after approval on 2026-12-04 by the developer's decision: the Holy Communion preset is dropped, so Step 11 writes six AutoPPTData files and no `presets/holy-communion.yaml`, and `Configuration` reads only `presets/normal.yaml` (FR3.3). The other two decisions of that day (no counter on a one-slide hymn, H5; the hymn migration source, FR8) are U3's and U5's work and change nothing in this plan.
- [assumption] Only JDK 25 and no Gradle are installed on this computer. The foojay toolchain resolver downloads a Java 21 toolchain on the first build, and the Gradle distribution used to create the wrapper is downloaded into the project's ignored `build-tools/` folder and removed afterwards. Both need the network once.
- [assumption] The TeX Gyre Adventor files are downloaded from the GUST site during the build step and checked in with their licence (GUST Font License).
- [assumption] The unit-scoped test command uses a JUnit tag `u2`, because U2 is the first Unit and its tests share the five modules with later Units.
- [assumption] The real Google, ESV and shared-library services are not called in any test (NFR13.2). The end-to-end demo for the skeleton checkpoint is a manual run of `./gradlew :app:run` with a real setup file, which only the developer holds.
- None otherwise.
