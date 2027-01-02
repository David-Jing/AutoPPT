# Build Instructions

How to build and check AutoPPT from a clean checkout. The per-Unit test commands are in each Unit's `code-generation/unit-test-instructions.md` (U1 to U7); each Unit's `code-summary.md` says what it built and its `code-generation-plan.md` holds its Testing Contract. This file does not repeat them.

## Prerequisites

| Need | Detail |
|---|---|
| Java | Nothing to install by hand. The Gradle wrapper provisions a Java 21 toolchain through the foojay resolver (`settings.gradle.kts`) |
| Gradle | The wrapper in the project (`./gradlew`, Gradle 9.9.3, checksum pinned). No global Gradle |
| Computer | macOS (Apple Silicon or Intel) or Windows x64; CI uses `windows-2025`, `macos-15` and `macos-15-intel` |
| Network | Needed only the first time, to download Gradle, Java and the libraries. No test calls a real service |
| Secrets | None. The build and the tests read no setup file and no `secrets.json` |

No environment variables, config files or local services are needed. Tests run headless (`java.awt.headless=true`) and log into each module's build folder.

## Where to build

On the developer's Mac, Gradle runs only in the scratch copy `/Users/david/Documents/AutoPPT-u3-scratch`, never in the project folder. Sync it first, as its own command:

```
rsync -ac --delete --exclude .git --exclude .gradle --exclude build --exclude .aidlc-sessions --exclude .aidlc-engine /Users/david/Documents/AutoPPT/ /Users/david/Documents/AutoPPT-u3-scratch/
```

CI builds the checkout directly (`.github/workflows/build.yml`).

## Build commands

1. Full build, the recorded verification command and the one CI runs:
   ```
   ./gradlew build --no-daemon
   ```
   It runs, per module: compile, Spotless (google-java-format), the dependency lock check, the tests, the `core` 80% line-coverage rule (`:core:jacocoTestCoverageVerification`), the font check (`:core:checkBundledFonts`), the licence check (`:app:checkLicense`, writes `licences.txt`) and the hymn migration's tests (`:app:migrationTest`).
2. To force every task to run again rather than come from the build cache: add `--rerun-tasks`.
3. Afterwards, on its own: `./gradlew --stop`.

## Build verification

- The command prints `BUILD SUCCESSFUL`.
- Test results: `<module>/build/test-results/test/*.xml` (and `app/build/test-results/migrationTest/`); reports in `<module>/build/reports/tests/`.
- Coverage: `core/build/reports/jacoco/test/jacocoTestReport.xml` and `html/`.
- Licence list: `app/build/reports/dependency-license/licences.txt`.

## Release build (not part of `build`)

- This computer's zip: `./gradlew :app:packageRelease --no-daemon`, into `app/build/release/AutoPPT-<version>-<computer>.zip`. On a Mac it signs the app ad hoc and checks the signature.
- A release: follow `docs/release-checklist.md`; the tag triggers `.github/workflows/release.yml`.

## Troubleshooting

| Problem | Fix |
|---|---|
| `spotlessJavaCheck` fails | Run `./gradlew spotlessApply --no-daemon` in the scratch copy, copy each changed file back to the project, sync again |
| The build prints "3 problems were found storing the configuration cache" | Expected: the licence plugin's three tasks cannot use the configuration cache (U7 code summary). The build is still green |
| A lock check failure after changing a dependency | `./gradlew dependencies --write-locks --no-daemon` in the scratch copy, then copy the changed `*/gradle.lockfile` back |
| A `--tests` filter finds no test | The build allows it (`failOnNoDiscoveredTests = false`); check the class name against the source tree |
| `packageRelease` says this computer is not supported | It runs only on Windows x64 and on a Mac |
