# Unit Test Instructions: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). These instructions cover U2's tests only. They follow the Testing Contract in `code-generation-plan.md`: test-first for the paginator and other pure logic in `core`, test-after everywhere else; Standard strategy (5 to 8 tests per component, plus integration tests at the key boundaries).

## Test framework setup

| Part | Setup |
|---|---|
| Runner | JUnit 5 (Jupiter) on the JUnit Platform, through Gradle's `test` task in each module |
| Assertions | AssertJ |
| HTTP | WireMock, in-process, started by each adapter test class on a random port; no separate server |
| Fakes | Hand-written fakes of every port in `core`'s `testFixtures` source set, shared with `google`, `esv`, `library` and `app`; no mocking library |
| Time | The scaled `TimeLimits` factory and a fake `Sleeper` and clock, all in `testFixtures` only (NFR2.10) |
| Threads | A calling-thread `BackgroundWork` fake for view-model tests, so no Swing or real threads are needed |
| Unit filter | Every U2 test class carries `@U2` (a JUnit `@Tag("u2")` meta-annotation in `core`'s `testFixtures`). The build option `-PincludeTags=u2` makes each `test` task run only tagged tests |
| Java | A Java 21 toolchain, provisioned by Gradle on the first run (network needed once) |

## How to run THIS UNIT's tests

Run from the repository root, `/Users/david/Documents/AutoPPT`.

1. U2's tests in every module (runnable from Step 2 of the plan, before the first test-first step):

   ```
   ./gradlew test -PincludeTags=u2
   ```

2. One module's U2 tests, for example while working on `core`:

   ```
   ./gradlew :core:test -PincludeTags=u2
   ```

3. One test class, for example the paginator:

   ```
   ./gradlew :core:test -PincludeTags=u2 --tests 'autoppt.core.layout.PaginatorTest'
   ```

4. The coverage floor, as its own command with nothing after it (see Expected coverage targets). It runs `core`'s tests first, because on a clean checkout the verification task alone has no coverage data and is skipped:

   ```
   ./gradlew :core:test :core:jacocoTestCoverageVerification
   ```

System-specific tests (POSIX permissions on macOS) carry JUnit's `@EnabledOnOs` and are skipped on other systems; CI runs each on its own runner. The Windows ACL tests were removed with S10 (Changed 2026-12-06, S10).

## Expected coverage targets

- `core`: at least 80% line coverage (team.md, NFR13.1, the `mvp` floor). The floor is project-wide for `core`, so **Build and Test checks it on the full suite** of the assembled project with command 4. A U2 run that fails only on this threshold, with every selected test passing, is recorded with U2's test results and is not a failed test. The threshold is never lowered to make a run pass.
- `google`, `esv`, `library`, `app`: no floor (team.md). Every adapter error mapping in contract C11 still has a test.

## Tests by component (Standard: 5 to 8 each, up to 12 for the adapters the 2026-12-05 reviews widened)

| Module | Components and tests | Order |
|---|---|---|
| `core` | `TimeLimits` 5, `RetryPolicy` 8, `TextMeasurer` 5, `Paginator` 8, `PassageLayout` 8, `Redactor` 8, `SafeThrowableFormatter` 8, `SchemaVersionReader` 7, `Configuration` 8, `Startup` 8, `MakeSlidesRun` 8 | Test-first |
| `core` | port fakes 6, `PrivateFiles` and `PlatformPermissions` 8, `SecretStore` 7, `SetupService` 8, `UserSettings` 5, caches 6, AutoPPTData files parse 2 | Test-after |
| `core`, Step 5a (added 2026-12-05, design reviews) | `WritePacer` 5, `RetryPolicy` 3 more (no-hint `RateLimited` waits 10/20/40 s), `MakeSlidesRun` 3 more (`clearNotes` after the copy, pacing) | Test-first |
| `core`, Step 5a (added 2026-12-05, design reviews) | ports, types and fakes 4 (`cancelSignIn`, `MISSING_ACCESS`, `clearNotes`, `fullDownloadNeeded`, `Hymn.extraFrontMatter`), `PlatformPermissions` and `PrivateFiles` 2 more (`OwnerOnlyResult`), `FileSecretStore` 2 more and `UserSettings` 2 more (unknown keys and `schemaVersion` kept), `Startup` 2 more (`fullDownloadNeeded` to S1d) | Test-after |
| `google` | `JdkHttpTransport` 6 (replaces `LimitedHttpTransport`, changed 2026-12-05, S-03), `GoogleAuth` 11 (Cancel, granted-scope check, rejected client; changed 2026-12-05), `HttpsConnectivityProbe` 5, `TemplateReader` 7, `SlideWriter` 11 (`clearNotes`, derived object ids, scoped `replaceAllText`, `updateSlidesPosition`, insufficient-scope 403; changed 2026-12-05), deadline helper 5 | Test-after, WireMock |
| `esv` | `EsvClient` 8 | Test-after, WireMock |
| `library` | `LibrarySync` 14 (staged refresh of at most 20 files, `fullDownloadNeeded`, the tarball download by commit SHA and its redirect rule, the 50 MB archive cap, the stripped top-level folder, safe unpacking, the `complete.json.swapping` crash case, unknown front-matter keys; changed 2026-12-05, S-04, S-05, A-02, A-07, P-5, N-2 to N-4), `FakeReleaseChecker` 2 | Test-after, WireMock |
| `app` | logging set-up 8 (the `Configurator` and an exception whose message holds a secret; changed 2026-12-05, S-06), `SingleInstanceGuard` 5, `BackgroundWork` and `ConnectionMonitor` 7, `StartupViewModel` 8, `WizardViewModel` 8, `CoverViewModel` 8, `SliceViewModel` 8, wording guard 3 | Test-after |
| across modules | source scans: time-limit overrides, single writer of `secrets.json`, trust managers and `http://`, allowed hosts and no `NetHttpTransport` (added 2026-12-05) | Test-after |

Each component's tests cover the happy path and at least two failure or edge cases. Integration tests at the key boundaries: each adapter against WireMock replies that follow C11 (each error reply and its kind, a reply delayed just past and just under each scaled limit, a dribbled body over twice the limit, an 11 MB reply), start-up end to end against fakes (under 1 s, NFR2.3), and the one-row run end to end against fakes.

## Mocking and stubbing guidance

- Use the port fakes; never call a real Google, ESV or shared-library service (NFR13.2). A test run with the network blocked must pass.
- Configure a fake by the contract: answer, fail with a given `PortFailure` kind (and wait hint for `RateLimited`), or delay through the fake clock.
- WireMock stubs live next to their test class and follow the C11 tables; no recorded real replies hold secrets or real passage text beyond a short public-domain sample.
- File tests use JUnit's `@TempDir` as the app-data folder through an injected `AppDataLocation`; no test touches the real app-data folder.
- Never write a test that passes whatever the code does.

## Test data management

| Data | Where |
|---|---|
| Setup files (good, bad, too new, deep, over 1 MB) | `core/src/test/resources/setup/` |
| Configuration and hymn files, including copies of the six AutoPPTData files | `core/src/test/resources/autopptdata/` and `library/src/test/resources/` |
| WireMock stubs | `src/test/resources/wiremock/` in `google`, `esv` and `library` |
| Known secrets for redaction tests | Made up in each test (for example `test-secret-123`); never a real key |
| The bundled font | `core/src/main/resources/fonts/` (the layout tests measure with it) |
