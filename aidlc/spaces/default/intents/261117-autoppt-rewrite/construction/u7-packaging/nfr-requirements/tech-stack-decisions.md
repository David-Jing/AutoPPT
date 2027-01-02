# Tech Stack Decisions: u7-packaging

The app adds no new library in U7. The release uses the JDK's own packaging tool and the build machines CI already has; the build gains one free build plugin for the licence list. Everything else is the stack U2 set up (U2 `tech-stack-decisions.md`).

Inputs: team.md (Code Style, Deployment, Testing Posture), U2 `tech-stack-decisions.md` and `cicd-pipeline.md`, `requirements.md` (FR16, NFR4, NFR13 to NFR17), high-level-design.md F11, `contract-summary.md` (`ReleaseCheckerPort`, `Version`, `ReleaseInfo`), `.github/workflows/build.yml`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, and `nfr-requirements-questions.md` (Q1 A, Q2 A, Q3 A and the "Decided without asking" list, confirmed "Looks correct").

| Concern | Decision | Source |
|---|---|---|
| Language and build | Java 21, Gradle 9.x. The version rule and the zip choice are in `core`, `ReleaseChecker` (replacing U2's `FakeReleaseChecker`) in `library`, the "new version" screen in `app`, the packaging tasks in `app/build.gradle.kts` | C-T1; team.md; components.md; unit-of-work U7 |
| One version number | The build's `version` (set to 1.0.0 for the first release, Q3 A) is written into the app at build time; `AppInfo` reads it instead of its own typed copy (today 0.1.0) | Q3 A; "Decided without asking" |
| The app image | `jpackage --type app-image` from the JDK 21 toolchain, run by a Gradle task on each build machine, with Java inside and the same launch options as today (no heap or core dumps). No packaging plugin | FR16.1; high-level-design F11; C-T3 |
| The zips | Windows: a Gradle `Zip` task. macOS: `ditto`, which keeps the app's links, file modes and signature | FR16.1; "Decided without asking" (zip names) |
| Mac signature | The free ad-hoc signature (`codesign --sign -`), checked with `codesign --verify` before zipping | "Decided without asking" (macOS signature) |
| Update check | The JDK's `java.net.http.HttpClient`, as U2's adapters use, with a short whole-call limit inside `ReleaseChecker`, the same as U2's other start-up network calls use, with no number of its own (the contract's time-limits table; Changed 2026-12-31, u7-packaging nfr-design, David: no hard 5-second limit); the reply read with Jackson, already in the build; this computer's zip chosen by `core`'s zip rule | FR16.3; contract time limits; U2 tech-stack; security NFR10.1 |
| Opening Download | `java.awt.Desktop.browse`, as U2 opens the finished PPT | FR16.4; U2 functional-spec |
| Licence list and check | The `com.github.jk1.dependency-license-report` Gradle plugin (Apache 2.0) on the app's runtime classpath, with the allowed list of NFR16.1 (Apache 2.0, MIT, BSD, EPL, Public Domain; a library under several licences passes when any one is on the list); its text report goes inside the app in each zip (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1) | NFR16.1; "Decided without asking" (licences in the zip) |
| Release workflow | A second GitHub Actions workflow on `v*.*.*` tags: the same three runner images and pinned actions as the build workflow; each machine runs `./gradlew build` then makes its zip; a last job on one machine creates the draft release with the three zips using the runner's own `gh` command and the workflow's built-in token, with `contents: write` for that job only | NFR17; team.md Deployment; U2 cicd-pipeline; "Decided without asking" (release workflow) |
| First-run guide | Three plain text files, `README.txt`, one per computer, kept in the project and copied into each zip (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1) | Q2 A; FR16.6 |
| Logging | SLF4J through U2's set-up, with the rule of security NFR9.1 | NFR9 |
| Tests | JUnit Jupiter 6.x and AssertJ; hand-written fakes in `testFixtures`; WireMock (already in the build) for `ReleaseChecker`; JaCoCo for the 80% floor on `core`; no mocking library | team.md; NFR13.1, NFR13.2 |

## Requirements this stack meets

| ID | How | Check |
|---|---|---|
| NFR14.1 | No change to the Spotless check; Java 21 and Guice constructor injection only | The build fails on a Spotless violation |
| NFR15.2 | The app image is made from the app's runtime classpath and the bundled fonts only; no font is added | `checkBundledFonts`; a look at each zip in the release check |
| NFR16.2 | No paid tool or service: the JDK's `jpackage`, `ditto`, `codesign` with the ad-hoc signature, the free license-report plugin, the free build machines, and the free public release host | The release build's tools are those named here |

## Alternatives considered

- **A packaging plugin (for example the Badass Runtime plugin).** Rejected: `jpackage` from the JDK does the one thing needed, an app image, with no extra build code to keep up to date.
- **A hand-written licence list.** Rejected: it goes stale with each library update; the plugin reads every library's licence from its published information.
- **A third-party action to create the release.** Rejected: the runner's own `gh` command creates the draft with the workflow's token, so no outside code gets write access.
- **Trimming the bundled Java to the modules the app uses.** Not now: the default runtime works; trimming is a later size improvement only. This departs from high-level-design.md F11, which says "a bundled, trimmed Java runtime": the first releases ship `jpackage`'s default runtime, which is larger but needs no list of modules to keep up to date.

## Sources

- [Q1 A] The settled release, update check and free-only rules.
- [Q2 A] One guide file per computer in each zip.
- [Q3 A] The first release is 1.0.0.
- "Decided without asking" in `nfr-requirements-questions.md`.
- [scope] U2 tech-stack and cicd-pipeline; high-level-design F11; `gradle/libs.versions.toml`; `.github/workflows/build.yml`.

## Assumptions & Open Questions

- [assumption] JDK 21's `jpackage` makes the app image on the three build machines as it does today in CI's Java set-up, and refuses a macOS version whose first number is 0, which Q3 A's 1.0.0 avoids. The plugin's version is pinned in `gradle/libs.versions.toml` in Code Generation.
- None otherwise.
