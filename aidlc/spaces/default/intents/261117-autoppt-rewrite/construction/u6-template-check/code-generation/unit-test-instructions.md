# Unit Test Instructions: u6-template-check

Unit U6 `u6-template-check` (kind `library`). These instructions cover U6's tests only. They follow the Testing Contract in `code-generation-plan.md`: test-first for `KindNeeds` and `TemplateChecker` in `core`; test-after for the model additions, the reader additions, the log file name and the `app` program (U6 NFR Requirements NFR13.1). Standard strategy: 5 to 8 tests per component.

## Test framework setup

| Part | Setup |
|---|---|
| Runner | JUnit Jupiter (as pinned in `gradle/libs.versions.toml`) on the JUnit Platform, through Gradle's `test` task in each module. Already in place from U2; U6 adds no library and no runner configuration |
| Assertions | AssertJ |
| HTTP | WireMock in-process through U2's `FakeGoogleServer`, for `TemplateReaderTest` (Step 6) |
| Fakes | The hand-written port fakes in `core`'s `testFixtures` (`FakeGoogleSlides`, extended in Step 2, `FakeGoogleAuth` and the rest); no mocking library |
| Files | JUnit `@TempDir` for the temporary app-data folder of `CheckTemplateFilesTest` and every log folder |
| Headless | `app` tests run with `java.awt.headless=true` and log into the build folder (`app/build.gradle.kts`); no U6 test opens a window or writes the user's app-data folder |
| Unit filter | U6's tests are selected by their exact test classes with Gradle's `--tests` option (below). There is no U6 test tag |
| Java | A Java 21 toolchain, provisioned by Gradle |

## Where Gradle runs

Gradle runs **only** in the scratch copy `/Users/david/Documents/AutoPPT-u3-scratch`, never in the project folder. The scratch copy is synced from the project **one operation at a time**: each sync is its own command, run on its own, and each Gradle command is its own command, run on its own after the sync. Sync again before every Gradle command:

```
rsync -ac --delete --exclude .git --exclude aidlc --exclude .kiro --exclude .vscode --exclude build --exclude .gradle --exclude '*/build' /Users/david/Documents/AutoPPT/ /Users/david/Documents/AutoPPT-u3-scratch/
```

Then, from `/Users/david/Documents/AutoPPT-u3-scratch`, run one Gradle command, always with `--no-daemon`. After a formatting failure, `./gradlew spotlessApply --no-daemon` in the scratch copy rewrites the files; copy each changed file back to the project, then sync again. Run `./gradlew --stop` on its own afterwards.

## How to run THIS UNIT's tests

U6's test classes, by module (each exists from the step that writes it; a `--tests` filter that matches no class fails the run, so name only classes that exist at that point):

| Module | Test classes |
|---|---|
| `core` | `autoppt.core.model.TemplateSlideTest`, `autoppt.core.cache.TemplateInfoCacheTest` (Step 2); `autoppt.core.layout.KindNeedsTest` (Step 3); `autoppt.core.check.TemplateCheckerTest` (Steps 4 and 5) |
| `google` | `autoppt.google.TemplateReaderTest` (Step 6; existing, extended) |
| `app` | `autoppt.app.log.LoggingTest` (Step 7; existing, extended); `autoppt.app.check.CheckReportPrinterTest`, `autoppt.app.check.CheckTemplateMainTest`, `autoppt.app.check.CheckTemplateFilesTest` (Step 8) |

1. Step 2's tests; run once before the first test-first cycle to confirm the command works:

   ```
   ./gradlew :core:test --no-daemon --tests 'autoppt.core.model.TemplateSlideTest' --tests 'autoppt.core.cache.TemplateInfoCacheTest'
   ```

2. U6's `core` tests, from Step 3 on (the first run of each test-first cycle is the expected failing run):

   ```
   ./gradlew :core:test --no-daemon --tests 'autoppt.core.model.TemplateSlideTest' --tests 'autoppt.core.cache.TemplateInfoCacheTest' --tests 'autoppt.core.layout.KindNeedsTest' --tests 'autoppt.core.check.TemplateCheckerTest'
   ```

   (Before Step 4 exists, leave out `TemplateCheckerTest`.)

3. U6's tests in every module, once all of them exist (from Step 8 on):

   ```
   ./gradlew :core:test --tests 'autoppt.core.model.TemplateSlideTest' --tests 'autoppt.core.cache.TemplateInfoCacheTest' --tests 'autoppt.core.layout.KindNeedsTest' --tests 'autoppt.core.check.TemplateCheckerTest' :google:test --tests 'autoppt.google.TemplateReaderTest' :app:test --tests 'autoppt.app.log.LoggingTest' --tests 'autoppt.app.check.*' --no-daemon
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

- `core`: at least 80% line coverage (team.md, NFR13.1, the `mvp` floor), which now includes `KindNeeds` and `TemplateChecker`. The floor covers all of `core`, so **Build and Test checks it on the full suite** with command 4. A U6 run that fails only on this threshold, with every selected test passing, is recorded with U6's test results and is not a failed test. The threshold is never lowered to make a run pass. Every plan step still keeps the full `./gradlew build` (command 5), which includes this floor, green.
- `google`, `app`: no floor (team.md).

## Tests by component

| Module | Component | Tests | Order |
|---|---|---|---|
| `core` | `Placeholder`, `TemplateSlide` defaults; `TemplateInfoCache.viewersMayCopy` | about 3 | Test-after |
| `core` | `KindNeeds` | about 6 | Test-first |
| `core` | `TemplateChecker` (tags and placeholders, Step 4) | about 10 | Test-first |
| `core` | `TemplateChecker` (fonts, settings, sharing, report order, Step 5) | about 8 | Test-first |
| `google` | `TemplateReader.viewersMayCopy`, `PresentationReading` anchor and table cells | about 6 | Test-after, WireMock |
| `app` | `AutoPptLogConfigurator` file name | 3 | Test-after |
| `app` | `CheckReportPrinter` | about 5 | Test-after |
| `app` | `CheckTemplateMain` (run order, exit codes, no secret or slide text) | about 6 | Test-after, fakes |
| `app` | `CheckTemplateFilesTest` (the app's files left alone) | 1 | Test-after, real file stores |

Integration tests at the key boundaries: the reader against recorded Slides and Drive requests (`TemplateReaderTest`), and the program against the fakes and a temporary app-data folder with the real file stores (`CheckTemplateMainTest`, `CheckTemplateFilesTest`).

## Mocking and stubbing guidance

- Use the port fakes and WireMock; never call a real Google service (NFR10.1, NFR13.1). A test run with the network blocked must pass.
- `CheckTemplateMainTest` calls the program's `run(...)` method and checks the exit code it returns; no test calls `System.exit`.
- Known secret values for the redaction tests are made up in the test (for example `test-secret-abc`); never read a real `secrets.json` or setup file.
- Never write a test that passes whatever the code does.

## Test data management

| Data | Where |
|---|---|
| Copies of the AutoPPTData configuration files | `core/src/test/resources/autopptdata/config/` (existing, read only by U6's tests); AutoPPTData itself is not edited |
| Fake templates | Built in each test with `FakeGoogleSlides` and the model constructors |
| App-data and log folders | A JUnit `@TempDir` per test |
| Recorded Slides and Drive replies | Written in each `TemplateReaderTest` case |
