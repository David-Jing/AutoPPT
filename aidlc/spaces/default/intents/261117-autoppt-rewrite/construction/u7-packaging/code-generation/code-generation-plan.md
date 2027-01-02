# Code Generation Plan: u7-packaging

## Summary

- Builds: the real update check (`ReleaseChecker` replacing U2's fake, with the version and zip rules in `core` and one shared start-up time limit), the "new version" start-up screen with Download and Continue, one version number taken from the build, the licence list and check, the packaging task that makes each computer's zip with its "README.txt", the tag-triggered release workflow that makes a draft release, and the release check list
- Touches: `core/src/main/java/autoppt/core/` (new `update/` with `Platform` and `ReleaseChoice`; new `startup/StartupTimeLimit`; `startup/Startup`, `startup/StartupResult`; the `ReleaseCheckerPort` comment), `core/src/testFixtures` (`ScriptedReleaseChecker`), `google/.../HttpsConnectivityProbe`, `library/src/main/java/autoppt/library/` (new `ReleaseChecker`; `FakeReleaseChecker` and its test deleted), `app/src/main/java/autoppt/app/` (`AppInfo`, `AppModule`, `startup/StartupViewModel`, `startup/StartupScreen`), `app/src/main/resources/autoppt/app/` (`messages.properties`, new `version.properties`), new `app/src/release/` (three guides, the allowed-licence list), `app/build.gradle.kts`, the root `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, new `.github/workflows/release.yml`, new `docs/release-checklist.md`, and their tests
- Tests: about 30 new or changed JUnit tests: test-first for `Platform` and `ReleaseChoice` in `core`; test-after for `ReleaseChecker` (WireMock), `Startup`, the start-up screen's view model, `AppInfo`'s version and the wording search over the three guides

## Scope and working rules

Unit U7 `u7-packaging` (kind `packaging`). Application code goes to the workspace root, `/Users/david/Documents/AutoPPT`. The existing `.gitignore`, `AGENTS.md` and `README.md` are the developer's and are not changed. Nothing under `/Users/david/Documents/AutoPPTData` is edited, and U7 needs no AutoPPTData change. No secret file is read. No test calls the real release address.

**Where Gradle runs.** As for U5, Gradle runs only in a scratch copy of the project, never in the project folder (`unit-test-instructions.md`). The U5 scratch copy was deleted; the orchestrator recreates it at the same path, `/Users/david/Documents/AutoPPT-u3-scratch`, before the first build of Step 1.

**Each step stands on its own.** Every step below leaves the project compiling, formatted and green under the full `./gradlew build` (compile, Spotless, every module's tests, `migrationTest`, the 80% line floor on `core`, the lock and font checks, and from Step 8 the licence check), so the orchestrator can check, build and commit it before the next step starts. A step's tests are written in the same step as its code. The app keeps starting and working at every step: until Step 4 the update check is still U2's fake, and until Step 6 a newer release is found but never shown.

**Keep to the happy path.** No retries, no caching of the check, no "don't ask again", no settings. Every fixed value the app uses already exists (the connection check's time limit) or is a fixed fact of the release (the release address, the zip names), never a hidden tuning number.

Inputs: `unit-of-work.md` (U7), `security-requirements.md` and `tech-stack-decisions.md` (NFR Requirements), `security-design.md` (S1 to S8, NFR Design), `infrastructure-specification.md`, `monitoring-design.md` and `cicd-pipeline.md` (Infrastructure Design) with the five Minor findings of its `reviews/review-01.md` carried in `infrastructure-design/memory.md`, `contract-summary.md` (`ReleaseCheckerPort`, `ReleaseInfo`, `Version`, the time limits), `components.md` (`Startup`, `ReleaseChecker`, `ScreenViews`), `requirements.md` (FR16, NFR2, NFR4, NFR8 to NFR18), `stories.md` (US1.1, US16.1, US16.2, US18.9), the mockup M0c, team.md (Deployment, Testing Posture), and the Testing Contract below. U7 has no Functional Design.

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

Applied here (U7 NFR Requirements NFR13.1, NFR Design S7): test-first (a failing test, then the code, then tidying while green) for U7's pure rules in `core`: the zip rule (`Platform`, Step 2) and the release choice with the version comparison (`ReleaseChoice`, Step 3). Implement then test for the shared time limit (Step 1), `ReleaseChecker` (Step 4), `Startup` (Step 5), the start-up screen (Step 6), the version source (Step 7), the licence check (Step 8) and the guides (Step 9). The runner is already in place (JUnit Jupiter through Gradle in every module, U2); no runner bootstrap step is needed, and the first test-first run is the exact command in `unit-test-instructions.md`. Standard strategy: 5 to 8 tests per component, unit tests plus integration tests at the key boundaries (`ReleaseChecker` against recorded release replies in WireMock, `Startup` against the scripted fakes, the start-up view model against `Startup` with fakes). The 80% line floor on `core` stays as it is. No test opens a window. The packaging task and the release workflow are not run by `./gradlew build`; they are checked by David's hand run (Step 13) and the first release (`cicd-pipeline.md`). The project's existing patterns are reused: records with checks in the compact constructor, Guice constructor injection, `BackgroundWork` tasks with results posted to the Swing thread, hand-written fakes in `testFixtures`, `setName(...)` on every interactive component, and no mocking library.

## Decisions

Low-level choices this plan makes within the approved design (the orchestrator decides these under the developer's delegation; none changes what the operator sees beyond the approved design):

- **Packages.** The update rules go in a new `autoppt.core.update` package: `Platform` (this computer's zip name, from `os.name` and `os.arch`) and `ReleaseChoice` (newer or not, the link prefix, this computer's zip). The shared time limit is `autoppt.core.startup.StartupTimeLimit`. `ReleaseChecker` goes in `autoppt.library`, beside the other shared adapters, as U2's fake did.
- **`ReleaseChecker` only fetches and maps.** It makes the request, reads the reply with Jackson and hands the tag and assets to `ReleaseChoice`, so every rule is in `core`, tested first and counted in the floor. Its result is the outcome `ReleaseChoice` returns (`Newer`, `NotNewer`, `NoZip`, `BadTag`); `ReleaseChecker` turns it into the port's answer and the one log line (security-design S3), with a tag that is not a version as `result=failed code=RELEASE_TAG_INVALID`.
- **The start-up screen is a phase of U2's start-up screen, not a new window.** `StartupViewModel` gains a `NEW_VERSION` phase with Download and Continue, as it already has `LIBRARY_NOT_AVAILABLE` with Try again and Quit; no separate view model class is added.
- **One version number in `gradle.properties` (review R-02).** `version=1.0.0` moves from `subprojects {}` in the root `build.gradle.kts` (where the root project had none) to `gradle.properties`, which every project and the release workflow read. `app`'s `processResources` writes it into `autoppt/app/version.properties`, and `AppInfo` reads that file. The release workflow's tag check reads the same line from `gradle.properties` with a shell command, so it needs only a checkout, no Java or Gradle. The first release is 1.0.0 (NFR17.3), which `jpackage` on macOS also needs (it refuses a first number of 0).
- **One packaging task.** `:app:packageRelease` depends on `installDist` (the application plugin's folder of the app's jars) and the licence report, runs `jpackage --type app-image` with the app's launch options, puts `licences.txt` inside the app through jpackage's input, signs and checks the Mac app, adds this computer's guide beside it (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1), and zips into `app/build/release/`. It is not part of `build`.
- **The guides** live in the project as `app/src/release/guides/windows-x64.txt`, `macos-arm64.txt` and `macos-x64.txt` and are copied into the zip as "README.txt" (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1). U2's `WordingTest` is extended to search them too (NFR18.1).
- **The licence check** uses the `com.github.jk1.dependency-license-report` plugin's `checkLicense` task on `:app`'s runtime classpath with an allowed-licence file `app/src/release/allowed-licences.json`, and `check` depends on it. `generateLicenseReport` writes the plain text list that becomes `licences.txt`.
- **Seeing the screen before a release exists.** The screen can only show when a newer release is published. After 1.0.0 is published, David runs `./gradlew :app:run -Pversion=0.9.0`, Gradle's own way to override the project version for one run, to see it (Step 13). No app setting or hidden switch is added.

## Steps

### Step 1: One shared start-up time limit, test-after (NFR2.1; security-design S1; David: no hard 5-second limit; infrastructure-specification "Shared Infrastructure")

- [x] New `autoppt.core.startup.StartupTimeLimit` with one constant, `SHORT_CALL`, set to the value the connection check uses today (`HttpsConnectivityProbe.TIMEOUT`, 5 s), documented as the one short whole-call limit of the start-up network calls (the connection check and the update check), never the shared library's download limit. `HttpsConnectivityProbe` uses it in place of its own `TIMEOUT`, which is removed.
- [x] `ReleaseCheckerPort`'s comment says the shared short limit and that the answer is empty when the latest release is not newer or has no zip for this computer, with failures thrown as `PortFailure`. Archive `inception/contract-design/contract-summary.md` first and add the no-zip case to its `ReleaseCheckerPort` comment, marked (Changed <date>, u7-packaging code-generation, Step 1).
- [x] Tests after: the existing `HttpsConnectivityProbeTest` stays green with the shared constant; no new test for a constant.

### Step 2: This computer's zip name, test-first (NFR4.1, NFR10.1; security-design S2 item 3; FR16.4)

- [x] Tests first in new `autoppt.core.update.PlatformTest`: `Platform.of(osName, osArch)` gives `windows-x64` for Windows with `amd64` or `x86_64`, `macos-arm64` for Mac OS X with `aarch64`, `macos-x64` for Mac OS X with `x86_64`, and none for anything else (Linux, 32-bit Windows); `zipName(version)` gives `AutoPPT-1.0.0-windows-x64.zip` and the two Mac names. `Platform.current()` reads the two system properties. About 6 tests.
- [x] Then the code: `Platform` as an enum of the three computers with its file suffix, and the lookup.

### Step 3: The release choice, test-first (FR16.3, FR16.5; NFR10.1, NFR13.1; security-design S2)

- [x] Tests first in new `autoppt.core.update.ReleaseChoiceTest`: `ReleaseChoice.choose(current, tag, assets, platform, linkPrefix)`, where `assets` maps file name to link. A higher major, minor or patch with this computer's zip under the prefix gives `Newer` with a `ReleaseInfo` holding only that one link; the same version and an older one give `NotNewer`; a newer release whose zip for this computer is missing, or whose link does not start with the prefix, gives `NoZip`; no platform (an unknown computer) gives `NoZip`; a tag that is not a version (`latest`, `1.0`) gives `BadTag`; `v1.2.3` and `1.2.3` both read as 1.2.3. About 8 tests.
- [x] Then the code: `ReleaseChoice` with its sealed outcome (`Newer`, `NotNewer`, `NoZip`, `BadTag`), using `Version.parse` and `Version.compareTo` as they are.

### Step 4: `ReleaseChecker` replaces U2's fake, test-after (FR16.3, FR16.5; NFR9.1, NFR10.1, NFR13.2; security-design S1 to S3)

- [x] New `autoppt.library.ReleaseChecker` (`ReleaseCheckerPort`): one `GET https://api.github.com/repos/David-Jing/AutoPPT/releases/latest` through the JDK `HttpClient` with `StartupTimeLimit.SHORT_CALL` as connect timeout, request timeout and whole-call limit (`sendAsync(...).get(limit)`, as the probe does), redirects not followed, headers `User-Agent: AutoPPT/<version>` and `Accept: application/vnd.github+json` only. A 200 reply is read with Jackson (`tag_name`, each asset's `name` and `browser_download_url`) and passed to `ReleaseChoice` with `Platform.current()` and the prefix `https://github.com/David-Jing/AutoPPT/releases/download/`. Anything else maps to `PortFailure` as U2's adapters map it (a timeout to `TimedOut`, no connection to `ConnectionLost`, 5xx to `ServerBusy`, an unreadable reply to `Malformed`). One INFO line per check: `update check result=<newer|not-newer|no-zip|failed> version=<x.y.z or none>`, with `kind=` and `code=` on a failure and `code=RELEASE_TAG_INVALID` for `BadTag`. A package-private constructor takes the address and the platform for tests.
- [x] `AppModule` binds `ReleaseCheckerPort` to `ReleaseChecker`; `FakeReleaseChecker` and `FakeReleaseCheckerTest` in `library` are deleted. `Startup` still ignores the answer (Step 5 uses it), so nothing changes on screen yet.
- [x] Tests after in new `autoppt.library.ReleaseCheckerTest`, against WireMock: a newer release (the answer holds only this computer's link, the request had no `Authorization` header, the log line says `result=newer`); a newer release with no usable zip (empty answer, `result=no-zip`); one failure (a 500 as `ServerBusy`, `result=failed`). No test calls the real address or waits out the limit. 3 tests.

### Step 5: Start-up stops at a new version and carries on, test-after (FR16.4, FR16.5; NFR2.1; security-design S4; components.md `Startup`)

- [x] `StartupResult` gains `NewVersion(ReleaseInfo release)`. `Startup.run` returns it right after the update check when the answer is present, before reading the saved data; a failure or an empty answer carries on as today. New `Startup.continueAfterNewVersion(StartupListener)` runs the rest of start-up from that point (the saved data, the wizard or the library refresh and the main window), as `retryDownload` does for Try again. Its comment says nothing else of start-up runs while the screen shows.
- [x] `ScriptedReleaseChecker` (testFixtures) answers a newer release with one link for this computer, so its callers get a usable `ReleaseInfo`.
- [x] Tests after in `autoppt.core.startup.StartupTest` (extended): a newer release gives `NewVersion` and the library is not touched yet; `continueAfterNewVersion` then reaches `Ready` (and the wizard when setup data is missing); a checker failing with `TimedOut` carries on silently to `Ready`. About 4 tests.

### Step 6: The "new version" start-up screen, test-after (FR16.4; NFR8.1, NFR18.1; mockup M0c; security-design S4; Q2 A)

- [x] `StartupViewModel` gains the `NEW_VERSION` phase: the message "A new version of AutoPPT is available (x.y.z)", Download and Continue. Download opens the one link through the existing link-opening path (`Desktop.browse`, as the PPT link is opened), keeps the screen and shows the next-step line "The new version is downloading in your web browser. To update, quit AutoPPT and follow README.txt in the new download."; Download stays on. Continue and Escape run `continueAfterNewVersion` as one `STARTUP` task and go on as today.
- [x] `StartupScreen` shows the phase in place of the status line: Download and Continue (Continue the default button with the focus, so Enter presses it; Space presses the focused button; Escape means Continue), FlatLaf's theme colours, component names `startup.download` and `startup.continue`. The texts go in `app` `messages.properties`; `WordingTest` covers them.
- [x] Tests after in `autoppt.app.startup.StartupViewModelTest` (extended), without a window: a newer release shows the phase with the version; Download opens the link, shows the next-step line and stays; Continue goes on to the next screen; Escape does the same. About 4 tests.

### Step 7: One version number, from the build, test-after (NFR17.1, NFR17.3; review R-02)

- [x] `gradle.properties` gains `version=1.0.0`; the `version = "0.1.0"` line in `subprojects {}` of the root `build.gradle.kts` is removed, so every project has the one version.
- [x] `app`'s `processResources` writes `version=<the project version>` into `autoppt/app/version.properties` (declared as a task input so the configuration cache and the build cache see it). `AppInfo.VERSION` reads it at start, in place of its typed `new Version(0, 1, 0)`, so the start-up screen, Settings, the support details and the update check all show 1.0.0.
- [x] Tests after: new `autoppt.app.AppInfoTest`: `AppInfo.VERSION` equals the version in the generated resource and parses. The existing start-up and settings tests that show the version stay green. About 2 tests.

### Step 8: The licence list and check in every build, test-after (NFR16.1, NFR16.2; security-design S6)

- [x] `gradle/libs.versions.toml` pins `com.github.jk1.dependency-license-report` (its current release); `app/build.gradle.kts` applies it to `runtimeClasspath` only, with `app/src/release/allowed-licences.json` listing Apache 2.0, MIT, BSD, EPL, Public Domain and GUST, a library under several licences passing on any one, and a plain text renderer whose output is `licences.txt`. `check` depends on `checkLicense`, so `./gradlew build` and CI fail on any other licence. If the plugin changes `app/gradle.lockfile`, the locks are written once with `--write-locks` and the file is copied back, with only plugin configurations gaining entries.
- [x] Tests after: the build itself is the check. Before the step is done, the orchestrator runs `./gradlew build` and confirms `checkLicense` ran and passed, and that `licences.txt` lists Guice's `aopalliance` as Public Domain and Logback with an allowed licence.

### Step 9: The packaging task and the three guides, test-after (FR16.1, FR16.6; NFR4.1, NFR4.2, NFR11.1, NFR15.1, NFR18.1; security-design S5; Q2 A)

- [x] Three plain text guides in `app/src/release/guides/` (`windows-x64.txt`, `macos-arm64.txt`, `macos-x64.txt`), each for its computer only, in plain words: how to unzip the app and where to keep it; how to open it the first time (Windows: "More info", then "Run anyway"; macOS: open it once, then System Settings, Privacy & Security, "Open Anyway"); how to update (quit AutoPPT and put the new one in place of the old one; settings and the service are kept; the same first-open steps are needed once after each update).
- [x] New task `:app:packageRelease`, not part of `build`: after `installDist` and `generateLicenseReport`, `jpackage --type app-image --name AutoPPT --app-version <version> --input <installDist lib> --main-jar <app jar> --main-class autoppt.app.Main --java-options -XX:-HeapDumpOnOutOfMemoryError --java-options -XX:-CreateCoredumpOnCrash` from the Java 21 toolchain into `app/build/release/AutoPPT/`; with `licences.txt` added to jpackage's input so it sits inside the app, then copies this computer's guide as "README.txt" beside the app (Step 13 feedback 1); on macOS `codesign --force --deep --sign -` on `AutoPPT.app` and `codesign --verify`, failing the task if the check fails; then zips the `AutoPPT` folder as `Platform.current().zipName(version)` into `app/build/release/` (`ditto -c -k --keepParent` on macOS, Gradle's `Zip` on Windows). On an unknown computer the task stops with a plain line.
- [x] Tests after: `autoppt.app.ui.WordingTest` (extended) also searches the three guides for "GitHub", "repo", "commit", "API", "token" and "deck", and checks each guide exists. The packaging itself is checked by David's hand run (Step 13). About 2 tests.

### Step 10: The release workflow (NFR4.1, NFR4.2, NFR17.1, NFR17.2; cicd-pipeline "The release workflow"; reviews R-01, R-02)

- [x] New `.github/workflows/release.yml`, on `push` of tags `v*.*.*` only, `permissions: contents: read` at the top, every action pinned to the same commits as `build.yml` (`actions/checkout`, `actions/setup-java`, `gradle/actions/setup-gradle`, `actions/upload-artifact`) plus `actions/download-artifact`, pinned to a fixed commit of its current release.
- [x] Job `check-tag` on `macos-15`: a checkout (`persist-credentials: false`), then one shell step that reads `version=` from `gradle.properties` and fails the workflow when the tag is not `v` followed by it (R-02: the version is the one line Step 7 created, so the job needs no Java or Gradle).
- [x] Job `build`, a matrix of `windows-2025`, `macos-15` and `macos-15-intel`, after `check-tag`: checkout, Java 21 (Temurin), Gradle (basic cache, wrapper check), `./gradlew build`, `./gradlew :app:packageRelease`, then upload the zip as an artifact kept 1 day. 30-minute limit, as `build.yml`.
- [x] Job `draft-release` on `macos-15`, after all `build` jobs, the only job with `permissions: contents: write`: download the three zips, then `gh release create "$GITHUB_REF_NAME" --draft --title "AutoPPT <version>" --repo "$GITHUB_REPOSITORY"` with the three files, with `GH_TOKEN` set from the workflow's built-in token (R-01: no checkout is needed, because `--repo` names the project and `GH_TOKEN` gives `gh` the token).
- [x] Tests after: none in the build. The orchestrator reads the file against `cicd-pipeline.md` (triggers, permissions, pins, job order) before the step is done; the workflow itself is first run by David's first release (Step 13).

### Step 11: The release check list and the documents that describe it (NFR13.3, NFR15.1, NFR16.1, NFR17.1, NFR17.2, NFR18.1; security-design S8; reviews R-04, R-05)

- [x] New `docs/release-checklist.md`, in plain steps: set `version` in `gradle.properties`, commit, wait for the build to pass; before the first release only, read the release workflow's tag check (the tag must be `v` plus that version) and its permissions (only the draft-release job can write); push the tag; for each zip: unzip and open it on its kind of computer, the version on the start-up screen, its font folder holds only TeX Gyre Adventor and its licence, its app holds `licences.txt`; replace one installed copy and find the service and settings kept; make one real PPT in Google Drive with the zip about to be published; check the new screen by keyboard and its contrast in both themes; search the message files and the three guides for the forbidden words (the build's `WordingTest` does this, so check it passed); publish the draft by hand. From the second release: with the previous version installed, no prompt while the release is a draft, the prompt once it is published. Rollback: mark an earlier release as latest, or delete the bad one.
- [x] R-04: archive `construction/u7-packaging/infrastructure-design/monitoring-design.md` and `cicd-pipeline.md` first; add the two first-release reads to the check list in `monitoring-design.md`, and change `cicd-pipeline.md`'s sentence "The release workflow itself is checked by its first real run, as the release check list says" to name the two first-release reads and David's hand run of the packaging task (Step 13); also record there that the tag check reads `gradle.properties` and that the draft job passes `GH_TOKEN` and `--repo`. Each change marked (Changed <date>, u7-packaging code-generation, Step 11).
- [x] R-05: archive `construction/u7-packaging/infrastructure-design/traceability.json` first and add `NFR14.1` (cicd stages: Spotless), `NFR15.2` (the app image holds only the bundled fonts) and `NFR16.2` (no paid tool) to its `upstream_ids` and `coverage`, each `OK` with its cicd stage or the release-tool list as target.
- [x] Tests after: none; the orchestrator checks the new file and the changed documents against security-design S8.

### Step 12: Code summary, traceability and source manifest

- [x] Write `code-summary.md` (what was built, by module; how to run U7's tests, the packaging task and a release; the test counts of the final green build per module; tests not executed in this stage, with the reason: the packaging task, the release workflow and the screen on a real screen are checked by David in Step 13) and `traceability.json` (from `aidlc engine sensor-traceability --stage code-generation`), and `source-manifest.json` listing every source path this Unit created, changed or deleted (including the deleted `FakeReleaseChecker.java` and `FakeReleaseCheckerTest.java`, `gradle.properties`, the root `build.gradle.kts`, `.github/workflows/release.yml` and `docs/release-checklist.md`).
- [x] Check that no new or changed file has a line that is only a backslash followed by the digit one.

### Step 13: David's walk-through, the hand-run packaging check and the first release (David runs these himself; NFR4.1, NFR4.2, NFR8.1, NFR13.3, NFR17.1; review R-03; bolt-plan B7 demo)

- [x] Before the first tag (R-03): on the Mac, run `./gradlew :app:packageRelease`, unzip `app/build/release/AutoPPT-1.0.0-macos-arm64.zip` into a new folder, open `AutoPPT.app` (with the first-open steps of its "README.txt"), see "Version 1.0.0" on the start-up screen and the app open as usual, and look at the folder: the app and "README.txt". Replace an installed copy with it and find the service and settings kept.
- [x] The first release: push `v1.0.0`, see the release workflow make a draft with three zips, work through `docs/release-checklist.md` (one real PPT made in Google Drive included), and publish it by hand.
- [x] The walk-through of the new screen, after 1.0.0 is published: run `./gradlew :app:run -Pversion=0.9.0`; see "A new version of AutoPPT is available (1.0.0)" with Download and Continue; press Download and see the browser download this computer's zip and the next-step line appear while the screen stays; press Continue and see start-up carry on; on a second start, press Escape and see the same; check the screen by keyboard alone (Tab, Space, Enter, Escape) and its contrast in the light and dark themes. Start the published 1.0.0 and see no prompt.
- [x] Feedback 1 (2027-01-01), David: "can we make it so that any [un]necessary files get hidden in the build? This way there's less clutter for the user. Also rename the \"Read me first.txt\" file to \"README.txt\" per regular conventions". Each zip now holds only the app and `README.txt`: `licences.txt` goes into jpackage's input and sits inside the app (`Contents/app/` on a Mac, `app\` on Windows), and the top-level copy of the Java runtime's `legal` folder is dropped, since the runtime inside the app keeps its own. The guide, the next-step line after Download, its test, `docs/release-checklist.md` and the U7 design documents use "README.txt". Code review R-01 (GUST off the allowed list) and R-03 (no `draft` or `prerelease` read) are folded into `security-design.md` and `security-requirements.md`. Each changed document was archived first to `archive/2027-01-01-u7-packaging-code-generation-step-13-feedback-1/`.
- [x] Walk-through approved (2027-01-01), David: "All checks pass, approve the walk-through". He opened the Apple Silicon zip and, on Windows, set the app up for the first time and made a slide with it; v1.0.0 is published as the latest release (draft rebuilt after feedback 1; the `macos-15` jobs were re-run after GitHub had no runner free); `./gradlew :app:run -Pversion=0.9.0` showed the new-version screen and Download fetched the Apple Silicon zip.

## Story-to-step traceability

| Story | Steps |
|---|---|
| US1.1 (start-up screen) | 5, 6 |
| US16.1 (zips, guide) | 7, 8, 9, 10, 11, 13 |
| US16.2 (hear about a new version) | 1, 2, 3, 4, 5, 6, 13 |
| US18.9 (draft releases) | 7, 10, 11, 13 |
| US15.4 (plain words) | 6, 9, 11 |
