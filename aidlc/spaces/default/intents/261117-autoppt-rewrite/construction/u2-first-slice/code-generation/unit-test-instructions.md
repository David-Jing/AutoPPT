# Unit Test Instructions: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). These instructions cover U2's tests only, as the suite stands after the simplification (Changed 2026-12-07, review R-01). They follow the Testing Contract in `code-generation-plan.md`: test-first for the paginator and other pure logic in `core`, test-after everywhere else; Standard strategy.

The suite has 370 tests: `core` 187, `google` 56, `esv` 20, `library` 25 and `app` 82. There are no timing tests, no scaled time-limit factory, no cross-module source scans and no speed tests; each network call has only an ordinary timeout set as a plain constant, checked by code review (NFR2.4).

## Test framework setup

| Part | Setup |
|---|---|
| Runner | JUnit 5 (Jupiter) on the JUnit Platform, through Gradle's `test` task in each module |
| Assertions | AssertJ |
| HTTP | WireMock, in-process, started by each adapter test class on a random port; no separate server. The stubs are written in the test classes themselves; there is no `wiremock/` resource folder |
| Fakes | Hand-written fakes of the ports in `core`'s `testFixtures` source set (`FakeBibleSource`, `FakeConnectivityProbe`, `FakeGoogleAuth`, `FakeGoogleSlides`, `FakeLibrarySync`, `ScriptedReleaseChecker`, `FakeHymnStore`, `FakeSlidesCleaner`, with `FailureScript`, `RecordingRunListener`, `ConfigFiles` and `CountingPrivateFiles`), shared with `google`, `esv`, `library` and `app`; no mocking library. Only the two test servers have a test of their own (`FakeGoogleServerTest`, `FakeReleaseCheckerTest`); the tests that use the other fakes cover them |
| Time | A fake `Sleeper` and clock where a test needs one (`RetryOnce`, `ConnectionMonitor`); no real waiting |
| Threads | A `TestUiThread` and the real `VirtualThreadBackgroundWork` in the `app` tests that check work stays off the UI thread; most view-model tests use a calling-thread `BackgroundWork` |
| Unit filter | Every U2 test class carries `@U2` (a JUnit `@Tag("u2")` meta-annotation in `core`'s `testFixtures`). The build option `-PincludeTags=u2` makes each `test` task run only tagged tests |
| Java | A Java 21 toolchain, provisioned by Gradle on the first run (network needed once) |

## How to run THIS UNIT's tests

Build in a scratch copy of the project, never in the project folder, so Gradle writes its build output outside it. Make the copy once, and repeat the copy before each run so it matches the project (`SCRATCH` is any folder outside the project):

```
rsync -ac --delete --exclude .git --exclude aidlc --exclude .kiro --exclude .vscode --exclude build --exclude .gradle --exclude '*/build' /Users/david/Documents/AutoPPT/ "$SCRATCH/"
```

Then run from `$SCRATCH`, always with `--no-daemon`. The commands are:

1. The whole build, which checks formatting (Spotless), compiles and runs every module's tests (and, through `check`, the `core` coverage floor):

   ```
   ./gradlew build --no-daemon
   ```

2. U2's tests in every module:

   ```
   ./gradlew test -PincludeTags=u2 --no-daemon
   ```

3. One module's tests, for example while working on `core`:

   ```
   ./gradlew :core:test -PincludeTags=u2 --no-daemon
   ```

4. One test class, for example the paginator:

   ```
   ./gradlew :core:test -PincludeTags=u2 --no-daemon --tests 'autoppt.core.layout.PaginatorTest'
   ```

5. The coverage floor, as its own command with nothing after it (see Expected coverage targets). It runs `core`'s tests first, because on a clean checkout the verification task alone has no coverage data and is skipped:

   ```
   ./gradlew :core:test :core:jacocoTestCoverageVerification --no-daemon
   ```

After a formatting failure, `./gradlew spotlessApply --no-daemon` in the scratch copy rewrites the files; copy the changed files back to the project.

System-specific tests (POSIX permissions on macOS) carry JUnit's `@EnabledOnOs` or an assumption (`PrivateFilesTest`, `DevConfigFolderTest`, `SingleInstanceGuardTest`, `StartupOrderTest`, `LoggingTest`) and are skipped on other systems; CI runs each on its own runner. There are no Windows ACL tests (removed with S10); on Windows the app keeps the profile's normal permissions.

## Expected coverage targets

- `core`: at least 80% line coverage (team.md, NFR13.1, the `mvp` floor). The floor is project-wide for `core`, so **Build and Test checks it on the full suite** of the assembled project with command 5. It stood at 90.9% after the simplification. A U2 run that fails only on this threshold, with every selected test passing, is recorded with U2's test results and is not a failed test. The threshold is never lowered to make a run pass.
- `google`, `esv`, `library`, `app`: no floor (team.md). Every adapter error mapping in contract C11 still has a test.

## Tests by component

Counts are the `@Test` methods at HEAD. Each component's tests cover the happy path and at least two failure or edge cases.

| Module | Components and tests | Order |
|---|---|---|
| `core` | layout and logic: `TextMeasurer` 8, `Paginator` 8, `PassageLayout` 26, `RetryOnce` 6, `LogRef` 10, `Redactor` 7, `SafeThrowableFormatter` 8, `SchemaVersionReader` 9, `Configuration` 14, `Startup` 9, `MakeSlidesRun` 30 | Test-first |
| `core` | files and setup: `PrivateFiles` and `PlatformPermissions` 9, `FileSecretStore` 11, `UserSettings` 6, `SetupService` 8, the caches 7, `DevConfigFolder` 9, AutoPPTData files parse 2 | Test-after |
| `google` | `GoogleAuth` 13 (PKCE, state, scopes, Cancel, the granted-scope check, a rejected client), `LoopbackReceiver` 2, `HttpsConnectivityProbe` 6, `TemplateReader` 18 (including font, size, bold and line-spacing inheritance), `SlideWriter` 13, the fake Google server 2, the Guice wiring 2 | Test-after, WireMock |
| `esv` | `EsvClient` 20 (request, key check, whole-call timeout, passage ranges and chapter starts, Psalm 119 headings, call log line) | Test-after, WireMock |
| `library` | `LibrarySync` 19 (per-file refresh, the full download by commit SHA, staging and the `complete.json` marker, skipped and too-new files, unknown front-matter keys), `ArchiveExtractor` 4, `FakeReleaseChecker` 2 | Test-after, WireMock |
| `app` | start-up order 3, logging set-up 8, `SingleInstanceGuard` 5, `BackgroundWork` 4, `ConnectionMonitor` 6, `StartupViewModel` 10, `WizardViewModel` 12, `CoverViewModel` 10, `SliceViewModel` 15, wording guard 3, panels and layout 2, module wiring 2, `PortCallsOffUiThreadTest` 2 (the guard check and one slice-window flow) | Test-after |

Integration tests at the key boundaries: each adapter against WireMock replies that follow C11 (each error reply and its kind), the one-row run end to end against fakes (`MakeSlidesRunTest`), and the slice-window flow on real background threads in `PortCallsOffUiThreadTest`. There is no start-up timing test.

## Mocking and stubbing guidance

- Use the port fakes; never call a real Google, ESV or shared-library service (NFR13.2). A test run with the network blocked must pass.
- Configure a fake by the contract: answer, or fail with a given `PortFailure` kind (and wait hint for `RateLimited`) through its `FailureScript`.
- WireMock stubs live in their test class and follow the C11 tables; no recorded real replies hold secrets or real passage text beyond a short public-domain sample.
- File tests use JUnit's `@TempDir` as the app-data folder through an injected `AppDataLocation`; no test touches the real app-data folder.
- Never write a test that passes whatever the code does.

## Test data management

| Data | Where |
|---|---|
| Setup files, configuration and hymn files, `secrets.json` and `settings.json` | Written into `@TempDir` by each test from strings in the test class or from `core`'s `ConfigFiles` fixture; there is no `setup/` resource folder |
| Copies of the AutoPPTData configuration files (`app.yaml`, `slide-types.yaml`, `layout.yaml`, `fonts.yaml`, `presets/normal.yaml`) | `core/src/test/resources/autopptdata/config/`, parsed by `AutoPptDataFilesTest` and `ConfigurationTest` |
| WireMock stubs | In the test classes of `google`, `esv` and `library`; there is no `wiremock/` resource folder |
| Known secrets for redaction tests | Made up in each test (for example `test-secret-123`); never a real key |
| The bundled font | `core/src/main/resources/fonts/` (the layout tests measure with it) |
