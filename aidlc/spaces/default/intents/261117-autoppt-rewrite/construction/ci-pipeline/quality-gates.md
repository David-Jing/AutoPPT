# Quality Gates

The gates CI enforces today, with what each one checks and where its number comes from. Every gate is a command already in the project; none is added here. Build and Test recorded each check passing (`construction/build-and-test/test-results.md`) and listed the targets behind them (`construction/build-and-test/build-and-test-summary.md`, Target Verification Matrix); each Unit's `code-generation/code-summary.md` says which of its tests a gate runs.

## Gates on every push and pull request to `main` (`build.yml`)

Each runs inside `./gradlew build` on all three runners; any failure fails the run.

| Gate | Passes when | Number from | Matrix rows |
|---|---|---|---|
| Compile | all modules compile with Java 21 | team.md Code Style (C-T1) | STYLE |
| Spotless | google-java-format finds no change | team.md Code Style | STYLE |
| Dependency lock | the resolved libraries match the checked-in lock files | U2 tech-stack-decisions | LOCK |
| Tests | every test passes, none errors | each Unit's Testing Contract | TESTS-ALL, UNIT-CMDS and the behaviour rows |
| Coverage | `core` line coverage at least 80% (`:core:jacocoTestCoverageVerification`) | team.md Testing Posture; every Testing Contract | COV-CORE |
| Fonts | only TeX Gyre Adventor and its licence are bundled (`:core:checkBundledFonts`) | NFR15 | FONTS |
| Licences | every library the app runs with has an allowed licence (`:app:checkLicense`, list in `app/src/release/allowed-licences.json`) | NFR16, U7 security-design S6 | LICENCE |
| Wording | no GitHub, repo, commit, API, token or deck on screen or in the guides (`WordingTest`) | NFR18 | WORDING |
| Migration tests | `:app:migrationTest` passes | U5 Testing Contract | TESTS-ALL |
| Platforms | the three runners pass | NFR4 | PLATFORMS |
| Time limit | each job finishes within 30 minutes | U2 cicd-pipeline | n/a |

The `dependency-submission` job in the same workflow is not a gate: it runs on a push to `main` only, beside `build`, and blocks nothing (`ci-config.md`; Changed 2027-01-02, ci-pipeline revision).

## When the gate applies (Q1 A)

| Change | The gate runs | Blocks the merge |
|---|---|---|
| A pull request to `main` (a topic branch, or a Dependabot update) | before the merge | by the developer's practice: merge only after a green run (no protection rule) |
| A small change committed straight to `main` | right after the push | no; a red run is fixed before the next change |

This is how Build and Test's "selected tests run in CI before merge" target (CI-BEFORE-MERGE, owned by this stage) is met: before merge for pull requests, and right after the push for the small changes team.md allows straight on `main`. Verdict: **Met**, with the rule above, by the developer's answer Q1 A.

## Gates on a release (`release.yml`)

| Gate | Passes when | Matrix rows |
|---|---|---|
| Tag check | the tag is `v` and the `version=` line of `gradle.properties` | RELEASE |
| Full build first | `./gradlew build` passes on each runner before it packages | RELEASE |
| Mac signature | `codesign --verify --deep --strict` passes on the ad-hoc signed app | SIGNATURE |
| One zip per computer | each `build` job uploads its zip (`if-no-files-found: error`) | ZIPS |
| Draft only | the release is created as a draft; only `draft-release` can write | RELEASE |
| Publish by hand | the developer works through `docs/release-checklist.md`, then publishes | RELEASE, REAL-PPT |

## Gates not used

| Gate | Why not |
|---|---|
| Branch protection on `main` | the developer's answer Q1 A |
| Security scan in CI | the developer's answer Q3 B: Dependabot security alerts by e-mail instead, blocking nothing, fed by the `dependency-submission` job (`ci-config.md`; Changed 2027-01-02, ci-pipeline revision) |
| Coverage on `google`, `esv`, `library`, `app` | team.md sets the floor on `core` only |
| Performance gate | no timing target remains (simplification of 2026-12-06) |
