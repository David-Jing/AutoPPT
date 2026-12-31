# Infrastructure Design Questions: u7-packaging

Unit U7 (kind `packaging`) has no server and no cloud resource of its own. Its infrastructure is the release workflow on GitHub's free build machines and the public release page that holds the zips. This stage writes `infrastructure-specification.md` (what runs where), `monitoring-design.md` (the local log line and the release check list), `cicd-pipeline.md` (the release workflow) and `traceability.json`. Inputs: U7's `security-design.md` (NFR Design, reviewed), `security-requirements.md` and `tech-stack-decisions.md`, `components.md`, `contract-summary.md`, team.md Deployment, today's `.github/workflows/build.yml` and `app/build.gradle.kts`.

Everything this stage needs is settled by earlier answers or is low-level build detail, so there is one question: confirm the list.

## Decided without asking (say if any should change)

- **The update check's time limit.** The connection check's short whole-call limit moves to one shared constant in `core`, used by both the connection check and `ReleaseChecker`. So the update check has the same short limit as the start-up connection check, with no number or setting of its own, and never the 5-minute limit the shared library's downloads use. The value is the one the connection check uses today. This settles the open point the NFR Design review raised.
- **The release workflow's shape.** `.github/workflows/release.yml` runs only on a pushed tag `v*.*.*`. A first job checks the tag against the build's version. Three build jobs (`windows-2025`, `macos-15`, `macos-15-intel`) each run `./gradlew build`, then the packaging task, and hand their zip to the last job as a short-lived workflow file (kept 1 day). The last job creates the draft release with `gh release create <tag> --draft`, titled "AutoPPT x.y.z", with the three zips attached.
- **Packaging task.** One Gradle task in `app` makes this computer's app image and zip into `app/build/release/`; it runs only in the release workflow and when the developer runs it by hand. `./gradlew build` does not make zips.
- **The licence check runs everywhere.** It is part of `./gradlew build`, so CI on every push and the release both stop on a library whose licence is not on the allowed list.
- **No new secret.** The release uses only the workflow's built-in token; there is no signing key, certificate or Apple account. `build.yml` keeps `contents: read`.
- **The log line for a tag that is not a version** is `result=failed` with `code=RELEASE_TAG_INVALID`, as any reply that cannot be used.
- **The release check list** (`docs/release-checklist.md`) also includes the three checks the review named: a look at each zip's font folder (only TeX Gyre Adventor and its licence), that each zip holds the licence list, and a text search of the message files and the three "Read me first.txt" files for "GitHub", "repo", "commit", "API", "token" and "deck".
- **Comments in code.** Code Generation updates `ReleaseCheckerPort`'s comment (it still says "Time limit 5 s") and the contract's port comment, to say the shared short limit and that the answer is empty when the release is not newer or has no zip for this computer.
- **Old releases are kept** on the release page, so rollback can mark an earlier one as latest.

## Q1. What your documents already answer

1. **One new workflow, no change to the build workflow.** A pushed tag that matches the build's version builds and tests on the three build machines CI already uses (Windows x64, macOS Apple Silicon, macOS Intel), makes one zip each, and puts them in a draft release; only that last job may write releases, and every action stays pinned to a fixed version. `build.yml` stays as it is. Source: U7 security-design S5; team.md Deployment.
2. **Free hosting only.** The zips live on AutoPPT's public release page; there is no cloud, no installer and no paid signing. Source: FR16.1; C-T3, C-T4, C-T8; NFR16.
3. **What operators reach.** The update check reads AutoPPT's public latest-release address, and Download opens the zip on the release page; operators never need a sign-in. Source: U7 security-design S1, S2.
4. **Monitoring is the local log only.** One line per update check in the app's log; nothing is sent anywhere. Source: U7 security-design S3; NFR10.
5. **Before each release** the developer works through `docs/release-checklist.md` (each zip opens, the version shown, an installed copy replaced with the service and settings kept, one real PPT made in Google Drive), then publishes the draft by hand. Source: U7 security-design S8; NFR13.3, NFR17.1.
6. **Rollback** is marking an earlier release as latest, or deleting the bad one. Source: team.md Deployment.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A (answered by the orchestrator under David's standing delegation, 2026-12-31)

## Consolidated Summary Confirmation

- Q1 A (answered by the orchestrator under David's standing delegation): one new release workflow and no change to `build.yml`; a pushed tag that matches the build's version builds and tests on the three build machines CI already uses (Windows x64, macOS Apple Silicon, macOS Intel), makes one zip each and puts them in a draft release, with only that last job allowed to write releases and every action pinned; the zips live on AutoPPT's free public release page, with no cloud, no installer and no paid signing; operators reach only the public latest-release address and the zip on the release page, with no sign-in; monitoring is one line per update check in the app's local log, with nothing sent anywhere; before each release the developer works through `docs/release-checklist.md` and publishes the draft by hand; rollback is marking an earlier release as latest or deleting the bad one.
- The "Decided without asking" list at the top of this file stands as written: the connection check's short limit becomes one shared constant in `core` that the update check also uses, never the 5-minute download limit, with no number or setting of its own; `release.yml` runs only on a `v*.*.*` tag, checks the tag first, builds on the three machines and creates the draft release "AutoPPT x.y.z" with `gh release create --draft`, passing the zips between jobs as files kept 1 day; one packaging task in `app` writes the app image and zip to `app/build/release/`, and `./gradlew build` makes no zips; the licence check runs in every `./gradlew build`; no new secret, only the workflow's built-in token, and `build.yml` keeps `contents: read`; a release tag that is not a version logs `result=failed` with `code=RELEASE_TAG_INVALID`; the release check list also checks each zip's font folder, the licence list in each zip and the forbidden words in the message files and the three guides; Code Generation updates the `ReleaseCheckerPort` comments; old releases are kept for rollback.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
