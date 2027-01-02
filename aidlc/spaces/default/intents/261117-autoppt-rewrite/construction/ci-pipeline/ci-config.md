# CI Configuration

AutoPPT's CI already exists in the project and is used as it is. This document records it and checks it against what Build and Test recorded (`construction/build-and-test/build-and-test-summary.md`, `construction/build-and-test/test-results.md`) and against each Unit's `code-generation/code-summary.md` and `infrastructure-design/cicd-pipeline.md`. Nothing new is added to the workflows. The developer's answers are in `ci-pipeline-questions.md` (Q1 A, Q2 A, Q3 B, summary confirmed).

## Tool and files

| File | What it does | Designed in |
|---|---|---|
| `.github/workflows/build.yml` | Builds and tests every push and pull request to `main`, and runs by hand | U2 `cicd-pipeline.md`; unchanged by U3 to U7 |
| `.github/workflows/release.yml` | Makes a draft release with one zip per computer from a `v*.*.*` tag | U7 `cicd-pipeline.md` |
| `.github/dependabot.yml` | Opens a pull request each week when a pinned action has a new version | U2 `cicd-pipeline.md` |

CI tool: GitHub Actions, on GitHub's hosted runners. Artifact store: GitHub Releases for the published zips; workflow artifacts for the zips between the release jobs (kept 1 day) and for test reports after a failed build (kept 7 days). No container registry or package repository is used.

## The build workflow (`build.yml`)

| Setting | Value |
|---|---|
| Triggers | `push` and `pull_request` to `main`; `workflow_dispatch` |
| Runners | `windows-2025` (Windows x64), `macos-15` (Apple Silicon), `macos-15-intel` (Intel); explicit images, never `-latest`; `fail-fast: false`, so each runner reports |
| Permissions | `contents: read`; no secrets |
| Concurrency | A newer push to the same pull request cancels its older run; every run on `main` has its own result |
| Steps | checkout (`persist-credentials: false`), Temurin Java 21, Gradle set-up with the open-source `basic` cache and wrapper validation, `./gradlew build`, test and coverage reports uploaded only on failure |
| Time limit | 30 minutes per job |
| Pass rule | All three runners pass |

`./gradlew build` is the same command Build and Test ran and recorded as the Construction Verification Command (`build-instructions.md`). It runs compile, Spotless, the dependency lock check, the tests, the `core` 80% line-coverage rule, the font check, the licence check and the migration tests (`test-results.md`: 1,533 tests passed, `core` 96.8%).

## The release workflow (`release.yml`)

| Job | Runs on | What it does |
|---|---|---|
| `check-tag` | `macos-15` | Checkout only; stops the workflow unless the tag is `v` and the `version=` line of `gradle.properties` |
| `build` | the same three runners, after `check-tag`, `fail-fast: true` | `./gradlew build`, then `./gradlew :app:packageRelease` (on a Mac: ad-hoc signature and `codesign --verify`), uploads that computer's zip |
| `draft-release` | `macos-15`, after all `build` jobs | Downloads the three zips and runs `gh release create <tag> --draft` with `--repo` and the workflow's own token |

`contents: read` at the top; `contents: write` on `draft-release` only. The developer publishes the draft by hand after `docs/release-checklist.md`. The Intel zip is still built, though no operator uses an Intel Mac (Build and Test Q1 B).

## Pinned actions

| Action | Commit | Version |
|---|---|---|
| `actions/checkout` | `3d3c42e5aac5ba805825da76410c181273ba90b1` | v7.0.1 |
| `actions/setup-java` | `d1374f8ac74474200d16ef8ecee22c7ae7a51880` | v6.3.0 |
| `gradle/actions/setup-gradle` | `e8fca55a592a1b6a1217db26eec54c8faaf5aceb` | v6.5.0 |
| `actions/upload-artifact` | `cf430e030ddbb5b0abf93d22962f4752f3646cd9` | v7.0.2 |
| `actions/download-artifact` | `9000827ccba6bdab643e8b6fd33ac0654aef8333` | v8.0.2 (release only) |

Both workflows use the same commits. Dependabot's weekly pull requests move them forward (Q2 A).

## Branch and merge practice (Q1 A)

Trunk-based on `main`, as team.md says. Small changes are committed straight to `main`, and the Build run after the push is their check; a red run is fixed before the next change. Bigger changes go on a short-lived topic branch and are squash-merged after a green pull-request run. `main` has no branch protection rule, by the developer's choice.

## What the developer does

| When | What |
|---|---|
| Every push to `main` | Look at the Build run; fix a red run before the next change |
| A pull request, including a Dependabot one | Merge it only after its Build run is green on all three runners |
| A release | Follow `docs/release-checklist.md` |
| Once, now (Q3 B) | Turn on Dependabot security alerts, as below |

### Turning on Dependabot security alerts (once)

1. On GitHub, open the AutoPPT project, then **Settings**.
2. Under **Security**, open **Advanced Security** (named **Code security** on some accounts).
3. Check that **Dependency graph** is on, then choose **Enable** beside **Dependabot alerts**.
4. Open the **Insights** tab, then **Dependency graph**, and check that it lists the app's libraries (for example Guice, FlatLaf, Jackson, Logback). If it lists none, the alerts have nothing to look at: tell me, and we decide then whether to add the one-step dependency upload GitHub offers for Gradle.

The alerts arrive by e-mail and block nothing. Leave **Dependabot security updates** (the automatic fix pull requests) off: library upgrades stay deliberate changes to the version catalog and lock files, as `dependabot.yml` says.

## Checked against the recorded runs

From GitHub's public data on 2027-01-02:

- Build on `main` at `48017a1`: success.
- Release for `v1.0.0` at `2d98c52`: success; the Build run for the same commit also passed.
- An earlier Build and Release pair at `10939e8` failed, and the next pair at `7419660` passed.
- `main` reports `protected: false`, matching Q1 A.
