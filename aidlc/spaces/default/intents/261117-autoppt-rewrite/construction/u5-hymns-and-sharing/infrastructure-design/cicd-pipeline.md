# CI/CD Pipeline: u5-hymns-and-sharing

U5 adds no workflow, runner, step or secret (`infrastructure-design-questions.md` Q1 A). Its code is built and checked by U2's existing `.github/workflows/build.yml`, and released by U7's release work. The migration tool is built and tested in CI but run only by the developer, on the Mac.

Inputs: U5 `logical-components.md` (Tests column), `security-design.md` (S3 to S7), `performance-design.md` (D8), `tech-stack-decisions.md`, `functional-spec.md` (W9), `components.md`, U4 `cicd-pipeline.md`, team.md (Deployment, Testing Posture), today's `.github/workflows/build.yml`, `build.gradle.kts` (dependency locking of all configurations), `app/build.gradle.kts`, and `infrastructure-design-questions.md` (Q1 A and the "Decided without asking" list, confirmed "Looks correct").

## The build workflow (unchanged)

On every push and pull request to `main`, and by hand, `build.yml` runs on `windows-2025`, `macos-15` and `macos-15-intel` with Temurin Java 21, each running `./gradlew build`. All three must pass. A newer push to the same pull request cancels its older run. It has a 30-minute limit and uploads the test and coverage reports when it fails.

## Stages and gates for U5

| Stage (inside `./gradlew build`) | What it checks for U5 | Gate |
|---|---|---|
| Dependency lock check | `build.gradle.kts` locks every configuration, so the configurations of the two new source sets, `migration` and `migrationTest` (their compile and runtime classpaths), get entries in `app/gradle.lockfile` (Apache POI, the SQLite JDBC driver and what they pull in), written once in Code Generation with `--write-locks`. They are resolved, and so checked, because `migrationTest` runs inside `check` (below). The entries of `runtimeClasspath`, `testCompileClasspath` and `testRuntimeClasspath` do not change (Changed 2026-12-30, u5-hymns-and-sharing infrastructure-design review-01) | Fails on any unlocked change |
| Compile | `core`, `library` and `app` with U5's new and changed classes; `migration` and `migrationTest` compile because the `migrationTest` task needs them | Fails on an error |
| Spotless | google-java-format on every U5 file, the migration's included | Fails on a violation (NFR14.1) |
| Tests | U5's tests (below) | Fails on any failure |
| Coverage | 80% line coverage on `core`, which now includes `ShareHymn`, `ReloadAllHymns`, `HymnIds` and the `ServiceBuilder` and `ServiceStore` changes | Fails below 80% (NFR13.1) |
| Font check | `checkBundledFonts`; U5 adds no font | Fails on a new font file (NFR15.1) |

**How the migration joins the build** (Changed 2026-12-30, u5-hymns-and-sharing infrastructure-design review-01: a new source set does not join `./gradlew build` by itself). `app/build.gradle.kts` adds:

- a `migration` source set whose compile and runtime classpaths include `main`'s output and runtime classpath, plus POI and the SQLite JDBC driver in its own `migrationImplementation` configuration;
- a `migrationTest` source set whose classpaths include the `migration` output and runtime classpath, plus the test libraries (JUnit Jupiter, AssertJ) in `migrationTestImplementation`;
- a `Test` task `migrationTest` on that source set, using JUnit Platform and the same headless and log-folder settings as `test`, which `check` depends on, so `./gradlew build` compiles both source sets, resolves their locked configurations and runs the migration's tests;
- the `migrateHymns` `JavaExec` task with `classpath = sourceSets["migration"].runtimeClasspath`.

The `test` source set and the packaged app do not see the migration classes or its libraries.

The app's runtime classpath gaining no POI or SQLite library (NFR15.1, NFR16.1) is checked in Code Generation by reading Gradle's dependency list of `:app:runtimeClasspath`, and again later by U7's licence and dependency check.

## U5's tests on the runners

- **Headless.** The `app` tests run with `java.awt.headless=true` (`app/build.gradle.kts`). No U5 test opens a window: the hymn editor's, New hymn's and Settings' rules are tested in their view models without Swing (NFR13.2).
- **No real service.** `core` and `app` tests use the hand-written fakes in `testFixtures`: U2's `FakeHymnStore`, changed for the `Written` result and the `Conflict` cases, and `FakeLibrarySync`, extended with `recordWritten`, `recordDeleted` and a failing full download. `HymnStore`'s tests in `library` use WireMock, which `library` already depends on: one success each for save, add and delete, the two `Conflict` cases, `KeyRejected`, one server failure, and the id check that sends nothing (security-design S3, S4).
- **The hymn file bytes.** `HymnFileWriter`'s raw-bytes test (no byte-order mark, LF only, key order, one final newline) and its round trip through `HymnFile` run in `library` (security-design S5).
- **The migration.** Its tests are in the `migrationTest` source set and run in the `migrationTest` task (above). They make a sample archive of three Sunday folders in a temporary folder, with small PPTX files built by POI in the test itself, and a tiny SQLite file built the same way, so no real PPT or database is committed. They cover the bolt plan's cases and Q2 A's reading rule: Stream, Projected and Announcements files left out, a `Worship-<date>.pptx` read, a folder with nothing to read listed, newest PPT wins, the "(n/N)" grouping and a wrong counter, blocks in sung order, the database fallback, title case, a non-empty output folder refused, and nothing written outside the output folder.
- **Wording.** U2's existing `app/src/test/java/autoppt/app/ui/WordingTest.java` searches the app and core message files for the forbidden words, so it covers U5's new keys with no change (security-design S9) (Changed 2026-12-30, u5-hymns-and-sharing infrastructure-design review-01: the test is named).

## Verification command

The recorded Construction Verification Command, `./gradlew build`, is the same command CI runs, so U5's checkpoint check and CI agree. The real migration run on the archive (`./gradlew :app:migrateHymns -Parchive=... -Pdatabase=... -Pout=...`) is part of U5's demo, not of the build.

## Deployment, environments and rollback

Not changed by U5. A pushed version tag builds the zipped app for each platform and a draft release, which the developer publishes by hand after checking the zips; rollback marks an earlier release as latest (team.md Deployment; U7). The `migration` source set is not part of the packaged app. The proposed hymn files reach AutoPPTData only by the developer's own commit after review (FR8.6). Before each release the developer makes one real PPT in Google Drive by hand (NFR13.3).

## Secrets in CI

None. No test needs a key, and the workflow has read-only repository permission and no secrets.

## Sources

- [Q1 A] No new workflow, runner, step or secret; no real service in CI; the migration only on the developer's Mac.
- "Decided without asking": the `migration` source set and its lockfile entries; the tests making their own fixtures; WireMock for `HymnStore`.
- [scope] U4 CI/CD pipeline; `build.yml`; `build.gradle.kts`; team.md.

## Assumptions & Open Questions

None.
