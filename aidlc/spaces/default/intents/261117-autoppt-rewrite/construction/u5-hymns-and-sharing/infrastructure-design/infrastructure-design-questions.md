# Infrastructure Design Questions: u5-hymns-and-sharing

Unit U5 (kind `ui`) is part of the one desktop app, plus a one-time developer tool. It has no server and no cloud resource of its own, so this stage writes `infrastructure-specification.md` (where U5's files and calls live), `monitoring-design.md` (the local log), `cicd-pipeline.md` (how U5's code is built and checked) and `traceability.json`. Inputs: U5's NFR Design (`performance-design.md`, `security-design.md`, `logical-components.md`), `functional-spec.md`, `components.md`, `contract-summary.md`, U4's `cicd-pipeline.md`, team.md (Deployment, Testing Posture), today's `.github/workflows/build.yml`, `app/build.gradle.kts` and the Gradle lockfiles.

Everything this stage needs is settled by earlier answers or is low-level build detail, so there is one question: confirm the list.

## Decided without asking (say if any should change)

- **The migration's libraries in the build.** Apache POI and the SQLite JDBC driver go into a developer-only source set of `app` (`migration`) with its own configurations, so `app/gradle.lockfile` gains entries for those configurations only; the app's runtime classpath and its lock entries do not change. The `migrateHymns` task runs that source set's main class, as `checkTemplate` runs its own main class.
- **The migration's tests run in CI** with the rest of `./gradlew build`: a sample archive of three Sunday folders, whose small PPTX files are made by the tests themselves with POI, and a tiny SQLite file made the same way, so no real PPT or database is committed.
- **`HymnStore`'s tests** use WireMock, already in the build, as `SlidesCleaner`'s do.
- **No AutoPPTData change.** U5 needs no new setting: the hymn slide type already has its `titleMaxLength` (50), and every new line is screen text in `messages.properties`.

## Q1. What your documents already answer

1. **No new workflow and no change to it.** U5's code is built and checked by U2's existing `.github/workflows/build.yml`: on every push and pull request to `main` and by hand, on `windows-2025`, `macos-15` and `macos-15-intel`, with Temurin Java 21, each running `./gradlew build`; all three must pass. U5 adds no workflow, runner, step or secret. Source: U2, U3 and U4 `cicd-pipeline.md`; team.md Deployment.
2. **What `./gradlew build` checks for U5.** The dependency lock check, compile, Spotless, the tests (the migration's included), the 80% line-coverage floor on `core` and the bundled-font check. Source: U5 `tech-stack-decisions.md`; NFR13.1, NFR14.1, NFR15.1, NFR16.1.
3. **No real service in CI.** U5's tests use the fakes in `testFixtures` and WireMock for `HymnStore`; no test calls the shared library, Google or the archive on your Mac. Source: U5 security NFR13.2; logical-components.md.
4. **No cloud and no new key.** Saves, adds and deletes use the shared-library key the setup file already holds, which already allows writing (Contents read/write); the setup file, the Google project and AutoPPTData's layout do not change. U5's local data is the `hymnEdit` key in U4's `service.json` and the library copy U2 already keeps. Source: high-level-design.md §10; U5 security-design S2, S6.
5. **Monitoring is the local log only.** Nothing is sent anywhere (FR15.1, NFR10); U5 adds one log line per hymn action (performance-design D7). The migration prints to the console only. Source: U5 security-design S1.
6. **The migration runs once on your Mac** with `./gradlew :app:migrateHymns`, never in CI and never in the app zip. Source: U5 functional-spec W9; tech-stack-decisions.md.
7. **Release and rollback** stay U7's. Source: team.md Deployment.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A (answered by the orchestrator under David's standing delegation, 2026-12-29)

## Consolidated Summary Confirmation

- Q1 A (answered by the orchestrator under David's standing delegation): no new workflow, runner, step or secret; U2's `build.yml` builds and checks U5 on the three runners with `./gradlew build` (lock check, compile, Spotless, tests including the migration's, the 80% floor on `core`, the bundled-font check); no real service in CI, with fakes and WireMock for `HymnStore`; no cloud and no new key, since the setup file's shared-library key already allows writing, and the setup file, the Google project and AutoPPTData's layout do not change; monitoring is the local log only, with one line per hymn action, and the migration prints to the console only; the migration runs once on your Mac with `./gradlew :app:migrateHymns`, never in CI and never in the app zip; release and rollback stay U7's.
- The "Decided without asking" list at the top of this file stands as written: Apache POI and the SQLite JDBC driver in a developer-only `migration` source set of `app`, so `app/gradle.lockfile` gains entries for its configurations only and the app's runtime classpath does not change; the migration's tests run in CI on a sample archive and a tiny SQLite file that the tests make themselves; `HymnStore` tested with WireMock; no AutoPPTData change.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
