# Infrastructure Design Questions: u4-service-builder

Unit U4 (kind `ui`) is part of the one desktop app. It has no server and no cloud resource of its own, so this stage writes `infrastructure-specification.md` (where U4's files and calls live), `monitoring-design.md` (the local log), `cicd-pipeline.md` (how U4's code is built and checked) and `traceability.json`. Inputs: U4's NFR Design (`performance-design.md`, `security-design.md`, `logical-components.md`), `functional-spec.md`, `components.md`, `contract-summary.md`, U2's and U3's `cicd-pipeline.md`, team.md (Deployment, Testing Posture) and today's `.github/workflows/build.yml`.

## Q1. What your documents already answer

1. **No new workflow and no change to it.** U4's code is built and checked by U2's existing `.github/workflows/build.yml`: on every push and pull request to `main` and by hand, on `windows-2025`, `macos-15` and `macos-15-intel`, with Temurin Java 21, each running `./gradlew build`; all three must pass. U4 adds no workflow, runner, step or secret. Source: U2 and U3 `cicd-pipeline.md`; team.md Deployment.
2. **What `./gradlew build` checks for U4.** The dependency lock check (no lockfile changes, since U4 adds no library), compile, Spotless, the tests, the 80% line-coverage floor on `core` and the bundled-font check. Source: U4 `tech-stack-decisions.md`; NFR13.1, NFR14.1, NFR16.1.
3. **No real service in CI.** U4's tests use the fakes in `testFixtures` and WireMock for `SlidesCleaner`; no test calls Google, the scripture service or the shared library. Source: U4 security-design S6; logical-components.md.
4. **No cloud and no new Google set-up.** U4's files are `service.json`, `service.json.bad` and `settings.json` in U2's app-data folder. `SlidesCleaner` uses the Drive access the app already asks for at sign-in (U2), so the Google project and the setup file do not change. Source: U4 security-design S3, S6; U2 infrastructure-design Q5.
5. **Monitoring is the local log only.** Nothing is sent anywhere (FR15.1, NFR10); U4 adds the run's time to the existing `run end` line (performance-design D6). Source: U4 performance-design D6; security-design S1.
6. **Release and rollback** (a tag builds the zips and a draft release, published by hand; rollback marks an earlier release as latest) stay U7's. Source: team.md Deployment.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A (answered by the orchestrator under David's standing delegation, 2026-12-24)

## Q2. [Pipeline] How do U4's Swing screens get tested on the CI runners?

The CI runners have no screen attached. U4 adds many Swing windows and dialogs, and a test that opens one on a runner can fail.

A. No test opens a window: each screen's rules are in its view model, which is tested without Swing (NFR13.2), and the Swing views stay thin and untested. The `app` tests already run with `java.awt.headless=true` (`app/build.gradle.kts`), so a test that opens a window by mistake fails at once. (Recommended: the same split U2 used, nothing new in CI.)
B. Add a few Swing tests that open real windows, and give the CI runners a virtual screen.
X. Other (please specify)

[Answer]: A (answered by the orchestrator under David's standing delegation, 2026-12-24)

## Consolidated Summary Confirmation

- Q1 A (answered by the orchestrator under David's standing delegation): no new workflow, runner, step or secret; U2's `build.yml` builds and checks U4 on the three runners with `./gradlew build`; no lockfile changes; no real service in CI; no cloud and no change to the Google project or the setup file (`SlidesCleaner` uses the Drive access the app already has); monitoring is the local log only, with the run's time on the existing `run end` line; release and rollback stay U7's.
- Q2 A (answered by the orchestrator under David's standing delegation): no test opens a window; screen rules are tested in view models without Swing, the Swing views stay thin and untested, and the `app` tests already run headless.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
