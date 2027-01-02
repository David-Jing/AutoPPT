# Test Results

Build and Test run of 2027-01-02 on the developer's Mac (Apple Silicon), in the scratch copy `/Users/david/Documents/AutoPPT-u3-scratch`, synced from the project at commit `be2d897` (U7 checkpoint approved). The commands come from `build-instructions.md` and from each Unit's `code-generation/unit-test-instructions.md`; each Unit's `code-summary.md` and the Testing Contract in its `code-generation-plan.md` give the expected results.

## Build status

**Success.** `./gradlew build --no-daemon --rerun-tasks` exited 0 twice (43 s each): once as C1 below, and once again after the developer's answers, as the final evidence run. Every task ran (56 of 56). The build ran Spotless in all five modules, the dependency lock check, `:core:checkBundledFonts` (3 font files: `GUST-FONT-LICENSE.txt`, `texgyreadventor-bold.otf`, `texgyreadventor-regular.otf`), `:app:checkLicense` and `:core:jacocoTestCoverageVerification`. The only warning is the expected "3 problems were found storing the configuration cache" from the licence plugin.

## Test results (final full build)

| Module | Tests | Passed | Failed | Errors | Skipped |
|---|---|---|---|---|---|
| core | 885 | 885 | 0 | 0 | 0 |
| google | 82 | 82 | 0 | 0 | 0 |
| esv | 26 | 26 | 0 | 0 | 0 |
| library | 53 | 53 | 0 | 0 | 0 |
| app | 443 | 443 | 0 | 0 | 0 |
| app migrationTest | 44 | 44 | 0 | 0 | 0 |
| **Total** | **1,533** | **1,533** | **0** | **0** | **0** |

The developer reports the same 1,533 tests passing on all three CI machines (`windows-2025`, `macos-15`, `macos-15-intel`) through `.github/workflows/build.yml`.

## Coverage

`core` line coverage: **96.8%** (3,864 of 3,990 lines; JaCoCo, `core/build/reports/jacoco/test/jacocoTestReport.xml`), from the full-suite run of the assembled project. The rule `:core:jacocoTestCoverageVerification` (80% floor) passed in the same build. No other module has a floor.

## Each Unit's test commands, run once each

Every distinct command in the seven Units' test instructions, deduplicated, run once in the scratch copy. U1 has no tests; its instructions name none.

| # | Unit | Command (abridged) | Exit |
|---|---|---|---|
| C1 | U2 to U7 | `./gradlew build --no-daemon --rerun-tasks` | 0 |
| C2 | U2 | `./gradlew test -PincludeTags=u2` | 0 |
| C3 | U2 | `./gradlew :core:test -PincludeTags=u2` | 0 |
| C4 | U2 | the same with `--tests PaginatorTest` | 0 |
| C5 | U2 to U7 | `./gradlew :core:test :core:jacocoTestCoverageVerification` | 0 |
| C6 to C8 | U3 | `ServiceDatesTest`; the config, model and paginator set; the layout, run, writer, ESV and wiring set | 0, 0, 0 |
| C9 to C11 | U4 | the pre-U4 config set; the `core` set; the `core`, `google` and `app` set | 0, 0, 0 |
| C12 to C16 | U5 | `HymnIdsTest`; the hymns and service set; the `library` set; the `app` set; `:app:migrationTest` | 0 each |
| C17 to C19 | U6 | the template model and cache set; with `KindNeedsTest` and `TemplateCheckerTest`; the `core`, `google` and `app` set | 0, 0, 0 |
| C20 to C23 | U7 | `PlatformTest`; `core.update.*` with `StartupTest`; the probe and `ReleaseCheckerTest`; the `app` set | 0 each |

C2 to C23 ran after C1 and reused its cached results where the inputs matched, so the fresh evidence is C1 and the final build. U3's C7 and C8 name `autoppt.core.model.PlanModelTest`, which is now `ModelRecordsTest`; the filter finds nothing and the build allows that, so the command passes but does not select that class (see Known limitations in `build-and-test-summary.md`).

## Tests never call a real service (NFR13.2, developer's answer Q3 A)

A search of every test source set (`core/src/test`, `core/src/testFixtures`, `google`, `esv`, `library`, `app/src/test`, `app/src/migrationTest`) for `http://` and `https://` addresses other than `127.0.0.1`, `localhost` and `*.test` / `example.*` found 8 lines, none of them a call:

- `docs.google.com` (5): a PPT link used as a value (`FakeGoogleSlides`, `SlideWriterTest`, `SlidesCleanerTest`, `ProgressViewModelTest`, `MainWindowViewModelTest`);
- `www.googleapis.com` (1): a scope string in `GoogleAuthTest`;
- `developers.google.com` (1): a comment in `TemplateReaderTest`;
- `ftp.example.org` (1): typed input in `LinkAddressTest`.

Every HTTP test talks to a WireMock server bound to `127.0.0.1`.

## Checks done by hand

| Check | Result | Source |
|---|---|---|
| U1 secret search, fonts file, "deck" search | Done 2026-12-08, all passed | U1 code summary |
| U2 manual test checklist, sections 0 to 10 | Done; 10 lines are unticked or marked no longer applies (see summary) | `docs/manual-test-checklist.md` |
| U3 spike S2, one real PPT | Passed 2026-12-19 | U3 code summary |
| U4 and U5 walk-throughs (screens, keyboard) | Approved; U5 "Everything looks good and seems to be working." | U4 and U5 code summaries |
| U5 real migration | 252 PPTs read, 171 hymns committed to AutoPPTData | U5 code summary |
| U7 hand run of `packageRelease` on the Mac, first release v1.0.0, the new-version screen | Done and approved 2027-01-01; the new-version screen was also checked by keyboard alone and in both themes (developer's answer Q2) | U7 code-generation-plan Step 13 |
| v1.0.0 Apple Silicon and Windows zips opened, one real Google slide made | Done by the developer | developer |
| v1.0.0 Intel zip opened on an Intel Mac | Not done; no operator uses one (developer's answer Q1 B) | developer |

## Targets left unverified by the developer's choice

The developer chose, in `build-and-test-questions.md`, to leave these hand checks undone. They are `Unverified` in the Target Verification Matrix and are accepted open, not failed tests:

- Q1 B: the Intel Mac zip is not opened on an Intel Mac; it is still built.
- Q2 B: contrast is not measured on the U4 and U5 screens in the dark theme; the walk-throughs count as the keyboard check.
- Q5 A: the template check on the real template and beside an open AutoPPT, a network capture of the running app, and the shared library's real answer to two saves of one hymn.

One more hand check of the same kind was not in the questions and is also `Unverified`: running the one-time hymn migration with the network off (U5 NFR9.3). The migration is done; its tests pass.

Test-first order for U2 to U6 cannot be shown after the fact and is `Unverified` here; U7's failing first runs are recorded in its code summary.

No build or test command failed, so the failure ladder ran no in-stage fix and no loop-back.
