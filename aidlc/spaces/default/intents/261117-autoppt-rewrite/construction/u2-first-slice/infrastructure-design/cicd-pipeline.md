# CI/CD Pipeline: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). U2 creates the build workflow that every later Unit relies on. The release workflow (a pushed version tag builds the zips and a draft release, published by hand) is U7's and is only named here.

Inputs: U2's `tech-stack-decisions.md` ("Build checks", Q2, Q3), `security-design.md`, `performance-design.md` (D2), `team.md` (Way of Working, Testing Posture, Deployment), and `infrastructure-design-questions.md` (Q1 to Q3).

## The build workflow

One file, `.github/workflows/build.yml`, in the AutoPPT repository [Q2].

| Part | Design |
|---|---|
| Triggers | `push` to `main`, `pull_request` to `main`, and `workflow_dispatch` (by hand) |
| Matrix | Three runners with explicit image labels, never `-latest`, so the image changes only with a commit: `windows-2025` (Windows x64), `macos-15` (Apple Silicon), `macos-15-intel` (Intel). `fail-fast: false`, so one failing runner does not cancel the others. CI covers current system images only; the oldest supported systems in NFR4.1 (Windows 10, macOS 12) are covered by the manual pre-release check |
| Java | Temurin 21 through `actions/setup-java` |
| Gradle | `gradle/actions/setup-gradle` with `cache-provider: basic` (the MIT-licensed cache, not the default proprietary "enhanced" provider), which validates the Gradle wrapper and caches downloads and the Gradle build cache. The build cache is on (`org.gradle.caching=true` in `gradle.properties`). The wrapper pins Gradle 9.9.3 with `distributionSha256Sum` in `gradle/wrapper/gradle-wrapper.properties`, so a changed distribution fails (changed 2026-12-05, review S-09) |
| Command | `./gradlew build`, the same recorded verification command the developer runs locally |
| On failure | Upload the test reports and the JaCoCo report of each module as an artifact named by runner, kept 7 days. The Gradle build wires each module's `test` task to be finalized by its JaCoCo report (`finalizedBy`), so the report exists even when a test fails |
| Concurrency | One run per pull request: a newer push to the same pull request cancels its older run. Runs on `main` are never cancelled, so every push to `main` has its own result |
| Time limit | 30 minutes per job |
| Pass rule | A run passes only when all three runners pass. Small changes are committed straight to `main` (team.md Way of Working), so the run on `main` is their check, and a red run is fixed before the next change. For a bigger change on a topic branch, the developer opens a pull request and squash-merges after its run is green; this is the developer's practice, not a stated team rule (see Assumptions) |

## What `./gradlew build` checks

The steps run in Gradle's order for every module; any failure fails the job.

| Step | Gate | Source |
|---|---|---|
| Dependency lock check | A resolved version that differs from the checked-in lock files fails the build | tech-stack-decisions Q2 |
| Compile (Java 21 toolchain) | Any compile error | NFR4.1 |
| Spotless check (google-java-format) | Any formatting violation | NFR14.1 |
| Tests (JUnit 5, AssertJ, WireMock in-process, hand-written fakes) | Any failing test. No test calls a real service, and the scaled `TimeLimits` exist only in `testFixtures` (performance-design D2) | NFR13.2, NFR2.10 |
| System-specific tests | The owner-only folder and file checks run on each runner's own system (security-design S1) | NFR9.1, NFR9.2 |
| Guard tests | The UI-wording search (no "GitHub", "repo", "commit", "API", "token", "deck"), the no-console-output test, the single-writer test for `secrets.json`, and the no-limit-override scan | NFR18.1, security-design S3, S8 |
| JaCoCo | Line coverage on `core` below 80% fails the build; no floor on other modules | NFR13.1 |
| Font check | The bundled font list holds only TeX Gyre Adventor and its licence | NFR15.1 |

## Security of the workflow

| Part | Design |
|---|---|
| Permissions | `permissions: contents: read` at workflow level; nothing else [Q3] |
| Secrets | None. The build needs no key or token because every test uses fakes; no repository secret is created [Q3] |
| Action pinning | Every action is pinned to a full commit SHA, with its version in a comment (for example `# v4.2.2`) [Q3] |
| Updates | `.github/dependabot.yml` with the `github-actions` ecosystem only, weekly. Library upgrades stay deliberate changes to the version catalog and lock files (tech-stack-decisions Q2) |
| Forks | Pull requests from forks run with no secrets and a read-only token (the GitHub default) |
| Checkout | `actions/checkout` with `persist-credentials: false` |

## Deployment strategy, promotion and rollback

There is no server to deploy to, so there is no blue-green, canary or rolling deployment.

| Part | Design | Owner |
|---|---|---|
| Promotion | A green `main` is the only promotion step in U2. For a release, a pushed `vMAJOR.MINOR.PATCH` tag builds the three zips and a draft GitHub release; the developer checks the zips and publishes by hand, and users see the update prompt only after that | U7 (team.md Deployment) |
| Rollback | Mark an earlier release as latest, or delete the bad release; the app reads only the latest published release | U7 (team.md Deployment) |
| Production gate | The legacy app stays usable until the new one has been used on 4 consecutive Sundays | team.md Deployment |
| Feature flags | None | — |
| Artifacts | U2 keeps only the failure reports above; the zips are U7's | U7 |

## Secrets outside CI

The Google client ID and secret, the ESV key and the library token are given to operators in the setup file and kept only in each user's `secrets.json`. They are never in the repository, the workflow, or a CI secret. `docs/google-setup.md` describes the Google project set-up without any secret value [Q5].

## Sources

- [Q1] The build command and what it checks, as the documents already decided.
- [Q2] One workflow on push and pull request to `main` and by hand, three runners, reports on failure, all must pass.
- [Q3] Read-only permissions, no secrets, actions pinned to commit SHAs, Dependabot for actions only.
- [Q5] The client ID and secret never in the repository or CI.
- [scope] Requirement ids from U2's NFR files.

## Assumptions & Open Questions

- [assumption] The labels `windows-2025`, `macos-15` and `macos-15-intel` are still offered by GitHub when the workflow is written in Code Generation; if one is gone, the nearest explicit label for the same system and processor is used.
- [assumption] Topic branches go through a pull request with a green run before the squash merge. team.md requires topic branches and squash merges but no pull request; this is the developer's working practice.
- [assumption] The 30-minute job limit is a working value; U2's build is expected to take well under 10 minutes.
- None otherwise.
