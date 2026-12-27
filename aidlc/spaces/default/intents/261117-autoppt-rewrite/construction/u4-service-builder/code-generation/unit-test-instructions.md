# Unit Test Instructions: u4-service-builder

Unit U4 `u4-service-builder` (kind `ui`). These instructions cover U4's tests only. They follow the Testing Contract in `code-generation-plan.md`: test-first for `ServiceBuilder`, the new `MakeSlidesRun` rules, `ErrorModel` and the pure configuration and title checks in `core`; test-after for `UserSettings`, `ServiceStore`, `SlidesCleaner` and the `app` view models (U4 NFR Requirements Q2 A). Standard strategy: 5 to 8 tests per component.

## Test framework setup

| Part | Setup |
|---|---|
| Runner | JUnit Jupiter (as pinned in `gradle/libs.versions.toml`) on the JUnit Platform, through Gradle's `test` task in each module. Already in place from U2; U4 adds no library and no runner configuration |
| Assertions | AssertJ |
| HTTP | WireMock in-process through U2's `FakeGoogleServer`, for `SlidesCleanerTest` (Step 6) |
| Fakes | The hand-written port fakes in `core`'s `testFixtures` (`FakeSlidesCleaner`, `FakeBibleSource`, `FakeGoogleSlides`, `FakeLibrarySync`, `FakeGoogleAuth`, `RecordingRunListener`, `ConfigFiles` and the rest), plus the new in-memory `FakeServiceStore` (Step 12); no mocking library |
| Threads | `app` tests use U2's `CallingThreadBackgroundWork` and `TestUiThread`; the guard test uses `UiThreadGuard` |
| Time | A fixed `java.time.Clock` for `ServiceDates` and the past-date line; a fake `MonotonicClock` for the run's time line |
| Headless | `app` tests run with `java.awt.headless=true` (`app/build.gradle.kts`); no U4 test opens a window |
| Unit filter | U4's tests are selected by their exact test classes with Gradle's `--tests` option (below). There is no U4 test tag |
| Java | A Java 21 toolchain, provisioned by Gradle |

## Where Gradle runs

Gradle runs **only** in the scratch copy `/Users/david/Documents/AutoPPT-u3-scratch`, never in the project folder. The scratch copy is synced from the project **one operation at a time**: each sync is its own command, run on its own, and each Gradle command is its own command, run on its own after the sync. Sync again before every Gradle command, so the scratch copy matches the project:

```
rsync -ac --delete --exclude .git --exclude aidlc --exclude .kiro --exclude .vscode --exclude build --exclude .gradle --exclude '*/build' /Users/david/Documents/AutoPPT/ /Users/david/Documents/AutoPPT-u3-scratch/
```

Then, from `/Users/david/Documents/AutoPPT-u3-scratch`, run one Gradle command, always with `--no-daemon`. After a formatting failure, `./gradlew spotlessApply --no-daemon` in the scratch copy rewrites the files; copy each changed file back to the project, then sync again.

## How to run THIS UNIT's tests

U4's test classes, by module (each exists from the step that writes it; a `--tests` filter that matches no class fails the run, so name only classes that exist at that point):

| Module | Test classes |
|---|---|
| `core` | `autoppt.core.config.PreU4ConfigurationTest`, `autoppt.core.config.ConfigurationTest`, `autoppt.core.config.SettingsCheckTest`, `autoppt.core.config.AutoPptDataFilesTest` (Step 1); `autoppt.core.config.EditorKindTest`, `autoppt.core.layout.TitlesTest`, `autoppt.core.layout.SimpleSlideLayoutTest` (Step 2); `autoppt.core.run.MakeSlidesRunTest` (Steps 2 to 4 and 7); `autoppt.core.settings.UserSettingsTest` (Step 5); `autoppt.core.errors.ErrorModelTest` (Step 8); `autoppt.core.service.ServiceBuilderTest` (Steps 9 to 11); `autoppt.core.service.ServiceStoreTest` (Step 12); `autoppt.core.layout.PassageLayoutTest`, `autoppt.core.layout.HymnLayoutTest`, `autoppt.core.layout.TextBlockLayoutTest` (passage layout feedback 32 to 34; Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 34: they were not listed) |
| `google` | `autoppt.google.SlidesCleanerTest` (Step 6) |
| `app` | `autoppt.app.AppModuleTest` (Steps 4, 6, 18); `autoppt.app.main.MainWindowViewModelTest` (Steps 13, 14); `autoppt.app.run.ProgressViewModelTest` (Step 14); `autoppt.app.settings.SettingsViewModelTest`, `autoppt.app.error.ErrorViewModelTest`, `autoppt.app.editor.LinkAddressTest`, `autoppt.app.editor.TextMarkersTest`, `autoppt.app.editor.TextWarningTest`, `autoppt.app.editor.ScheduleRolesViewModelTest` (Step 15); `autoppt.app.main.CloseOrderTest`, `autoppt.app.work.PortCallsOffUiThreadTest`, `autoppt.app.startup.StartupViewModelTest`, `autoppt.app.log.LoggingTest` (Step 18); `autoppt.app.ui.WordingTest` (covers the new keys from Step 3 on) |

1. The first test-first cycle, Step 1 (its first run is the expected failing run):

   ```
   ./gradlew :core:test --no-daemon --tests 'autoppt.core.config.PreU4ConfigurationTest' --tests 'autoppt.core.config.SettingsCheckTest' --tests 'autoppt.core.config.ConfigurationTest' --tests 'autoppt.core.config.AutoPptDataFilesTest'
   ```

2. U4's `core` tests, with one `--tests` per `core` class in the table that exists at that point, for example after Step 12:

   ```
   ./gradlew :core:test --no-daemon --tests 'autoppt.core.config.PreU4ConfigurationTest' --tests 'autoppt.core.config.ConfigurationTest' --tests 'autoppt.core.config.SettingsCheckTest' --tests 'autoppt.core.config.AutoPptDataFilesTest' --tests 'autoppt.core.config.EditorKindTest' --tests 'autoppt.core.layout.TitlesTest' --tests 'autoppt.core.layout.SimpleSlideLayoutTest' --tests 'autoppt.core.run.MakeSlidesRunTest' --tests 'autoppt.core.settings.UserSettingsTest' --tests 'autoppt.core.errors.ErrorModelTest' --tests 'autoppt.core.service.ServiceBuilderTest' --tests 'autoppt.core.service.ServiceStoreTest'
   ```

   From passage layout feedback 32 on, add `--tests 'autoppt.core.layout.PassageLayoutTest' --tests 'autoppt.core.layout.HymnLayoutTest' --tests 'autoppt.core.layout.TextBlockLayoutTest'` to this command and to command 3 (Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 34).

3. U4's tests in every module, once all of them exist (from Step 18 on):

   ```
   ./gradlew :core:test --tests 'autoppt.core.config.PreU4ConfigurationTest' --tests 'autoppt.core.config.ConfigurationTest' --tests 'autoppt.core.config.SettingsCheckTest' --tests 'autoppt.core.config.AutoPptDataFilesTest' --tests 'autoppt.core.config.EditorKindTest' --tests 'autoppt.core.layout.TitlesTest' --tests 'autoppt.core.layout.SimpleSlideLayoutTest' --tests 'autoppt.core.run.MakeSlidesRunTest' --tests 'autoppt.core.settings.UserSettingsTest' --tests 'autoppt.core.errors.ErrorModelTest' --tests 'autoppt.core.service.ServiceBuilderTest' --tests 'autoppt.core.service.ServiceStoreTest' :google:test --tests 'autoppt.google.SlidesCleanerTest' :app:test --tests 'autoppt.app.AppModuleTest' --tests 'autoppt.app.main.*' --tests 'autoppt.app.run.ProgressViewModelTest' --tests 'autoppt.app.settings.SettingsViewModelTest' --tests 'autoppt.app.error.ErrorViewModelTest' --tests 'autoppt.app.editor.*' --tests 'autoppt.app.work.PortCallsOffUiThreadTest' --tests 'autoppt.app.startup.StartupViewModelTest' --tests 'autoppt.app.log.LoggingTest' --tests 'autoppt.app.ui.WordingTest' --no-daemon
   ```

4. The coverage floor, as its own command with nothing after it (see Expected coverage targets):

   ```
   ./gradlew :core:test :core:jacocoTestCoverageVerification --no-daemon
   ```

5. The end-of-step check. Each plan step ends with the full build green, run as its own command (the recorded Construction Verification Command, the same command CI runs):

   ```
   ./gradlew build --no-daemon
   ```

## Expected coverage targets

- `core`: at least 80% line coverage (team.md, NFR13.1, the `mvp` floor). The floor covers all of `core`, so **Build and Test checks it on the full suite** with command 4. A U4 run that fails only on this threshold, with every selected test passing, is recorded with U4's test results and is not a failed test. The threshold is never lowered to make a run pass. Every plan step still keeps the full `./gradlew build` (command 5), which includes this floor, green.
- `google`, `app`: no floor (team.md).

## Tests by component

| Module | Component | Tests | Order |
|---|---|---|---|
| `core` | `SlideType`, `Configuration`, `SettingsCheck` (`name`, `numberedItems`), the pre-U4 copy | about 8 | Test-first |
| `core` | `EditorKind`, `Titles`, `SimpleSlideLayout` (the Sermon Header by its editor) | about 8 | Test-first |
| `core` | `MakeSlidesRun` (early Problems; the Trash line, `SupportFacts`, the time line, one run at a time; clean-up) | about 24 beside the existing ones | Test-first |
| `core` | `UserSettings` additions | about 8 | Test-after |
| `core` | `ErrorModel` | about 8 | Test-first |
| `core` | `ServiceBuilder` | about 24 (Steps 9 to 11) | Test-first |
| `core` | `ServiceStore` | about 8 | Test-after |
| `google` | `SlidesCleaner` | about 6 | Test-after, WireMock |
| `app` | `MainWindowViewModel` | about 12 (Steps 13, 14) | Test-after |
| `app` | `ProgressViewModel` | about 8 | Test-after |
| `app` | `SettingsViewModel`, `ErrorViewModel`, `LinkAddress`, `TextMarkers`, `TextWarning`, `ScheduleRolesViewModel` | 5 to 8 each | Test-after |
| `app` | Close order, the rewritten guard tests, wiring, logging | about 8 | Test-after |

Integration tests at the key boundaries: the run against the port fakes (`MakeSlidesRunTest`: early Problems before the settings check, the clean-up order after `markFinished`, the support facts of each stop), `SlidesCleaner` against recorded Drive requests (`SlidesCleanerTest`), and the main window's view model against the fakes and `FakeServiceStore` (`MainWindowViewModelTest`). The log test fills every editor kind with known text and checks that none of it reaches the log (NFR9.2).

## Mocking and stubbing guidance

- Use the port fakes and WireMock; never call a real Google, ESV or shared-library service (NFR10.1, NFR13.2). A test run with the network blocked must pass.
- `FakeSlidesCleaner` already exists (U2); extend it only if a test needs more.
- `app` view-model tests run background work on the calling thread and hold no Swing type, so no window opens.
- Never write a test that passes whatever the code does.

## Test data management

| Data | Where |
|---|---|
| Copies of the AutoPPTData configuration files | `core/src/test/resources/autopptdata/config/`, changed in Step 1 to match "The AutoPPTData changes"; AutoPPTData itself is not edited |
| The fixed pre-U4 `slide-types.yaml` | `core/src/test/resources/autopptdata-pre-u4/config/slide-types.yaml`, copied in Step 1 before any change and never updated (NFR12.2) |
| Service and settings files | Written by each test into a JUnit `@TempDir` |
| Rows, hymns, passages and typed text | Written in each test |

