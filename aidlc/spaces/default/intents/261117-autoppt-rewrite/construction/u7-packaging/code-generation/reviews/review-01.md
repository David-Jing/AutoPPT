## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-31T05:24:30Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u7-packaging/nfr-design/security-design.md > S6. The licence list | S6 still says the allowed list holds the font's GUST licence. The built list (`app/src/release/allowed-licences.json`) leaves GUST out, and `cicd-pipeline.md` was changed in Step 11 to say why (the font is not a library, so the check never sees it). The approved plan's Step 8 also still names GUST. The design documents now disagree on what the licence check allows. | Archive `security-design.md` first, then change S6 to match `cicd-pipeline.md` (GUST is not on the list; `checkBundledFonts` covers the font), marked (Changed 2026-12-31, u7-packaging code-generation). | New |
| R-02 | Minor | app/src/main/java/autoppt/app/startup/StartupScreen.java > the frame size (`setSize(420, 240)`, `setResizable(false)`) with the new `nextStep` line | After Download, the start-up window shows the name, the version, the new-version message and the next-step line (about 120 characters, wrapping to about three lines at the 372-pixel text width) above the buttons, in a fixed 420 by 240 window that cannot be resized. By my estimate this only just fits, and on a larger system font or the Windows title bar the last line of the instruction could be cut off. Nobody has seen the screen on a real display yet. | In David's Step 13 walk-through, check on the Mac and on Windows that the whole next-step line is visible after Download. If it is cut off, make the window taller on the new-version screen. | New |
| R-03 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u7-packaging/nfr-design/security-design.md > S1, row "Reply" | S1 says the reply's `draft` and `prerelease` fields are read. `ReleaseChecker.fetch` reads only `tag_name` and each asset's `name` and `browser_download_url`, and relies on the latest-release address leaving out drafts and pre-releases, which S2 item 1 also says. The behaviour is fine, but the design names fields the code does not read. | Either drop `draft` and `prerelease` from S1's "Reply" row (archived and marked), or leave it and accept the small difference. No code change is needed. | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor fire traceability --stage code-generation` on `u7-packaging/code-generation/traceability.json` | PASS (fire 34c2bb42) | Upstream IDs and targets resolve. |
| `./gradlew build` (Construction Verification Command) | Not run by me | The brief says Gradle must not run in the project folder. I relied on the reported green scratch-copy build: core 885, app 443, migrationTest 44, google 82, library 53, esv 26, no failures, licence check passed, core 96.8% line coverage. |
| Read-only check of the Mac app image built in the scratch copy (`AutoPPT.app/Contents/runtime/Contents/Home/release`) | Its runtime includes `jdk.crypto.ec`, `java.net.http`, `java.desktop`, `jdk.localedata` and `jdk.charsets` | The default jpackage runtime has what HTTPS and the Swing UI need, so I raised no finding about missing runtime modules. |
| Read-only check of the scratch copy's `licences.txt` | Lists aopalliance as PUBLIC DOMAIN and Logback as EPL 2.0 or LGPL 2.1 | The check passes a library with several licences on any one of them, as S6 says. |
| actionlint | Not run (not installed, must not be installed) | I read `release.yml` by hand. The trigger is `v*.*.*`. The workflow default is `contents: read`, and only `draft-release` has `contents: write`. The pins are the same commits as `build.yml`, plus `download-artifact` v8.0.2 as recorded in `cicd-pipeline.md`. The tag check reads `version=` from `gradle.properties` through an env var (no injection). The job order is check-tag, then the build matrix, then draft-release. All of this matches `cicd-pipeline.md`. |

### Summary

U7 matches the approved design on the normal path. The update check makes one request with no key. Start-up stops at `NewVersion` before reading the saved data, and Continue picks up from that point. The version comes from one `version=` line used by the app and the tag check. The licence check runs in `build`. `packageRelease` and `release.yml` follow S5 and `cicd-pipeline.md`. The three findings are minor: two places where the design documents disagree with each other or with the code, and one screen-fit check to add to David's walk-through.
