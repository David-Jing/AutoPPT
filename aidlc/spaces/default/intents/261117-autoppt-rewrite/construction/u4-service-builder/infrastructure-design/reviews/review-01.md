## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25T04:25:27Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u4-service-builder/infrastructure-design/cicd-pipeline.md > U4's tests on the runners > Removed tests | The list of removed tests names only the tests of `SliceWindow`, `SliceViewModel` and `S2Rows`. U2's guard test `app/src/test/java/autoppt/app/work/PortCallsOffUiThreadTest.java` (tagged `@U2`) also imports `autoppt.app.slice.SliceViewModel` and checks that the run and sign-in-again flows call no port on the Swing thread (`theSliceWindowsRunsAndSignInAgainCallNoPortOnTheUiThread`). When the slice classes go, this test stops compiling, so `./gradlew build` fails on all three runners. Deleting it with the others would silently drop the only automated check that slow work stays off the Swing thread (NFR2.1). `StartupViewModelTest` also checks that the slice window opens from a background task. | Add a line saying that `PortCallsOffUiThreadTest` and the slice-window case in `StartupViewModelTest` are rewritten against `MainWindowViewModel` (Make slides and sign-in again) and are not deleted. This is internal and can be fixed from the documents. Operators, app behaviour and developer set-up do not change. | New |
| R-02 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u4-service-builder/infrastructure-design/cicd-pipeline.md > U4's tests on the runners > No real service | The section calls `FakeSlidesCleaner` "new", but it already exists at `core/src/testFixtures/java/autoppt/core/fakes/FakeSlidesCleaner.java` and implements the existing `SlidesCleanerPort` that U2 reserved. Only `SlidesCleaner` in `google` is missing today. `logical-components.md` > Fakes for tests says the same wrong thing. | Say that U4 uses U2's existing `FakeSlidesCleaner`, extending it only if a test needs more. This is internal and can be fixed from the documents. | New |
| R-03 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u4-service-builder/infrastructure-design/infrastructure-specification.md > Infrastructure Services | The table lists Google Drive, the scripture service and local files. It leaves out two outside services that U4 now calls from new places: Google Slides `presentations.get` through `TemplateReaderPort.read` for the schedule roles (`SCHEDULE_ROLES`, once per session), and the shared library through `LibrarySyncPort.refresh` and `firstDownload` (`CHECK_FOR_UPDATES`). The Networking row does name both, so the two parts of the file disagree. | Add a row for Google Slides (U2's client; 30-second read timeout; read once per session) and a row for the shared library (U2's `LibrarySyncPort`; started from Check for updates). This is internal and can be fixed from the documents. | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability (run by the conductor) | PASS: 0 gaps, 0 orphans, 0 invalid targets | All 25 NFR ids from U4's NFR Design are mapped: 16 OK and 9 N/A, each N/A with a reason. |
| Claim checks against the repository (file reads) | Every checked claim holds except the one in the Minor finding about `FakeSlidesCleaner` | `build.yml`: triggers, the three runners, Temurin 21, `./gradlew build`, cancellation of older pull-request runs only, 30 minutes, report upload on failure, `contents: read`, no secrets. `build.gradle.kts`: `lockAllConfigurations`, Spotless with google-java-format, WireMock on every module. `core/build.gradle.kts`: 80% LINE `jacocoTestCoverageVerification` and `checkBundledFonts`, both on `check`. `app/build.gradle.kts`: `java.awt.headless=true` and the `-Ps2Rows` option. `GoogleClients`: 30-second read timeout and no retry handler. `GoogleAuth`: the full `drive` scope, which `files.list` and `files.update` need. `AppDataLocation`: both app-data paths. `PlatformPermissions`: 0600 and 0700. `AutoPptLogConfigurator`: 5 files of 1 MB and the redacting converter. `WordingTest`: scans the app and core `messages.properties`. `MakeSlidesRun`: the existing `run end outcome= how=` line. `aidlc-state.md`: the verification command is `./gradlew build`. ServiceBuilder, ServiceStore, ErrorModel, UserSettings and MakeSlidesRun are all in `core`, so the coverage claim is correct. |

### Summary

The design adds nothing to CI or infrastructure, and nearly every claim about the existing workflow, build files and code is true. Before Code Generation, the pipeline document should say that U2's off-Swing-thread guard test is rewritten against the new main window and not deleted with the slice classes. Without that, the build breaks or the NFR2.1 check is lost.
