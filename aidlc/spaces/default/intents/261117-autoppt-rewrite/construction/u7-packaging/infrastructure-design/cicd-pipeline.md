# CI/CD Pipeline: u7-packaging

U7 adds one workflow, `.github/workflows/release.yml`, and one packaging task in `app`. U2's `build.yml` stays as it is and keeps building and checking every push and pull request to `main`, U7's code included. The release is the only deployment: a draft release with three zips, published by hand.

Inputs: U7 `security-design.md` (S5, S6, S7, S8), `security-requirements.md` (NFR4.1, NFR4.2, NFR15.1, NFR16.1, NFR17.1 to NFR17.3), `tech-stack-decisions.md`, `components.md`, `contract-summary.md`, U2 and U5 `cicd-pipeline.md`, team.md (Deployment, Testing Posture), today's `.github/workflows/build.yml`, `app/build.gradle.kts`, `build.gradle.kts`, and `infrastructure-design-questions.md` (Q1 A, answered by the orchestrator under David's standing delegation, and the "Decided without asking" list, confirmed "Looks correct"). U7 has no `performance-design`, `logical-components` or `functional-spec` (kind `packaging`, no Functional Design).

## The build workflow (unchanged)

On every push and pull request to `main`, and by hand, `build.yml` runs `./gradlew build` on `windows-2025`, `macos-15` and `macos-15-intel` with Temurin Java 21, `permissions: contents: read` and no secrets. U7's only change to what `./gradlew build` does is the licence check (below); it still makes no zip.

## Stages and gates inside `./gradlew build` for U7

| Stage | What it checks for U7 | Gate |
|---|---|---|
| Dependency lock check | The license-report plugin is a build plugin, not a library of the app; the app's runtime classpath entries in `app/gradle.lockfile` do not change | Fails on any unlocked change |
| Compile, Spotless | `core` (version rule, zip rule, the shared start-up time limit, `Startup`'s new result), `library` (`ReleaseChecker` replacing `FakeReleaseChecker`), `app` (the new-version screen and its view model, `AppInfo` reading the build's version) | Fails on an error or a violation (NFR14.1) |
| Tests | U7's tests (below) | Fails on any failure |
| Coverage | 80% line coverage on `core`, which now holds the version and zip rules and `Startup`'s change | Fails below 80% (NFR13.1) |
| Font check | `checkBundledFonts`; U7 adds no font | Fails on a new font file (NFR15.1) |
| Licence check | Every library on `:app`'s runtime classpath has a licence on the allowed list (Apache 2.0, MIT, BSD, EPL, Public Domain; any one of several counts); writes `licences.txt`. The bundled font's GUST licence is not on the list: the font is not a library, so the check never sees it, and `checkBundledFonts` covers it (Changed 2026-12-31, u7-packaging code-generation, Step 11) | Fails on any other licence (NFR16.1) |

## U7's tests on the runners

- **`core`, written first:** the version comparison and the zip rule (security-design S7).
- **`library`:** `ReleaseChecker` against WireMock, already in `library`'s tests: a newer release, a release with no usable zip for this computer, one failure; each checks its log line and that no `Authorization` header is sent. No test calls the real address or waits out the time limit.
- **`core`:** `Startup` with the scripted checker in `testFixtures`: a newer release gives the new-version result, continue carries on, a `TimedOut` failure carries on silently.
- **`app`:** the screen's view model without a window (Download opens the link and shows the next-step line; Continue and Escape go on). U2's `WordingTest` covers the screen's new message keys.

## The release workflow

`release.yml` runs only on a pushed tag matching `v*.*.*`, with `permissions: contents: read` at the top. Every action is pinned to a fixed commit, as in `build.yml` (`actions/checkout`, `actions/setup-java`, `gradle/actions/setup-gradle`, `actions/upload-artifact`, and `actions/download-artifact`, pinned in Code Generation).

| Order | Job | Runs on | What it does | Gate |
|---|---|---|---|---|
| 1 | Check tag | `macos-15` | After a checkout only (no Java or Gradle), reads the `version=` line of `gradle.properties` with a shell command and compares `v` + version with the tag (Changed 2026-12-31, u7-packaging code-generation, Step 11) | Stops the whole workflow before any zip when they differ (NFR17.1) |
| 2 | Build, three in parallel | `windows-2025`, `macos-15`, `macos-15-intel`, each after job 1 | `./gradlew build`, then the packaging task: `jpackage --type app-image` with `licences.txt` in its input so it sits inside the app, that computer's "README.txt" added beside the app (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1), on macOS `codesign --force --deep --sign -` then `codesign --verify`, then the zip (`ditto -c -k --keepParent` on macOS, a Gradle `Zip` task on Windows) into `app/build/release/`; the zip is uploaded as a workflow artifact kept 1 day | Any failed step fails the job and no draft is created (NFR4.1, NFR4.2, NFR15.1) |
| 3 | Draft release | `macos-15`, after all build jobs | Downloads the three zips and runs `gh release create <tag> --draft --title "AutoPPT x.y.z" --repo "$GITHUB_REPOSITORY"` with the three files, with `GH_TOKEN` set from the workflow's built-in token; it needs no checkout (Changed 2026-12-31, u7-packaging code-generation, Step 11); the only job with `permissions: contents: write` | NFR17.1, NFR17.2 |

The check-tag job uses `macos-15` (not `ubuntu-latest`) so the workflow uses only the pinned runner images the project already relies on.

## Deployment and environment promotion

1. The developer sets `version` in `gradle.properties` (1.0.0 for the first release; NFR17.3; Changed 2026-12-31, u7-packaging code-generation, Step 11), commits it to `main` and waits for `build.yml` to pass.
2. The developer pushes the tag `v` + that version.
3. `release.yml` makes the draft release.
4. The developer works through `docs/release-checklist.md` with the three zips (monitoring-design.md).
5. The developer publishes the draft by hand. From then on, operators' apps see the new version at their next start.

There is no other environment and no staged roll-out; the check list on the draft is the gate.

## Rollback

Mark an earlier release as latest on the release page, or delete the bad release. Old releases are never deleted by the workflow, so an earlier one is always there. Operators who already updated replace the app folder with the earlier zip by hand; their settings and service are kept (NFR11.1).

## Secrets in CI

None beyond the workflow's built-in token, which only the draft-release job can use to write. No signing key, certificate or Apple account. `build.yml` keeps `contents: read` and no secrets.

## Verification command

The recorded Construction Verification Command, `./gradlew build`, is the same command `build.yml` and each release build job run first, so U7's checkpoint check and CI agree. The release workflow itself is checked before its first real run by the developer's hand run of `./gradlew :app:packageRelease` on the Mac, opening the zip, and two reads in the release check list: the tag check (the tag must be `v` and the `version=` line of `gradle.properties`) and the permissions (only the draft-release job can write). Its first real run then checks the rest (Changed 2026-12-31, u7-packaging code-generation, Step 11).

## Sources

- [Q1 A] One new workflow, no change to `build.yml`; the draft, check and publish; rollback.
- "Decided without asking" in `infrastructure-design-questions.md`: the workflow's shape, the packaging task, the licence check in every build, no new secret, old releases kept.
- [scope] U7 NFR Design S5 to S8; U2 and U5 CI/CD pipelines; team.md Deployment.

## Assumptions & Open Questions

- [assumption] The pinned commits for `actions/download-artifact` and the license-report plugin version are chosen in Code Generation, as the other pins were: `actions/download-artifact` v8.0.2 at commit `9000827ccba6bdab643e8b6fd33ac0654aef8333`, and the license-report plugin 3.1.6 (Changed 2026-12-31, u7-packaging code-generation, Step 11).
- None otherwise.
