# Code Summary: u7-packaging

Covers Steps 1 to 12 of `code-generation-plan.md`. Step 13 is David's: the hand run of the packaging task on the Mac, the first release `v1.0.0`, and the walk-through of the new-version screen.

## What was built

### core

- `autoppt.core.startup.StartupTimeLimit.SHORT_CALL`: the one short time limit of the start-up network calls (5 s, the value the connection check already used). The connection check and the update check both use it; neither has a number of its own.
- New package `autoppt.core.update`: `Platform` (the three computers, read from `os.name` and `os.arch`, and each one's zip name) and `ReleaseChoice` (the sealed outcome `Newer`, `NotNewer`, `NoZip`, `BadTag`, with the version comparison and the link-prefix rule). Both written test-first.
- `Startup` stops at `StartupResult.NewVersion(ReleaseInfo)` when a newer release with this computer's zip is published; `continueAfterNewVersion` runs the rest of start-up. A failed or empty update check carries on silently, as before.
- The comments of `ReleaseCheckerPort` and `ConnectivityProbe` name the shared limit instead of 5 s.
- Test fixtures: `ScriptedReleaseChecker` answers a newer release with one Apple Silicon link.

### google

- `HttpsConnectivityProbe` uses `StartupTimeLimit.SHORT_CALL`; its own `TIMEOUT` is removed.

### library

- `ReleaseChecker` replaces U2's `FakeReleaseChecker` (deleted with its test). One request with no key to `https://api.github.com/repos/David-Jing/AutoPPT/releases/latest` within the shared limit, no redirects, only the `User-Agent: AutoPPT/<version>` and `Accept` headers. It reads the tag and the files of the reply and lets `ReleaseChoice` decide. One INFO log line per check: `update check result=<newer|not-newer|no-zip|failed> version=<x.y.z or none>`, with `kind=` and `code=` on a failure.

### app

- The start-up screen's `NEW_VERSION` phase: "A new version of AutoPPT is available (x.y.z)" with Download and Continue. Download opens the link in the browser, shows the line "The new version is downloading in your web browser. To update, quit AutoPPT and follow README.txt in the new download." and keeps the screen. Continue is the default button with the focus; Escape means Continue. Four new texts in `messages.properties`.
- `AppInfo.VERSION` is read from `autoppt/app/version.properties`, which the build writes from `version=1.0.0` in `gradle.properties`.
- `app/build.gradle.kts`: the `versionFile` task, the licence list and check (`check` depends on `checkLicense`), and the `packageRelease` task.
- `app/src/release/`: `allowed-licences.json` and the three "README.txt" guides (`guides/windows-x64.txt`, `macos-arm64.txt`, `macos-x64.txt`).

### Build, release and documents

- `gradle.properties` holds the one version; the root `build.gradle.kts` no longer sets one. `gradle/libs.versions.toml` pins the licence-report plugin 3.1.6.
- `.github/workflows/release.yml`: on a pushed `v*.*.*` tag, `check-tag` (checkout only; the tag must be `v` and the `version=` line of `gradle.properties`), then `build` on `windows-2025`, `macos-15` and `macos-15-intel` (`./gradlew build`, `./gradlew :app:packageRelease`, upload the zip for 1 day), then `draft-release` (download the three zips, `gh release create` as a draft with `--repo` and `GH_TOKEN`). `contents: read` at the top; `contents: write` on `draft-release` only. Every action is pinned to a commit; `actions/download-artifact` v8.0.2 is `9000827ccba6bdab643e8b6fd33ac0654aef8333`, the others are `build.yml`'s.
- `docs/release-checklist.md`: set the version; before the first release, the hand run of the packaging task and the two reads of `release.yml` (the tag check, and that only `draft-release` can write); push the tag; check each zip on its kind of computer; one real PPT in Google Drive; publish by hand; see the new-version screen by keyboard and in both themes; rollback.
- Step 11 design changes, each archived first to `archive/2026-12-31-u7-packaging-code-generation-step-11/` and marked (Changed 2026-12-31, u7-packaging code-generation, Step 11): `infrastructure-design/monitoring-design.md` (the two first-release reads), `cicd-pipeline.md` (how the tag check and the draft job work, the version in `gradle.properties`, the first-release checks, the chosen pins, GUST off the licence list), `traceability.json` (NFR14.1, NFR15.2, NFR16.2 added; NFR17.3's target corrected). Step 1 archived and changed `inception/contract-design/contract-summary.md` (the no-zip case of `ReleaseCheckerPort`).

## Decisions made while building

- **`ReleaseChoice` is the sealed type itself**, with `choose` as its static method; a newer release's one link is kept under the computer's name, for example `macos-arm64`.
- **A tag that is not a version** is thrown as `Malformed` with code `RELEASE_TAG_INVALID`, so the port returns empty only for "not newer" and "no zip". Replies other than 200 and 5xx are `Unexpected`.
- **`ReleaseChecker`'s test constructor** takes the address, the computer and a log sink, as `HymnStore` does.
- **After Continue**, the screen shows "Checking for updates…" while the hymn library refresh runs, the line a normal start shows at that point.
- **The version file is written by its own task** (`versionFile`, a `WriteProperties` task into a generated resources folder), not filled in by `processResources` as the plan said: both ways of filling it in there failed Gradle's configuration cache.
- **The licence plugin's three tasks are marked not compatible with the configuration cache.** Plugin 3.1.6 keeps the Gradle project in its tasks. Every `./gradlew build` therefore runs without that cache and prints "3 problems" as a warning; it stays green.
- **GUST is not on the allowed licence list.** The check sees only libraries on the app's runtime classpath, and the font is not one; `checkBundledFonts` covers the font. The list uses the plugin's standard names: Apache 2.0, MIT, BSD 2- and 3-clause, EPL 1.0 and 2.0, Public Domain.
- **The files beside the app are merged with `ditto`.** They are gathered in `app/build/release/extra` and then merged next to the app, because a Gradle copy into the folder `jpackage` wrote would empty it first. On Windows the `Zip` task takes both folders.
- **The Mac zip carries no Mac file attributes** (`ditto --norsrc --noextattr --noqtn`), so no `._` files appear on other computers. The signature still verifies after unzipping.
- **The tag check reads `gradle.properties` with `sed`**, so its job needs only a checkout (review R-02). The draft job needs no checkout (review R-01).
- **The release check list** also says how to see the new-version screen for the first release (`./gradlew :app:run -Pversion=0.9.0`), which the plan's Step 13 describes.
- **Step 13 feedback 1 (2027-01-01).** The zip's top level holds only the app and `README.txt` (renamed from "Read me first.txt"). `licences.txt` goes into jpackage's input, so it sits inside the app, before the Mac signature; the extra top-level `legal/` copy is gone, because the bundled runtime keeps its own licence notices inside the app. R-01 and R-03 are fixed in the design documents.
- **Walk-through (Step 13), approved 2027-01-01:** David's words "All checks pass, approve the walk-through". Tested by hand: the Apple Silicon zip and the Windows zip (first-time set-up and one slide made), v1.0.0 published as latest, and the new-version screen with `-Pversion=0.9.0`, Download included. The Intel zip's layout was checked, but it was not opened on an Intel Mac.

## Test coverage

Final green build (`./gradlew build --no-daemon --rerun-tasks` in the scratch copy, 2026-12-31): no failures, no skips.

| Module | Tests | U7's tests |
|---|---|---|
| core | 885 | `PlatformTest` 6 and `ReleaseChoiceTest` 9 (test-first); `StartupTest` +4 |
| app | 443 | `StartupViewModelTest` +4; `AppInfoTest` 2; `WordingTest` +2 (the guides) |
| app migrationTest | 44 | none |
| google | 82 | `HttpsConnectivityProbeTest` unchanged, green with the shared limit |
| library | 53 | `ReleaseCheckerTest` 3 (WireMock); `FakeReleaseCheckerTest` 2 deleted |
| esv | 26 | none |

`core` line coverage is 96.8% (3,864 of 3,990 lines), above the 80% floor; `autoppt.core.update` covers 36 of 37 lines. The licence check ran and passed in the same build. No test calls the real release address or waits out a time limit.

## How to run

- U7's tests and the full check: see `unit-test-instructions.md`; the end-of-step check is `./gradlew build`.
- This computer's release zip: `./gradlew :app:packageRelease`, which writes `app/build/release/AutoPPT-<version>-<computer>.zip`. On this Mac it made `AutoPPT-1.0.0-macos-arm64.zip`, 66 MB, holding only `AutoPPT/AutoPPT.app` and `AutoPPT/README.txt`, with `licences.txt` in `AutoPPT.app/Contents/app/` (Step 13 feedback 1: 69 MB, `codesign --verify --deep --strict` passed).
- A release: follow `docs/release-checklist.md`.

## Tests not executed in this stage

- **The release workflow** (`release.yml`): not run, because it runs only on a pushed version tag. It was parsed as YAML and read against `cicd-pipeline.md`, and its tag-check script was run by hand with `v1.0.0` (passes) and `v1.0.1` (stops). actionlint is not installed. Its first run is David's first release (Step 13).
- **The packaging task on Windows and on an Intel Mac**: no such computer here. It ran once on this Apple Silicon Mac; the other two zips are first made by the release workflow.
- **Opening the packaged app, and the new-version screen on a real screen** (keyboard and contrast in both themes): David's hand run and walk-through in Step 13.

## Deviations from the plan

- Step 7: the version file comes from the `versionFile` task, not from `processResources` (above).
- Step 8: the licence tasks run without the configuration cache, and GUST is not on the allowed list (above).
- Step 9: the `extra` folder and `ditto` merge, and the zip without Mac file attributes (above).
- Step 11: the release check list also names the first-release way to see the new screen; the infrastructure `traceability.json` also has NFR17.3's target corrected to `gradle.properties`.
