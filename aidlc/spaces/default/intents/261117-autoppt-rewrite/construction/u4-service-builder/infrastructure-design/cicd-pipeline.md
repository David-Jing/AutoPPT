# CI/CD Pipeline: u4-service-builder

U4 adds no workflow, runner, step or secret (`infrastructure-design-questions.md` Q1 A). Its code is built and checked by U2's existing `.github/workflows/build.yml`, and released by U7's release work.

Inputs: U4 `logical-components.md` (Tests column), `security-design.md` (S6, S8), `performance-design.md`, `functional-spec.md`, `components.md`, U2 and U3 `cicd-pipeline.md`, team.md (Deployment, Testing Posture), today's `.github/workflows/build.yml` and `app/build.gradle.kts`, and `infrastructure-design-questions.md` (Q1 A, Q2 A).

## The build workflow (unchanged)

On every push and pull request to `main`, and by hand, `build.yml` runs on `windows-2025`, `macos-15` and `macos-15-intel` with Temurin Java 21, each running `./gradlew build`. All three must pass. A newer push to the same pull request cancels its older run. It has a 30-minute limit and uploads the test and coverage reports when it fails.

## Stages and gates for U4

| Stage (inside `./gradlew build`) | What it checks for U4 | Gate |
|---|---|---|
| Dependency lock check | No lockfile changes: U4 adds no library (tech-stack-decisions) | Fails on any unlocked change |
| Compile | `core`, `google` and `app` with U4's new and changed classes | Fails on an error |
| Spotless | google-java-format on every U4 file | Fails on a violation (NFR14.1) |
| Tests | U4's tests (below) | Fails on any failure |
| Coverage | 80% line coverage on `core`, which now includes `ServiceBuilder`, `ServiceStore`, `ErrorModel`, the `UserSettings` additions and the `MakeSlidesRun` changes | Fails below 80% (NFR13.1) |
| Font check | `checkBundledFonts`; U4 adds no font | Fails on a new font file (NFR15.1) |

## U4's tests on the runners

- **Headless.** The `app` tests already run with `java.awt.headless=true` (`app/build.gradle.kts`). No U4 test opens a window: each screen's rules are tested in its view model without Swing, and the Swing views stay thin (Q2 A; NFR13.2). A test that opens a window by mistake fails at once.
- **No real service.** `core` and `app` tests use the hand-written fakes in `testFixtures`, including U2's existing `FakeSlidesCleaner` (`core/src/testFixtures`), extended only if a test needs more. `SlidesCleaner`'s tests in `google` use WireMock, which `google` already depends on: one success test per method plus one sign-in failure and one service failure (security-design S6).
- **Wording.** U2's existing wording test searches the app and core message files for the forbidden words, so it covers U4's new keys with no change (security-design S8).
- **The pre-U4 configuration copy.** The fixed copy of `slide-types.yaml` from before U4 is a test resource kept apart from the shared test copy (NFR12.2).
- **Removed tests.** The tests of `SliceWindow`, `SliceViewModel` and `S2Rows` go with those classes; the `-Ps2Rows` option in `app/build.gradle.kts` goes too (functional-spec Scope).
- **Rewritten, not removed.** U2's guard test `app/src/test/java/autoppt/app/work/PortCallsOffUiThreadTest.java` imports `SliceViewModel` and checks that the run and sign-in-again flows call no port on the Swing thread; the slice-window case of `StartupViewModelTest` checks that the window opens from a background task. Both are rewritten against `MainWindowViewModel` (Make slides, sign-in again, and the new saves and checks of NFR2.1) in the same change that removes the slice classes, so the build keeps compiling and the only automated off-Swing-thread check stays.

## Verification command

The recorded Construction Verification Command, `./gradlew build`, is the same command CI runs, so U4's checkpoint check and CI agree.

## Deployment, environments and rollback

Not changed by U4. A pushed version tag builds the zipped app for each platform and a draft release, which the developer publishes by hand after checking the zips; rollback marks an earlier release as latest (team.md Deployment; U7). Before each release the developer makes one real PPT in Google Drive by hand, and the one-time U4 demo also runs one Make slides with a cut connection (NFR13.3).

## Secrets in CI

None. No test needs a key, and the workflow has read-only repository permission and no secrets.

## Sources

- [Q1 A] No new workflow, runner, step or secret.
- [Q2 A] Headless view-model tests.
- [scope] U2 and U3 CI/CD pipelines; `build.yml`; team.md.

## Assumptions & Open Questions

None.
