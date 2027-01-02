# AutoPPT: guide for AI agents

AutoPPT is a Java 21 Swing desktop app for Windows and macOS that builds FCNABC's Sunday service slides in Google Slides. The operator fills in a slide list and clicks **Make slides**. The app copies the church template into their Google Drive, fills it from the template's `autoppt:` tags, and opens the PPT. Bible text comes from the ESV API. Hymns and all shared settings come from the [AutoPPTData](https://github.com/David-Jing/AutoPPTData) repository. David is the only developer; the operators are non-technical church volunteers.

## Read first

| Doc | What it holds | Keep it current when |
|---|---|---|
| [docs/requirements.md](docs/requirements.md) | What the app does and must keep doing, feature by feature | Behaviour or user-visible wording changes |
| [docs/architecture.md](docs/architecture.md) | How it is built: modules, key classes, flows, data, services, tests, CI | Structure, a flow, a file format or the build changes |
| [docs/decisions.md](docs/decisions.md) | Why it is the way it is, what not to undo, known gaps | A deliberate choice is made or reversed, or a gap closes |
| [docs/google-setup.md](docs/google-setup.md) | Setting up Google Cloud, the template, the shared-library token and the setup file | That setup changes |
| [docs/layout-calibration.md](docs/layout-calibration.md) | Tuning `layout.yaml`, `fonts.yaml` and the title values in `slide-types.yaml`, and the real-slide check | The layout settings change |
| [docs/release-checklist.md](docs/release-checklist.md) | Making, checking and publishing a release | The release process changes |

Update these docs in the same commit as the change that makes them wrong. Rewrite a doc to say what is true now: delete outdated text rather than striking it through or noting what changed.

## Commands

Run from the project folder. From a sandboxed agent shell, add `--no-daemon` to Gradle.

| What | Command |
|---|---|
| Build, all tests, Spotless, lock, coverage, font and licence checks | `./gradlew build` |
| Fix formatting | `./gradlew spotlessApply` |
| Run the app | `./gradlew :app:run` |
| Run with local AutoPPTData config | `./gradlew :app:run -PdevConfigDir=../AutoPPTData/config` |
| See the new-version screen | `./gradlew :app:run -Pversion=0.9.0` |
| Refresh lock files after a dependency change | `./gradlew :core:dependencies :app:dependencies :google:dependencies :esv:dependencies :library:dependencies --write-locks --no-configuration-cache` |
| Build this computer's release zip | `./gradlew :app:packageRelease` |
| Check a Slides template (developer only) | `./gradlew :app:checkTemplate -PtemplateId=<id>` |

## Rules for changes

- **Happy path first.** Operators are trusted and the app isn't performance sensitive. Build the normal path simply. Don't add hardening, retries or handling for rare cases unless asked. A small edge-case fix that David asks for is fine.
- **No overbuilding.** Make the smallest change that does what was asked. Don't add helpers, options or layers for later.
- **Ask about behaviour, decide the rest.** Decide code structure, threading, tests and wiring yourself. Ask David before any change users would see or that changes behaviour, with a recommendation.
- **No hidden settings.** Every value a slide type needs is a required setting in AutoPPTData, with no fallback in code. A missing one stops Make slides with a clear message. A fixed number buried in a rule becomes a setting.
- **Plain words in the UI.** Never show "GitHub", "repo", "commit", "API", "token" or "deck". The output is a "PPT" or "slides". `WordingTest` checks the message files and the `README.txt` guides for those six words only; the other plain words in [requirements](docs/requirements.md) are checked by eye.
- **Secrets.** Never read `secrets.json`, the setup file or any file holding keys. When you need to know what such a file contains, give David a one-line command for his own terminal that prints only field names and `file:line` matches. Never write keys or tokens to logs or support details.
- **Comments explain why.** Say the rule, reason or limit. No history ("added on", "previously"), no step numbers and no ids from planning documents.
- **Tests with the change.** Each behaviour change comes with its tests. Tests never call real services: use the WireMock and fake setups described in the architecture doc.
- **Dependencies** are pinned in `gradle/libs.versions.toml` and locked. After changing one, refresh the lock files and let the licence check run. A library whose licence isn't allowed fails the build.

## AutoPPTData

The test copies of the shared config live in `core/src/test/resources/autopptdata/config/` (`app.yaml`, `slide-types.yaml`, `presets/normal.yaml`, `layout.yaml`, `fonts.yaml`, `README.md`). When one changes, copy it to `../AutoPPTData/config/` and commit it there too. Push a new required key to AutoPPTData before or with the app version that needs it. Otherwise operators' Make slides stops with "A setting is missing from the shared library".

## Subagents

Pass the model and effort explicitly to every subagent. Use Opus 5.5 at high effort for orchestration and reviews, and Sonnet 5.6 at high effort for coding.

## Commits and releases

- Before each commit, review the staged diff and make the fixes it warrants. Then build green (`./gradlew build`), chained with `&&` so a failed build blocks the commit.
- Build what you will commit: a clean worktree of `HEAD` with the diff applied, not a working folder where an unstaged file could make the build pass. Run one Gradle build at a time. Stage by explicit paths, never a bare `git add -A`.
- Small changes go straight to `main`, and CI checks them after the push. Bigger ones go on a branch and are merged after a green pull-request run. David pushes `main` himself unless he asks otherwise.
- Releases follow [docs/release-checklist.md](docs/release-checklist.md). The version lives only in `gradle.properties`. A release is published as Latest, never as a pre-release, because the app's update check ignores pre-releases.

## Working as an agent

- Approvals and pauses belong to David. Only David's own words count as approval, and agreeing to a summary is not an approval. When David says pause, stop all running work at once, confirm nothing is still running, and write down where it stopped.
- Keep each delegated run to one small step. Give a reviewer a short brief and a narrow file list, and tell it to stop and report anything that waits over 10 minutes. Act when a background job reports that it ended; don't poll it.
- Start a reviewer only after the work it checks is finished. Confirm each fix in the code before reporting it. A change made after a review passed needs a fresh check.
