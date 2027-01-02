# Security Design: u7-packaging

U7 adds no new security component. The update check uses U2's HTTP set-up and U2's logger with its `Redactor`; it never reads `secrets.json`. Operators are trusted. This design keeps the update check free of keys and personal data, keeps the "new version" screen from opening anything but this computer's zip of AutoPPT's latest published release, keeps releases unseen until the developer publishes them, keeps the release build's write access to one job, keeps every library in the zip free and listed, and keeps the screen and the first-run guides in plain words.

Inputs: U7 `security-requirements.md` (NFR2.1 to NFR18.1) and `tech-stack-decisions.md` (NFR Requirements, confirmed and reviewed), `contract-summary.md` (`ReleaseCheckerPort`, `ReleaseInfo`, `Version`, the time limits), `components.md` (`Startup`, `ReleaseChecker`, `ScreenViews`), the mockup M0c, U2's start-up code and build workflow, and `nfr-design-questions.md` (Q1 A, Q2 A, David's change "The 5-second limit should not be a hard requirements", and the "Decided without asking" list, confirmed "Looks correct"). U7 has no `performance-requirements.md` (kind `packaging`: NFR Requirements writes the security requirements and tech-stack decisions only) and no `functional-spec.md` (U7 has no Functional Design); the start-up behaviour comes from requirements FR16, the stories US16.1, US16.2, US18.9 and the mockup M0c instead.

## Decisions

### S1. The update check's one request (NFR2.1, NFR9.1, NFR10.1)

| Part | Design |
|---|---|
| Address | `GET https://api.github.com/repos/David-Jing/AutoPPT/releases/latest`, a constant in `ReleaseChecker`; no other address is called |
| Headers | `User-Agent: AutoPPT/<version>` and `Accept: application/vnd.github+json` only; no `Authorization`, no cookie, nothing from `secrets.json` or the setup file |
| Time limit | A short whole-call limit inside `ReleaseChecker`, the same value as U2's other start-up network calls use (U2's HTTP set-up), with no number or setting of its own; `Startup` adds no limit (Changed 2026-12-31, u7-packaging nfr-design, David: no hard 5-second limit) |
| Thread | It runs inside `Startup` on the start-up thread, never on the Swing thread (U2) |
| Redirects | Not followed, as in U2's adapters; any reply other than a readable 200 is a failure |
| Reply | Read with Jackson: `tag_name` and each asset's `name` and `browser_download_url`; nothing else is kept. The latest-release address already leaves out drafts and pre-releases (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1) |

### S2. What `ReleaseChecker` returns (NFR10.1, NFR13.1)

1. `tag_name` is parsed with `Version.parse`. A tag that is not a version, a draft or a pre-release (the endpoint already skips both), or a version not higher than the app's own (`core`'s comparison), gives nothing.
2. Every asset link that does not start with `https://github.com/David-Jing/AutoPPT/releases/download/` is dropped.
3. `core`'s zip rule names this computer's zip from `os.name` and `os.arch`: `AutoPPT-<version>-windows-x64.zip`, `AutoPPT-<version>-macos-arm64.zip` or `AutoPPT-<version>-macos-x64.zip`; any other computer has no zip. When no kept asset has that name, the answer is nothing.
4. Otherwise the answer is a `ReleaseInfo` with the version and a `downloadUrls` map holding only this computer's checked link. The screen opens that one entry and makes no choice of its own.

Any failure (no connection, the time limit, an error status, a reply that cannot be read) becomes `PortFailure` as U2's adapters map it, and `Startup` stays silent (FR16.5).

### S3. Logging (NFR9.1)

`ReleaseChecker` writes one INFO line per check through U2's logger: `update check result=<newer|not-newer|no-zip|failed> version=<x.y.z or none>`, with `kind=` and `code=` on a failure. No URL with a query, no reply body, no file path in the user's folders. The line is checked in `ReleaseChecker`'s three tests (S7); the other outcomes are covered by code review.

### S4. The "new version" screen (NFR8.1, NFR11.1, NFR18.1)

| Part | Design |
|---|---|
| How start-up reaches it | `Startup` reports a new release as one more next screen, `NewVersion(ReleaseInfo)` in `StartupResult`, after the update check and before reading the saved data. The start-up screen shows the message and the buttons in place of its status line; nothing else of start-up runs while it shows |
| Continue | `Startup.continueAfterNewVersion` runs the rest of start-up from where it stopped (the wizard, or the library refresh and the main window), as U2's Try again carries on with `retryDownload` |
| Text | "A new version of AutoPPT is available (x.y.z)", with Download and Continue (M0c). After Download is pressed, one more line shows under the message: "The new version is downloading in your web browser. To update, quit AutoPPT and follow README.txt in the new download." Download stays on (Q2 A; the guide's name changed (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1)). All text is in the app's message files |
| Download | `Desktop.browse` on the one link `ReleaseChecker` returned; the browser downloads the zip. The app writes nothing in its own folder |
| Keys | As the mockups' keyboard rule says: Enter presses the default button, Continue, which has the focus; Space presses the focused button; Tab and Shift+Tab move between Download and Continue; Escape means Continue (NFR8.1 is changed to match, below) |
| Colours | FlatLaf's theme colours only, so contrast follows the theme in light and dark |
| Every start | The screen shows at every start while a newer published release exists; nothing is remembered |
| View model | A small view model with no Swing type: Download opens the link and keeps the screen with the next-step line; Continue and Escape go on |

### S5. The release build (NFR4.1, NFR4.2, NFR15.1, NFR16.1, NFR17.1, NFR17.2, NFR17.3)

| Part | Design |
|---|---|
| Version | The build's `version` (1.0.0 for the first release) is written into the app at build time; `AppInfo` reads it instead of its own typed copy |
| Trigger | A second workflow, `.github/workflows/release.yml`, on a pushed tag `v*.*.*` |
| Tag check | Its first step compares the tag with `v` and the build's version and stops the workflow before any zip when they differ |
| Build jobs | One job each on `windows-2025`, `macos-15` and `macos-15-intel`, the images CI uses, with the same pinned actions and `permissions: contents: read`. Each runs `./gradlew build` first, then the packaging task |
| Packaging | `jpackage --type app-image` from the JDK 21 toolchain, with the app's runtime classpath, the bundled fonts and the launch options of today (no heap or core dumps). The licence list (S6) goes into jpackage's input, so it sits inside the app; the Java runtime keeps its own licence folder inside the app; that computer's "README.txt" is added beside the app (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1) |
| Zip layout | Every zip unpacks to one folder `AutoPPT`: on Windows `AutoPPT.exe`, `app/` and `runtime/`, on macOS `AutoPPT.app`, each with only "README.txt" beside it (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1). This departs from high-level-design F11, which drew the Mac zip as the app alone, because Q2 A puts the guide next to the app |
| Mac signature | `codesign --force --deep --sign -` (the free ad-hoc signature), then `codesign --verify`; the job fails if the check fails. The zip is made with `ditto -c -k --keepParent` |
| Draft release | A last job, the only one with `permissions: contents: write`, collects the three zips and runs the runner's own `gh release create <tag> --draft` with the workflow's built-in token. No third-party release action |
| Intel end | When GitHub retires `macos-15-intel` (August 2027), its job is removed; releases then hold two zips and the check stays silent on Intel Macs |

### S6. The licence list (NFR16.1)

The `com.github.jk1.dependency-license-report` plugin runs on `:app`'s runtime classpath and writes one plain text list, `licences.txt`, of every library with its licence. Its check fails the build when a library has no licence on the allowed list: Apache 2.0, MIT, BSD, EPL and Public Domain (Guice's `aopalliance`); the font is not a library, so its GUST licence is not on the list and `checkBundledFonts` covers it (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1); a library under several licences passes when any one is on the list. The check runs in `./gradlew build`, so CI and the release both stop on a bad licence. The migration's libraries (U5) are not on that classpath.

### S7. Tests (NFR13.1, NFR13.2)

| Where | Tests |
|---|---|
| `core`, written first | The version comparison: newer on a higher major, minor or patch; equal and older give nothing; a tag that is not a version gives nothing. The zip rule: each of the three computers gets its name; another computer gets none; a release without that name gets none |
| `library`, after the code | `ReleaseChecker` against WireMock: a newer release (the answer holds only this computer's link, and the request has no `Authorization`); a release whose zip link starts elsewhere or is missing (nothing); one failure (a 500, as `PortFailure`). Each checks its log line. No test waits out the time limit |
| `core`, after the code | `Startup` with a scripted checker: a newer release gives `NewVersion`; `continueAfterNewVersion` carries on to the next screen; a checker failing with `TimedOut` carries on silently |
| `app`, after the code | The screen's view model: Download opens the link and shows the next-step line, the screen stays; Continue and Escape go on |

### S8. The release check list (NFR13.3, NFR17.1)

`docs/release-checklist.md` in the project, used for every release before publishing: read the release workflow's tag check (first release); unzip and open each zip on its kind of computer; the version on the start-up screen; replace one installed copy and find the service and settings kept; one real PPT made in Google Drive with the zip about to be published; keyboard and contrast of the new screen in both themes; then publish by hand. From the second release: with the previous version installed, no prompt while the release is a draft, the prompt once it is published.

## Changes to earlier documents

- U7 `security-requirements.md` NFR8.1 now says Enter presses Continue, the default button, as the mockups' keyboard rule says (it said "Enter presses the focused button"); archived first and marked (Changed 2026-12-31, u7-packaging nfr-design).
- The mockup M0c now carries the next-step line after Download (Q2 A); archived first and marked.

## Sources

- [Q1 A] The settled update check, link, release build, settings and wording points, with David's change: no hard 5-second limit.
- [Q2 A] The next-step line after Download.
- "Decided without asking" in `nfr-design-questions.md`: where start-up waits, every start asks again, the keys, what `ReleaseChecker` returns, logging, the Mac zip layout, the Intel end, the release check list, no new security component.
- [scope] U7 NFR Requirements; contract-summary; components; mockup M0c; U2's `Startup` and build workflow.

## Assumptions & Open Questions

- [assumption] AutoPPT's releases stay public, so the check and Download need no key.
- None otherwise.
