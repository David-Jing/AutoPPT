# CI Pipeline Questions

CI already exists and works, so this stage records it and checks it rather than adding to it:

- `.github/workflows/build.yml` runs `./gradlew build` on `windows-2025`, `macos-15` and `macos-15-intel` on every push and pull request to `main`, and by hand. All three must pass.
- `.github/workflows/release.yml` makes the draft release from a `v*.*.*` tag, as used for the published v1.0.0.
- `.github/dependabot.yml` opens a pull request each week when a pinned action has a new version.

The last runs on `main` are green (Build for `48017a1`, Release for v1.0.0 at `2d98c52`). The tool, the artifact store (GitHub Releases, zip workflow artifacts kept 1 day) and the build checks are already decided in each Unit's `infrastructure-design/cicd-pipeline.md`, so they are not asked again.

Three things are left that change what you do or how changes reach `main`. Fill in each `[Answer]:` with a letter, or write your own answer after `X`.

## Q1. [Developer] How changes to `main` are checked

Today nothing stops a change from reaching `main` before its checks pass: the `main` branch has no protection rule (GitHub reports `protected: false`). Small changes are committed straight to `main` (team.md), so the Build run after the push is their check. Bigger changes go on a topic branch and are squash-merged after a green pull-request run, by your own practice. Every Unit's Testing Contract asks for the tests to run in CI before merge.

A. Keep it as it is: small commits are checked right after the push, and a red run is fixed before the next change; pull requests are merged only after a green run, by your practice. Nothing to set up (Recommended: you are the only developer, and this is what team.md says)
B. Turn on a protection rule for `main` that requires the three Build checks to pass before a merge. Every change, small ones too, then goes through a pull request. You set it once in GitHub's settings; I write the steps into `ci-config.md`
X. Other (please specify)

[Answer]: A

## Q2. [Developer] The weekly update pull requests for the pinned actions

Dependabot opens a pull request when one of the pinned actions (checkout, Java set-up, Gradle set-up, upload and download of artifacts) has a new version. Each one runs the Build checks, and you merge it.

A. Keep them weekly; you merge each one after its Build run is green (Recommended: small and frequent, and the pins stay current)
B. Make them monthly, so there are fewer to merge
C. Turn them off; you update the pins by hand when you choose
X. Other (please specify)

[Answer]: A

## Q3. [Developer] A security scan in CI

CI has no security scan today. The libraries are pinned and locked, their licences are checked in every build, and no secret is used in CI.

A. No scan in CI (Recommended: happy path, no new gate; the libraries only change when you change them)
B. Turn on GitHub's free Dependabot security alerts for this project: an e-mail when a library the app uses has a known problem; it blocks nothing. You switch it on once in GitHub's settings
C. Add a code scan (CodeQL) that runs on every pull request and reports findings
X. Other (please specify)

[Answer]: B, with one more job in `.github/workflows/build.yml` that sends the app's libraries to GitHub's dependency graph on every push to `main`, so the alerts can see them (Changed 2027-01-02, ci-pipeline revision, David: "Add the dependency-submission job")

## Consolidated Summary Confirmation

- Q1, how changes to `main` are checked: A. Keep it as it is. Small commits are checked by the Build run right after the push, and a red run is fixed before the next change; pull requests are merged only after a green run, by your practice. No protection rule is set.
- Q2, the weekly update pull requests: A. Keep them weekly; you merge each one after its Build run is green.
- Q3, a security scan: B, plus one job. Dependabot security alerts are on (you turned them on); they e-mail you about a known problem in a library the app uses and block nothing. GitHub does not read the Gradle build by itself (its dependency graph lists only the 5 pinned actions), so one new job in `.github/workflows/build.yml` sends the app's libraries to it: it runs only on a push to `main`, never on a pull request; it uses `gradle/actions/dependency-submission` at the same commit as the existing Gradle set-up pin (`e8fca55a`, v6.5.0, which includes it), the same Java 21 set-up, the open-source cache, and `contents: write` for that job only. The rest of `build.yml` keeps `contents: read`; no new secret or setting, and no other workflow changes. The to-do to check the Dependency graph page is dropped. (Changed 2027-01-02, ci-pipeline revision)

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
