# Unit Test Instructions: u7-packaging

Unit U7 `u7-packaging` (kind `packaging`). These instructions cover U7's tests only. They follow the Testing Contract in `code-generation-plan.md`: test-first for `Platform` and `ReleaseChoice` in `core`; test-after for `ReleaseChecker`, `Startup`, the start-up screen's view model, `AppInfo` and the wording search over the guides (U7 NFR Requirements NFR13.1, NFR Design S7). Standard strategy: 5 to 8 tests per component. The packaging task and the release workflow are not unit-tested; David checks them by hand (plan Step 13).

## Test framework setup

| Part | Setup |
|---|---|
| Runner | JUnit Jupiter (as pinned in `gradle/libs.versions.toml`) on the JUnit Platform, through Gradle's `test` task in each module. Already in place from U2; no bootstrap needed |
| Assertions | AssertJ |
| HTTP | WireMock in-process in `library` (already a test dependency there), for `ReleaseCheckerTest` (Step 4) |
| Fakes | The hand-written fakes in `core`'s `testFixtures`: `ScriptedReleaseChecker` (changed in Step 5), `FakeConnectivityProbe`, `FakeLibrarySync`; no mocking library |
| Headless | `app` tests run with `java.awt.headless=true` and log into the build folder; no U7 test opens a window |
| Unit filter | U7's tests are selected by their exact test classes with Gradle's `--tests` option (below). There is no U7 test tag |
| Java | A Java 21 toolchain, provisioned by Gradle |

## Where Gradle runs

Gradle runs **only** in the scratch copy `/Users/david/Documents/AutoPPT-u3-scratch`, never in the project folder. The U5 scratch copy was deleted; the orchestrator recreates it before the first build. The scratch copy is synced from the project **one operation at a time**: each sync is its own command, run on its own, and each Gradle command is its own command, run on its own after the sync. Sync again before every Gradle command:

```
rsync -ac --delete --exclude .git --exclude aidlc --exclude .kiro --exclude .vscode --exclude build --exclude .gradle --exclude '*/build' /Users/david/Documents/AutoPPT/ /Users/david/Documents/AutoPPT-u3-scratch/
```

Then, from `/Users/david/Documents/AutoPPT-u3-scratch`, run one Gradle command, always with `--no-daemon`. After a formatting failure, `./gradlew spotlessApply --no-daemon` in the scratch copy rewrites the files; copy each changed file back to the project, then sync again. After a `--write-locks` run (Step 8, only if the licence plugin changes the locks), copy `app/gradle.lockfile` back to the project the same way. Run `./gradlew --stop` on its own afterwards.

## How to run THIS UNIT's tests

U7's test classes, by module (each exists from the step that writes it; a `--tests` filter that matches no class fails the run, so name only classes that exist at that point):

| Module | Test classes |
|---|---|
| `core` | `autoppt.core.update.PlatformTest` (Step 2); `autoppt.core.update.ReleaseChoiceTest` (Step 3); `autoppt.core.startup.StartupTest` (Step 5; existing, extended) |
| `google` | `autoppt.google.HttpsConnectivityProbeTest` (Step 1; existing, unchanged) |
| `library` | `autoppt.library.ReleaseCheckerTest` (Step 4) |
| `app` | `autoppt.app.startup.StartupViewModelTest` (Step 6; existing, extended); `autoppt.app.AppInfoTest` (Step 7); `autoppt.app.ui.WordingTest` (Steps 6 and 9; existing, extended) |

1. Step 2's test; run once before the first test-first cycle to confirm the command works (its first run is the expected failing run):

   ```
   ./gradlew :core:test --no-daemon --tests 'autoppt.core.update.PlatformTest'
   ```

2. U7's `core` tests, from Step 5 on (before then, name only the classes that exist; the first run of each test-first cycle is the expected failing run):

   ```
   ./gradlew :core:test --no-daemon --tests 'autoppt.core.update.*' --tests 'autoppt.core.startup.StartupTest'
   ```

3. U7's `google` and `library` tests, from Step 4 on:

   ```
   ./gradlew :google:test :library:test --no-daemon --tests 'autoppt.google.HttpsConnectivityProbeTest' --tests 'autoppt.library.ReleaseCheckerTest'
   ```

4. U7's `app` tests, from Step 9 on:

   ```
   ./gradlew :app:test --no-daemon --tests 'autoppt.app.startup.StartupViewModelTest' --tests 'autoppt.app.AppInfoTest' --tests 'autoppt.app.ui.WordingTest'
   ```

5. The coverage floor, as its own command with nothing after it (see Expected coverage targets):

   ```
   ./gradlew :core:test :core:jacocoTestCoverageVerification --no-daemon
   ```

6. The end-of-step check. Each plan step ends with the full build green, run as its own command (the recorded Construction Verification Command, the same command CI runs; from Step 8 it includes the licence check):

   ```
   ./gradlew build --no-daemon
   ```

## Expected coverage targets

- `core`: at least 80% line coverage (team.md, NFR13.1, the `mvp` floor), which now includes `Platform`, `ReleaseChoice`, `StartupTimeLimit` and the `Startup` change. The floor covers all of `core`, so **Build and Test checks it on the full suite** with command 5. A U7 run that fails only on this threshold, with every selected test passing, is recorded with U7's test results and is not a failed test. The threshold is never lowered to make a run pass. Every plan step still keeps the full `./gradlew build` (command 6), which includes this floor, green.
- `google`, `library`, `app`: no floor (team.md).

## Tests by component

| Module | Component | Tests | Order |
|---|---|---|---|
| `core` | `Platform` | about 6 | Test-first |
| `core` | `ReleaseChoice` | about 8 | Test-first |
| `core` | `Startup` (new version, continue, a timed-out check) | about 4 | Test-after, fakes |
| `library` | `ReleaseChecker` | 3 | Test-after, WireMock |
| `app` | `StartupViewModel` (the new-version phase) | about 4 | Test-after, fakes |
| `app` | `AppInfo` | about 2 | Test-after |
| `app` | `WordingTest` (the new texts and the three guides) | about 2 | Test-after |

Integration tests at the key boundaries: `ReleaseChecker` against recorded release replies in WireMock, `Startup` against the scripted fakes, and the start-up view model against `Startup` with fakes.

## Mocking and stubbing guidance

- Use the fakes and WireMock; never call the real release address (NFR10.1, NFR13.2). A test run with the network blocked must pass.
- `ReleaseCheckerTest` answers with a release JSON written in the test (`tag_name`, assets with `name` and `browser_download_url`), and checks the request's headers (no `Authorization`) and the one log line.
- No test waits out a time limit (NFR13): a timeout is a scripted `TimedOut` failure.
- `ReleaseChecker` takes the address and the platform in a package-private constructor, so tests choose this computer's platform instead of the one running the test.
- Never write a test that passes whatever the code does.

## Test data management

| Data | Where |
|---|---|
| Release replies | Written in each `ReleaseCheckerTest` case |
| Versions, tags and asset names | Literals in `PlatformTest` and `ReleaseChoiceTest` |
| Start-up data | The scripted fakes in `testFixtures` |
| The three guides | `app/src/release/guides/`, read by `WordingTest` |
| Log folders | The build folder, as set in `app/build.gradle.kts` |
