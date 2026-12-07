# Code Summary: u2-first-slice

Unit U2, the walking skeleton: start-up and the internet check, the setup-file wizard with Google sign-in, the shared-library download, and one Bible passage row written into a real PPT copied from the template. The code is in `/Users/david/Documents/AutoPPT` (Java 21, Gradle 9.9.3, five modules). Six configuration files were also written into `/Users/david/Documents/AutoPPTData/config/`.

**State today (Changed 2026-12-07, review R-03):** everything is committed and pushed. The build and the simplification (S1 to S14, with S4 reverted, S8 dropped and S9, S12, S13 and S14 done partly) are in `main`. The tables and the verification below describe the code at that state: 370 tests, 0 failures, `core` line coverage 90.9% (floor 80%). CI run 47748935232 on commit `1bd0a44` passed on `windows-2025`, `macos-15` and `macos-15-intel`, and the developer's manual checklist passed (`docs/manual-test-checklist.md`, commit `b019494`). The sections after "Decisions and deviations", and the per-step table, are the history of how it got here.

## What was built, per module

| Module | Main parts | Tests |
|---|---|---|
| `core` (no other module; `jakarta.inject` only) | The ten ports of contract C1 (`HymnStorePort` and `SlidesCleanerPort` have no production caller yet) and `PortFailure` with its 14 kinds (C2); shared types (C5); `RunListener`, `RunOutcome`; pure logic: `RetryOnce`, `TextMeasurer`, `Paginator`, `PassageLayout`, `ChapterReferences`, `Redactor`, `RedactorHolder`, `LogRef`, `SafeThrowableFormatter`, `SchemaVersionReader`, `SafeParsing`, `Configuration`, `DevConfigFolder`, `Startup`, `MakeSlidesRun`; files and secrets: `AppDataLocation`, `PlatformPermissions` (one class), `PrivateFiles`, `FileSecretStore`, `SetupService`, `UserSettings`; the passage and template caches; the bundled TeX Gyre Adventor font; port fakes in `testFixtures` | 187 |
| `google` | `GoogleAuth` and `LoopbackReceiver` (PKCE sign-in, Cancel, scope check, token-endpoint errors), `HttpsConnectivityProbe`, `TemplateReader`, `SlideWriter` with `DerivedIds`, `GoogleFailures` (error mapping), `GoogleClients` (one shared `NetHttpTransport`, 30 s read timeout), `GoogleEndpoints`, `BrowserOpener` | 56 |
| `esv` | `EsvClient` (key in the header, encoded query, 10 s whole-call limit, C11 error mapping), `EsvEndpoints` | 20 |
| `library` | `LibrarySync` (listing by commit and tree, per-file refresh through staging, full download as one tarball by commit SHA, crash-safe swap), `ArchiveExtractor` (Apache Commons Compress), `FileService` (requests, the 5 minute and token-check limits, C11 error mapping), `CacheMarker`, `HymnFile`, `LibraryPaths`, `LibraryEndpoints`, `FakeReleaseChecker` | 25 |
| `app` | `Main` and `StartupOrder` (lock, stale-file cleanup and secrets load before anything logs; the `java.util.logging` bridge is installed in `Main`), Logback through `AutoPptLogConfigurator` with the redacting and safe-exception converters, `SafeUncaughtExceptionHandler`, `SingleInstanceGuard`, `BackgroundWork` on virtual threads (`VirtualThreadBackgroundWork`, with the `TaskKind` registry), `ConnectionMonitor`, the view models (`StartupViewModel`, `WizardViewModel`, `CoverViewModel`, `SliceViewModel`) and views (`StartupScreen`, `WizardWindow`, `ConnectionCover`, `SliceWindow`), `ScreenFlow`, `AppModule` (Guice), `messages.properties` | 82 |
| Build and CI | `settings.gradle.kts` (foojay toolchain resolver), root `build.gradle.kts` (Java 21, Spotless with google-java-format, JUnit Platform, dependency locking, JaCoCo report after each test task, the `-PincludeTags` option, the `-PdevConfigDir` option on `:app:run`), module build files, `gradle/libs.versions.toml`, lock files, wrapper with its checksum, `.github/workflows/build.yml`, `.github/dependabot.yml`, `docs/google-setup.md`, `docs/layout-calibration.md`, `docs/manual-test-checklist.md` | none |

Total: 370 tests, 0 failures, 0 errors, 0 skipped on the Mac build.

Not in the code any more (deleted by the simplification): `TimeLimits`, `RetryPolicy`, `WritePacer`, `CallDeadline`, `LimitedBodyHandler`, `JdkHttpTransport` and its two helper classes, `TarGzReader`, `StepTiming`, `TemporaryLibrary`, `WindowsPermissions`, `PosixPermissions`, `OwnerOnlyResult`, `SlidePlan`, `JulBridge`, the source-guard tests, `LibrarySpeedTest` and `PortFakesTest`.

## What was built, per plan step (history: later steps changed some of it)

| Step | Result |
|---|---|
| 1. Project structure and build skeleton | Five modules with one-way dependencies, Gradle 9.9.3 wrapper, pinned versions, Spotless, dependency locks, the `core` 80% line floor in `check`, the bundled-font check, `app`'s launch options without heap or core dumps. Four lines added to `.gitignore` (`!gradle/wrapper/gradle-wrapper.jar`, `.gradle/`, `build/`, `build-tools/`). |
| 2. Test runner | JUnit, AssertJ and WireMock on every module; the `@U2` tag; `./gradlew test -PincludeTags=u2`. |
| 3. Ports and shared types | The ten ports, `PortFailure`, run events, shared types, port fakes and their tests. |
| 4. Pure logic, test-first | `TimeLimits`, `RetryPolicy`, `TextMeasurer`, `Paginator`, `PassageLayout`, redaction, safe parsing, `Configuration`, `Startup`, `MakeSlidesRun`. |
| 5. Files and secrets | `AppDataLocation`, owner-only files on macOS and Windows, `FileSecretStore`, `SetupService`, `UserSettings`, the caches. |
| 5a. Design-review changes to `core` | Sign-in cancel and missing access, `clearNotes` after the copy, `WritePacer`, longer waits for `RateLimited` with no hint, unknown keys kept on rewrite, `OwnerOnlyResult`, the `fullDownloadNeeded` start-up path. |
| 6. Google adapters | Transport, sign-in, probe, template reader, slide writer, deadline helper. |
| 7. ESV and library adapters | `EsvClient`, `LibrarySync`, `FakeReleaseChecker`. |
| 8. The `app` module | Logging, lock, background work, start-up, wizard, cover and slice screens, the wording guard. |
| 9. Guard tests | Source scans for time limits, the single writer of `secrets.json`, HTTPS rules and allowed hosts. Later fix: the `PrivateFiles` constructor that takes a forcer and `PrivateFiles.Forcer` are package-private, tests count forced writes through the test fixture `CountingPrivateFiles`, and `PrivateFilesRules` fails production code that uses that fixture, names `Forcer`, or calls that constructor anywhere but the two-argument constructor. |
| 10. Environment and build configuration | CI workflow, Dependabot, build cache, wrapper checksum, the Google setup guide. |
| 11. AutoPPTData files | The six files below, and a `core` test that parses copies of them. |
| 12. Documentation and traceability | Javadoc gaps filled (see below), this file, `source-manifest.json`, `traceability.json`, the verification run. |

## Files written outside this workspace (Step 11)

These six files are in the AutoPPTData repository, which the developer commits. They are not in `source-manifest.json`, because the manifest accepts only paths inside this workspace (an absolute path makes the whole manifest invalid):

- `/Users/david/Documents/AutoPPTData/config/app.yaml`
- `/Users/david/Documents/AutoPPTData/config/slide-types.yaml`
- `/Users/david/Documents/AutoPPTData/config/presets/normal.yaml`
- `/Users/david/Documents/AutoPPTData/config/layout.yaml`
- `/Users/david/Documents/AutoPPTData/config/fonts.yaml`
- `/Users/david/Documents/AutoPPTData/config/README.md`

The copies under `core/src/test/resources/autopptdata/config/` are byte-for-byte the same as these six (checked with `cmp`). No `presets/holy-communion.yaml` was written. `/Users/david/Documents/AutoPPTData/README.md` was not changed.

## Step 12 Javadoc pass

The audit ran `./gradlew javadoc` with javadoc's 100-warning cap lifted, and counted "no comment" warnings (a public element with no Javadoc at all):

| Area | Before | After |
|---|---|---|
| `core` | 96 | 44 |
| `google`, `esv`, `library` | 13 | 11 |
| `app` (not in this step's scope, left alone) | 67 | 67 |

- Filled: `PortFailure.kind()` and its three serialised fields; the listener and functional-interface methods (`RunListener`, `StartupListener`, `SavedDataReader`, `JitterSource`, `MonotonicClock`, `Sleeper`, `RetryPolicy.PortCall`); the enum constants of `StartupStatus`, `RunOutcome.Kind`, `SlidesFile.State` and `SetupCheck.Result.PASSED`; `AppDataLocation`'s six path methods; `StepTiming.overBudget()`, `SetupCheck.passed()`; the five file-name constants of `Configuration`; the public constructors of the `core` services and of `EsvClient` and `LibrarySync`.
- Error mapping written out: `GoogleFailures.from` and `fromResponse`, `GoogleAuth.tokenFailure`, `FileService.send` and `FileService.failure`. `EsvClient` and `LibrarySync` already described their mapping in the class Javadoc and were left as they were.
- Left alone on purpose: the 44 remaining `core` warnings are the compact canonical constructors of records (and the nested `Paginator` records), whose components the record's own Javadoc already describes. The other adapter warnings are on constructors and endpoint classes, not on error mapping. Missing `@param` and `@return` tags on methods that already have a sentence were not added.
- The Javadoc pass changed no behaviour and no UI text. `javadoc` and `spotlessCheck` pass. The total javadoc warning count went up slightly (601 to 618), because each newly documented constructor now also reports its missing `@param` tags.

## Step 12 review fixes (R12-01 to R12-10)

- **Start-up budgets (R12-01, a code change, test-first):** `Startup` used one 5-second budget for the connection check, the update check and the refresh, which is the failure limit. It now has the NFR2.2 budgets as separate constants: 1 s for the connection check, 1 s for the update check, 3 s for the refresh. A step over its budget still only writes one WARN line. The failure limits stay in `TimeLimits` and are enforced by the adapters. Three new `StartupTest` cases were written first. The two over-budget cases (checks of 1.001 s, a refresh of 3.001 s) failed because the recorded budget was 5 s; the under-budget case (0.999 s) passed before and after, as it should. All three pass now.
- **Speed checks (R12-02, tests):** `StartupTest` checks that start-up with fakes that answer at once finishes within 1 s (NFR2.3). The new `LibrarySpeedTest` checks, against an in-process WireMock library that answers at once: a full download of a 500-hymn archive under 3 s (NFR3.2), a refresh of 20 changed hymns under 1 s (NFR3.1), and reading a cache of 500 hymns and the configuration under 1 s (NFR3.3). Each is measured with `System.nanoTime` and has no warm-up run. Measured on this Mac before the N12-01 fix: start-up about 1 ms, full download about 2.1 s, refresh about 0.1 s, cache read about 15 ms; about 2.0 s of the full download was the `fsync` of each of the 501 staged files. After the fix (below), three `:library:test --rerun-tasks` runs measured full download 152, 150 and 155 ms, refresh 82, 80 and 79 ms, cache read 23, 22 and 24 ms (the cache read now includes the integrity check). The 3-second bound is unchanged.
- **Staged files not forced to disk (re-review N12-01, a code change, test-first):** the person decided that staged library files are written without a per-file force. `PrivateFiles.writeAtomicallyUnforced` keeps the owner-only temporary file and the one-step move but skips the force; `LibrarySync` uses it only for staging writes (refresh blobs and full-download unpack). The moves from staging into the cache are renames and are unchanged. `complete.json`, `secrets.json`, the settings file and the service file still use the forced `writeAtomically`. Because the forced marker can now list a file whose content was lost in a crash, the first cache read (`cacheComplete()`, used by start-up, `cachedHymns()`, `cachedFile()`, `refresh()`, `firstDownload()`) checks every file the marker lists against its blob SHA; a missing or changed file makes the cache not complete, so start-up runs the full download and `refresh()` returns `fullDownloadNeeded` without requests. The result is kept per marker text, and a marker this process has just written counts as checked. New tests, run red first: `theFullDownloadAndARefreshForceOnlyTheMarkerToDisk` (502 forced writes before, 1 after, also 1 for a refresh), `aCachedFileWhoseBytesChangedMakesTheCacheNotComplete` and `aCachedFileThatIsGoneMakesTheCacheNotComplete` (both failed on `cacheComplete()` being true); two `PrivateFilesTest` cases cover the unforced path. No directory sync was added before the marker: the check on read is the safety net, and Java cannot open a folder to sync it on Windows.
- **One run at a time and the lost-connection notice (R12-04, tests):** a new `SliceViewModelTest` case checks that Make slides is disabled while a run is in progress and that a second click starts no run; `MakeSlidesRunTest` now checks that a lost connection stops the run with the notice "The internet connection was lost". AC3.5.1 and AC15.3.3 are `OK` in `traceability.json`.
- **Traceability targets (R12-03):** AC1.2.2 points to `StartupViewModel`, NFR2.1 to `Startup`, NFR2.4 to `CallDeadline` and NFR3.1 to `LibrarySync`.
- **Slow-runner timeout flake (CI run 47550349308, tests only):** tests not about a limit now use `TestTimeLimits.generous()` (the production limits); tests about a limit keep a short one only for the call under test, against a reply or write stalled far past it, with warm-ups outside it and fixed upper bounds of a few seconds. One test added in `TimeLimitsTest`. No production code changed.
- **Javadoc (R12-05):** `GoogleFailures.fromResponse` now says that `SlideWriter` checks `saysIdNotUnique` on the raw reply before the mapping, so the mapped failure means that recovery did not apply.

## Manual-test fixes (2026-12-05, second round)

- **Inherited template font (spike S2 risk, test-first):** the v3 template's `{Text}` run sets 30 pt bold but no family, so the layout stopped with "Couldn't measure the slide". `PresentationReading` now resolves size, family and bold through `Placeholder.parentObjectId` (slide, layout, master) at the paragraph's list level, as the Slides API's TextStyle inheritance describes; the API has no theme font, so the master's placeholder is the last level. `Placeholder` has a `bold` field, `PassageLayout` measures bold text with fonts.yaml's "Century Gothic Bold" entry, and each "couldn't measure" case has a reason code that `MakeSlidesRun` logs once at WARN (`run layout cannot-measure reason=<CODE>` plus template facts only). Totals after the fix: core 205 (1 skipped), google 55, esv 8, library 43, app 102, 413 in all; core line coverage 90.7%.
- **Stretched Cancel on wizard step 3 (test-first):** the waiting row was a `BorderLayout` with Cancel in `EAST`, inside a `BoxLayout` column that hands extra height to rows; each wizard step and the slice window's content now sit at the top at their preferred height (`Panels.top`), and side buttons keep their own size (`Panels.natural`).

## Verification

Command (from `unit-test-instructions.md`, run in a scratch copy of the repository, never in the project folder):

```
./gradlew build --no-daemon --rerun-tasks
```

Result after the last code change (`1bd0a44`, S12 to S14), run in the scratch copy: `BUILD SUCCESSFUL`. Every module's `spotlessCheck`, `test` and `jacocoTestReport` ran, plus `core`'s `checkBundledFonts` and `jacocoTestCoverageVerification`.

| Module | Tests | Failures | Skipped | Line coverage |
|---|---|---|---|---|
| `core` | 187 | 0 | 0 | 90.9% (floor 80%) |
| `google` | 56 | 0 | 0 | no floor |
| `esv` | 20 | 0 | 0 | no floor |
| `library` | 25 | 0 | 0 | no floor |
| `app` | 82 | 0 | 0 | no floor |

Only `core`'s coverage was re-measured after the simplification; the other modules have no floor. The earlier figures (401 tests in Step 12, 419 to 497 after the manual-test fixes) are in the history paragraphs below.

CI: run 47748935232 on `1bd0a44` passed on `windows-2025`, `macos-15` and `macos-15-intel`, so the Windows and Intel code paths ran there. The commit after it (`b019494`) changed only `docs/manual-test-checklist.md`.

The manual check (`./gradlew :app:run` with a real setup file) was done by the developer with the checklist, `docs/manual-test-checklist.md`. No test calls a real Google, ESV or shared-library service (NFR13.2).

## How to run the tests

Build in a scratch copy of the project, never in the project folder, and always with `--no-daemon`. The copy and the commands are in `unit-test-instructions.md`. From the scratch copy:

- Everything, as CI does: `./gradlew build --no-daemon`
- All of U2's tests: `./gradlew test -PincludeTags=u2 --no-daemon`
- One module: `./gradlew :core:test -PincludeTags=u2 --no-daemon`
- One class: `./gradlew :core:test -PincludeTags=u2 --no-daemon --tests 'autoppt.core.layout.PaginatorTest'`
- The `core` coverage floor, on its own: `./gradlew :core:test :core:jacocoTestCoverageVerification --no-daemon` (the verification task alone is skipped on a clean checkout, because it has no coverage data)
- Try the app, from the project folder: `./gradlew :app:run` (needs a real setup file); `./gradlew :app:run -PdevConfigDir=../AutoPPTData/config` reads the configuration files from that folder instead of the library cache

The first build downloads a Java 21 toolchain through the foojay resolver, so it needs the network once.

## Stories, code and tests

`traceability.json` maps each acceptance criterion and detailed NFR to one file, as its format allows. This table adds the tests for each story of the plan's story-to-step map.

| Story | Code | Tests |
|---|---|---|
| US1.1 start-up and refresh | `Startup`, `LibrarySync`, `FakeReleaseChecker`, `StartupViewModel`, `StartupScreen` | `StartupTest`, `LibrarySyncTest`, `FakeReleaseCheckerTest`, `StartupViewModelTest` |
| US1.2 no connection | `Startup`, `HttpsConnectivityProbe`, `StartupViewModel` | `StartupTest`, `HttpsConnectivityProbeTest`, `StartupViewModelTest` |
| US1.3 connection cover | `ConnectionMonitor`, `CoverViewModel`, `ConnectionCover` | `ConnectionMonitorTest`, `CoverViewModelTest` |
| US2.1 setup file | `SetupService`, `FileSecretStore`, `WizardViewModel` | `SetupServiceTest`, `FileSecretStoreTest`, `WizardViewModelTest` |
| US2.2 name and sign-in | `UserSettings`, `GoogleAuth`, `LoopbackReceiver`, `WizardViewModel` | `UserSettingsTest`, `GoogleAuthTest`, `LoopbackReceiverTest`, `WizardViewModelTest` |
| US2.3 wizard flow | `WizardViewModel`, `WizardWindow` | `WizardViewModelTest` |
| US3.5 single copy, one run at a time | `SingleInstanceGuard`, `SliceViewModel` | `SingleInstanceGuardTest`, `SliceViewModelTest` |
| US5.5 not-found row | `MakeSlidesRun`, `EsvClient`, `SliceViewModel` | `MakeSlidesRunTest`, `EsvClientTest`, `SliceViewModelTest` |
| US5.6 500 verses, no stored text | `PassageCache`, `EsvClient` | `CachesTest`, `EsvClientTest` |
| US7.6 refresh and schema refusal | `SchemaVersionReader`, `Configuration`, `LibrarySync` | `SchemaVersionReaderTest`, `ConfigurationTest`, `LibrarySyncTest` |
| US12.1 one PPT from the template | `MakeSlidesRun`, `PassageLayout`, `SlideWriter`, `SliceWindow` | `MakeSlidesRunTest`, `PassageLayoutTest`, `SlideWriterTest` |
| US12.5 template access message | `MakeSlidesRun`, `TemplateReader` | `MakeSlidesRunTest`, `TemplateReaderTest` |
| US13.1 template found by tag | `TemplateReader`, `slide-types.yaml` | `TemplateReaderTest`, `AutoPptDataFilesTest` |
| US13.2 configuration read-only, text in resources | `Configuration`, `messages.properties` | `ConfigurationTest`, `WordingTest` |
| US15.2 log and redactor | `Redactor`, `LogRef`, `SafeThrowableFormatter`, `AutoPptLogConfigurator` | `RedactorTest`, `LogRefTest`, `SafeThrowableFormatterTest`, `LoggingTest` |
| US15.3 messages and sign-in again | the view models, `MakeSlidesRun` (all or nothing, Try again) | `SliceViewModelTest`, `WizardViewModelTest`, `MakeSlidesRunTest` |
| US15.4 plain words | `messages.properties` | `WordingTest` |
| US17.2 thin first slice | Steps 3 to 8 and 11, wired by `ScreenFlow` and `AppModule` | `AppModuleTest`, `StartupOrderTest`, the manual run |
| US18.1 speed | none: there are no start-up or download time targets; blocking work stays off the Swing thread and the screen shows its status (R21 removed; Changed 2026-12-07, review R-03) | `PortCallsOffUiThreadTest` |
| US18.4 keyboard and contrast | the views, `OrderedFocus`, FlatLaf light in `Main` | none automated; checked by hand |
| US18.5 secrets, privacy, destinations | `FileSecretStore`, `PrivateFiles`, `PlatformPermissions`, `GoogleAuth`, `Redactor` | `FileSecretStoreTest`, `PrivateFilesTest`, `RedactorTest`, `LoggingTest` |
| US18.6 reliable writes, compatibility | `SchemaVersionReader` (setup file, configuration and hymns only), `PrivateFiles`, `CacheMarker` | `SchemaVersionReaderTest`, `PrivateFilesTest`, `LibrarySyncTest` |
| US18.7 build, Spotless, coverage | the Gradle build and CI | the build itself |
| US18.10 no "deck" | `messages.properties` | `WordingTest` |

Nine rows are `N/A` in `traceability.json`. Eight are criteria that other Units deliver (U4, U5, U6), as Functional Design already recorded. The ninth is AC1.3.3 (a hymn save that loses the connection): U2 has no hymn save, and this decision is already accepted.

## Decisions and deviations

These come from the plan's `[decided]` items, the brief for Step 12 and the code. I could not read the stage diary in this step, so anything recorded only there is not repeated here.

- **Holy Communion preset dropped** (2026-12-04): only `presets/normal.yaml` is written and read; Holy Communion is a slide type.
- **Design-review changes after approval** (2026-12-05): Step 5a was added, and Steps 6 to 10 follow the revised contracts. `JdkHttpTransport` replaces the planned `LimitedHttpTransport`, because `NetHttpTransport` is `final` and cannot be wrapped.
- **Step 11 default titles**: corrected by the developer before commit: `spiritual-wisdom` is "SPIRITUAL WISDOM AND PROFOUND SAYINGS" and `chinese-monthly-scripture` is "本月金句".
- **Slide-type count**: the plan says 17 entries; `slide-types.yaml` has 19 (`opening-passage`, `bible-passage`, `offering`, `sunday-service-header`, `worship-header`, `sermon-header`, `announcements`, `supplications`, `catechism`, `spiritual-wisdom`, `chinese-monthly-scripture`, `title-only`, `hymn`, `next-week-schedule`, `lords-prayer`, `holy-communion`, `apostles-creed`, `doxology`, `benediction`). The Step 11 commit message also says 19. The default slide list has the planned 25 rows.
- **Layout values**: `layout.yaml` carries the provisional zeros and "N/A", and leaves `sideInset` out, which means the provisional 7.2 pt on each side (from the core review fix that allows for Slides side insets).
- **Test counts**: after the simplification the suite has 370 tests (`MakeSlidesRun` 30, `PassageLayout` 26, `LibrarySync` 19, `TemplateReader` 18, `EsvClient` 20). `BackgroundWork` and `ConnectionMonitor` together have 10 (4 and 6), with 2 more in `PortCallsOffUiThreadTest`. The plan's original estimate was about 230; the total reached 497 before the simplification pruned the speed, source-scan and duplicate tests.
- **Manifest**: the six AutoPPTData files are listed here instead of in `source-manifest.json` (see above). `.gitignore` is in the manifest as a changed file.

## Open questions

- **Spike S1 layout values**: `verseGap`, `safetyMargin`, `sourceIndent` and the side inset are provisional until the spike measures a real slide.
- **Spike S2**: whether a whole row can be written in one batch. Answered (2026-12-05): the inherited font question. The v3 template's `{Text}` inherits its family from the master's body placeholder (Century Gothic) and keeps its own 30 pt bold; the reader now resolves that chain. Still to confirm against a real `presentations.get` of the imported template: that Google stores the master's level styles as the API describes.
- **Spike S3**: whether the Google consent screen can be published without homepage and privacy-policy links, and whether the `drive` scope works unverified for operators. `docs/google-setup.md` keeps the full `drive` scope, because `drive.file` cannot copy the shared template. Its fallback is for the branding links: if the console refuses to publish without them, put a homepage and a privacy policy on a free GitHub Pages site (`<user>.github.io`), and only if Google refuses that, a paid domain.
- **ESV over 500 verses**: the exact wording the ESV service uses for a too-large query is not confirmed against the real service; `EsvClient` matches it by text.
- **Archive Content-Length**: whether GitHub's tarball download sends a length; without one, the progress bar uses a 1 MB estimate.
- **Hymn id and file name mismatch**: what to do when a hymn's id does not match its file name is not decided.
- **CI**: answered (Changed 2026-12-07, review R-03): run 47748935232 on `1bd0a44` passed on all three runners. No CI result is recorded for the document-only commits after it.

## For the developer to check

- The 19 slide types against the functional spec's list.
- Whether to record the AutoPPTData checkout with AI-DLC so its six files can be claimed by the manifest, or leave them listed here.

Weighted font fix (review RB-01): `PresentationReading` takes the family and the weight together from a level's `weightedFontFamily` (weight 700 and above is bold), and that level's own `bold`, which Slides applies after the weight, overrides it; the inheritance order is unchanged. Totals after it: core 205 (1 skipped), google 59, esv 8, library 43, app 107; 422 tests, 0 failures.

Logging refs (2026-12-05, the developer's decision: typed references may be logged, passage text never, secrets never): new `LogRef` in `core` cleans a typed value for a log line (control characters removed, trimmed, redacted, at most 100 characters ending in `...`, quoted and escaped). `MakeSlidesRun` logs `run start rows=1 template=<id>` and puts `row=` and `ref=` on every row line, with `kind=`, `code=` and `reason=` on Problem lines; `EsvClient`'s call line carries `ref=` and, on success, `canonical=`. Totals after it: core 220 (1 skipped), google 59, esv 13, library 43, app 107; 442 tests, 0 failures.

Validated canonical and quoted row ids (2026-12-05, re-review RB-02 and RB-03, test-first): `LogRef.canonical` logs the reference ESV returned as `canonical="..."` only when it is at most 100 characters of letters, digits, spaces, `: ; , . -` and the en dash, otherwise `canonical=invalid`; the key check has no `canonical` field. `MakeSlidesRun` writes every row id as `row="..."` through `LogRef` cleaning. Totals after it: core 226 (1 skipped), google 59, esv 15, library 43, app 107; 450 tests, 0 failures.

Canonical shape check (2026-12-05, re-review RB-05, test-first): `LogRef.canonical` no longer checks allowed characters only, which let passage text such as `Jesus wept.` through. The whole value (at most 100 characters) must match an anchored pattern: references joined by `; `, each an optional book number 1 to 3, a book name of letters and single spaces, a chapter, optionally `:verse`, optionally a range with `-` or the en dash to a verse or `chapter:verse`, and any `, verse` items; anything else, a whole book included, logs `canonical=invalid`. The `EsvClientTest` sentinel lost its `!`, so it fails on the old check. Totals after it: core 228 (1 skipped), google 59, esv 15, library 43, app 107; 452 tests, 0 failures.

Passage manual test (2026-12-05, David's PPTs, test-first): `Placeholder` gains `lineSpacingPercent` (100 when unset), read by `PresentationReading` from each paragraph marker's `ParagraphStyle.lineSpacing` and inherited with the text style through the slide, layout and master; `PassageLayout` multiplies the measured line height by it and names it in the `BOX_TOO_SMALL` detail. New `Style.SpaceAbove`, which `PassageLayout` puts on every paragraph after the first on a slide with the verse gap, and `SlideWriter` writes as `updateParagraphStyle` `spaceAbove` in PT. `Verse` gains `startsChapter`; `EsvClient` reads `[c:v]` verse numbers and a falling verse number as a chapter start, and `PassageLayout` starts a new slide there, keeping one reference on the piece's last slide (V7). `EsvClient` makes a bare book name `TooLarge` `ESV_PASSAGE_WHOLE_BOOK` and a reply that starts after or ends before `parsed` `TooLarge` `ESV_PASSAGE_PARTIAL`. `LayoutSettings` says the safety margin must cover the top and bottom inset. Totals after it: core 237 (1 skipped), google 64, esv 22, library 43, app 107; 473 tests, 0 failures.

Calibration set (2026-12-05, test-first): `Configuration` reads through a `ConfigSource`: the library cache, or `DevConfigFolder` when the JVM property `autoppt.dev.configDir` is set (only by `./gradlew :app:run -PdevConfigDir=<folder>`, resolved against the project folder; never in the start scripts). `Main` logs one WARN naming the folder and checks it before the injector; a missing, unreadable or invalid folder or file shows a message naming it and exits. `fonts.yaml` gains optional `metrics` per font (`lineHeight`, a multiple of the font size that replaces the measured line height; `widthScale`, a multiplier on measured widths), read into `FontMetrics` and applied by `PassageLayout`; provisional 1.23 and 1.0 for Century Gothic regular and bold in AutoPPTData and the test copy; layout.yaml verseGap 6, safetyMargin 12. `EsvClient` removes Psalm 119's acrostic headings on their own lines. `FakeGoogleServer` listens on 127.0.0.1 and its addresses name 127.0.0.1. New doc `docs/layout-calibration.md`. Totals after it: core 252 (1 skipped), google 66, esv 25, library 43, app 108; 494 tests, 0 failures.

Chapter references and reference indent (2026-12-05, test-first, HLD D27 happy path): new `ChapterReferences` gives each chapter of a passage its own reference line on its last slide, from the book and chapters in ESV's canonical (whole chapter as "Psalm 1", part as "Genesis 1:30–31", one verse as "Genesis 2:1"). `LayoutSettings.referenceRightIndent` (layout.yaml, default 18) is written as the reference's `indentEnd` through `Style.AlignEnd(indentEnd)` and taken off the reference's wrap width. Totals after it: core 255 (1 skipped), google 66, esv 25, library 43, app 108; 497 tests, 0 failures.

S2 source guards removed (2026-12-06, simplification): the `app.guard` test package is deleted; no production change. Totals after it: core 255 (1 skipped), google 66, esv 25, library 43, app 84; 473 tests, 0 failures; core line coverage 91.4%, above the 80% floor.

S3 Commons Compress (2026-12-06, simplification): new `ArchiveExtractor` in `library` reads the archive with Apache Commons Compress 1.28.0 (pinned in the version catalog, lockfiles updated), strips the single top-level folder and keeps regular files under `config/` and `hymns/`. `TarGzReader` and `TarGzReaderTest` are deleted. Totals after it: core 255 (1 skipped), google 66, esv 25, library 32, app 84; 462 tests, 0 failures.

S4 reverted (70f3835): the per-file refresh is kept. S5 linear start-up (2026-12-06): `Startup` 217 to 146 lines with no timings or budgets; `LibrarySyncPort` 64 to 42 lines without the `NOT_IN_U2` methods; `StepTiming` and `TemporaryLibrary` deleted. Totals after it: core 250 (1 skipped), google 66, esv 25, library 31, app 84; 456 tests, 0 failures; core line coverage 91.1%.

S5b all or nothing (2026-12-06, simplification-overrides items 13 to 15): `TemplateCopyPort.trashCopy` added and built in `SlideWriter` (Drive `files.update`, `trashed=true`); the duplicate-id recovery in `writeRow` removed. `MakeSlidesRun` stops at once on any failure after the copy, trashes the copy (not after a lost connection) and shows "Couldn't make the slides. Try again. If it keeps happening, contact the developer."; a failed Trash is logged only. `RunOutcome` gains `tryAgain`, true for that message and for "Ask the developer for a new setup file.". The incomplete-PPT outcome and its three messages are removed. The slice window gets a Try again button (`slice.tryAgain`), the same as Make slides with what is in the field now. Totals after it: core 253 (1 skipped), google 67, esv 25, library 31, app 88; 464 tests, 0 failures; core line coverage 91.0%. (Changed 2026-12-06, all or nothing.)

S6 standard HTTP transports (2026-12-06, simplification-overrides items 16 and 17): Google runs on one shared `NetHttpTransport` (connect 10 s, read 30 s, retries and redirects off); ESV, the library and the probe use `java.net.http` `sendAsync(...).get(limit)` with the request cancelled at the limit (probe 5 s, ESV 10 s, library token check 5 s (overrides item 18 changed it from 60 s), other library requests 5 minutes). Deleted: `JdkHttpTransport`, `JdkLowLevelRequest`, `JdkLowLevelResponse`, `LimitedBodyHandler`, `ReplyTooLargeException`, `CallDeadline`, `TimeLimits`, `TestTimeLimits` and their tests. Added: `ProgressBody` (library). A 401 from the token endpoint is `KeyRejected` (`…_401`). Totals after it: core 236 (1 skipped), google 56, esv 25, library 28, app 88; 433 tests, 0 failures; core line coverage 90.9%. Java lines: 1,983 removed, 473 added (net 1,510 fewer; production net 505, tests net 1,005).

S7 RetryOnce (2026-12-06, simplification): new `RetryOnce` in `core` (one retry on `RateLimited` or `ServerBusy` after the hint capped at 5 s, or 2 s) used by `MakeSlidesRun` for `clearNotes` and `writeRow`; `finish` and `markFinished` are called directly. Deleted `RetryPolicy`, `WritePacer`, `JitterSource` and their tests; `Sleeper` and `MonotonicClock` stay. Totals after it: core 225 (1 skipped), google 56, esv 25, library 28, app 88; 422 tests, 0 failures; core line coverage 91.0%.

S8 dropped (2026-12-06, simplification-overrides item 19): `PortFailure` keeps its 14 kinds and today's messages; the five-kind change was discarded uncommitted. Documents only: contract C2 and C11, the functional spec's state tables, rules and error table, FR12.8 and AC12.7.2 ("Your Google Drive is full"), the NFR and design documents and HLD D31 describe the 14 kinds again. No code changed; the totals stay those of S7 (422 tests).

S10 permissions (2026-12-06, simplification-overrides item 20): `PlatformPermissions` is one final class (the POSIX code, with plain folders and files where there is no POSIX view); `WindowsPermissions`, `PosixPermissions`, `OwnerOnlyResult`, the folder-result tracking in `PrivateFiles` and the test-only `isOwnerOnly` are deleted. macOS keeps `0700` folders, `0600` files and atomic writes. R8 of the functional spec now states the S6 limits. Totals after it: core 214, google 56, esv 25, library 28, app 88; 411 tests, 0 failures; core line coverage 92.6%.

Message fixes (2026-12-06, overrides item 21): a timeout while the template is read (`checkAccess` or `read`) shows "Couldn't make the slides. Try again. If it keeps happening, contact the developer." with Try again instead of the share-the-template message; a full Drive after the copy shows "Your Google Drive is full" (no Try again) and the copy is still moved to the Trash. A timeout during the copy keeps "Couldn't make a copy of the slide template. Try Make slides again." Only `MakeSlidesRun` changed, with four tests. Totals after it: core 218, google 56, esv 25, library 28, app 88; 415 tests, 0 failures; core line coverage 92.6%.

S9 logging, partly (Changed 2026-12-06, S9, override item 20): `Redactor` lost its six fixed patterns and replaces only registered secret values. `LogRef.canonical` lost the reference-shape check, so ESV's canonical reference is always logged as `canonical="..."`, cleaned to one line of at most 100 characters; the two `canonical=invalid` entries above no longer apply. `SafeThrowableFormatter`, `SafeThrowableConverter`, `RedactorHolder`, the rolling files and no console stay. Stack frames are logged and exception messages never (FR15.4). Totals after it: core 204, google 56, esv 23, library 28, app 88; 399 tests, 0 failures.

S12 to S14, partly (Changed 2026-12-06, override item 20): deleted `LibrarySpeedTest`, `PortFakesTest`, the unused `SlidePlan` record and `JulBridge` (its two calls are now in `Main` and `LoggingTest`). `PortCallsOffUiThreadTest` keeps the guard self-check and the slice-window flow; `MakeSlidesRunTest` keeps three log-line tests and `EsvClientTest` two. Earlier mentions of these files above are history. No production behaviour changed. Totals after it: core 187, google 56, esv 20, library 25, app 82; 370 tests, 0 failures; core line coverage 90.9% (floor 80%).
