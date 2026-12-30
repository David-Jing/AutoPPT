# NFR Requirements Questions: u7-packaging

Unit U7 (kind `packaging`) makes the release: the zipped app for each computer, the update check and its "new version" screen, the licences and the first-run guide (`unit-of-work.md` U7; FR16; NFR15 to NFR17). U7 has no Functional Design of its own, so this stage works from `requirements.md` (FR16, NFR13, NFR15 to NFR18), `stories.md` (US16.1, US16.2, US18.9), the mockup M0c, the high-level design's F11, `contract-summary.md` (`ReleaseCheckerPort`, `Version`, `ReleaseInfo`) and team.md Deployment. For a `packaging` Unit this stage writes the security requirements and the tech-stack decisions. Most of U7 is already settled, so Q1 lists it for you to confirm; Q2 and Q3 ask the two things the documents leave open.

## Decided without asking (say if any should change)

- **One version number, from the build.** The app's version comes from the build's `version` setting, not from a second typed copy in the code. The release build stops before making any zip when the pushed tag is not `v` followed by that version, so a release never shows the wrong number.
- **The release build is its own workflow,** next to today's build workflow. It runs when a `vMAJOR.MINOR.PATCH` tag is pushed. On each of the three build machines it first runs the same `./gradlew build`, then makes that computer's zip. One last job creates the draft release with the three zips; only that job may write releases, and everything else stays read-only as today.
- **Zip names.** `AutoPPT-<version>-windows-x64.zip`, `AutoPPT-<version>-macos-arm64.zip` and `AutoPPT-<version>-macos-x64.zip` (high-level design F11). Download picks the zip for this computer by its name, from the operating system and the processor.
- **No zip for this computer.** When the latest release has no zip for this computer (for example Intel Macs, once GitHub's last Intel build machine goes in August 2027), no screen shows, as for a failed check, and the log says why.
- **macOS signature.** The Mac app keeps only the free "ad-hoc" signature, which needs no certificate, no Apple account and no payment; Apple Silicon Macs will not open an app with no signature at all. It is not code signing in FR16.1's sense, so the "Open Anyway" step is still needed the first time.
- **Licences in the zip.** The font licence already sits next to the font. Each zip also gets one plain text file listing every library inside the app with its licence, made by the build, plus the Java runtime's own licence folder. The build fails when a library inside the app has a licence outside a short list of free licences (Apache 2.0, MIT, BSD, EPL, and the font's GUST licence). That is the "licence and dependency check" (NFR16).
- **The update check request** carries no key and no personal data, only the app's name and version, and is logged as one line: the version found, or why it stayed silent.
- **No setting to turn the update check off.** It always runs at start-up, as FR16.3 says.
- **Tests.** The version comparison and the choice of zip are tested first in `core`. `ReleaseChecker` is tested against a fake of the release endpoint: a newer release, the same version, an older one, no zip for this computer, and one failure. The "new version" screen's view model is tested without a window: Download opens the link and the screen stays; Continue and Escape go on. The release workflow is checked by the release itself (Q1 item 1).

## Q1. What your documents already answer

1. **Release.** Pushing a tag `vMAJOR.MINOR.PATCH` builds, on the three build machines CI already uses (Windows x64, macOS Apple Silicon, macOS Intel), one zipped app per computer with Java inside. There is no installer, no `.msi`, no `.dmg` and no paid code signing. The zips go into a draft release; you check them and publish it by hand, and operators see the update prompt only after that. Source: FR16.1, NFR17, US18.9, team.md Deployment.
2. **Rollback.** Mark an earlier release as latest, or delete the bad one, because the app reads only the latest published release. Source: team.md Deployment.
3. **Update check.** During "Checking for updates…" the app makes one request, with no key, to the public latest-release address for AutoPPT, with a 5-second limit. Only the latest published release counts (drafts and pre-releases are not seen), and "newer" means a higher major.minor.patch. AutoPPT's releases are public (checked 2026-12-30), so this works without signing in, and so does Download. Source: FR16.3; high-level design F11.
4. **The "new version" screen (M0c).** "A new version of AutoPPT is available (x.y.z)" with Download and Continue. Continue is the default and has the focus; Escape means Continue. Download opens this computer's zip in the web browser and the screen stays open. Source: FR16.4, AC16.2.1, AC16.2.2.
5. **Silence on failure.** A failed or timed-out check, or a release that is not newer, shows nothing and start-up carries on. The app never downloads or replaces itself. Source: FR16.5, AC16.2.3.
6. **Settings kept.** Settings and secrets live in the computer's app-data folder, not next to the app, so replacing the app with a new version keeps them. Source: FR16.2, AC16.1.2.
7. **Fonts.** Only TeX Gyre Adventor is bundled, with its licence file next to it; the build already fails when the fonts folder holds anything else. Source: NFR15, C-R4.
8. **Free only.** No paid library or service. Source: NFR16, C-T8.
9. **Before each release** you make one real PPT in Google Drive by hand. Source: NFR13, team.md Testing Posture.
10. **Plain words.** The new screen and the guide never say "GitHub", "repo", "commit", "API", "token" or "deck". Source: FR15.7, NFR18.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Product owner] Where is the first-run guide, and what does it cover?

The app is not signed with a paid certificate, so Windows and macOS warn the first time it opens (FR16.6, AC16.1.3). Operators get their first zip from you, and later ones from the Download button, which opens only the zip and never a web page. So the guide has to travel with the zip, or reach operators another way. Updating is also done by hand: the operator unzips the new version and replaces the old one.

A. A short file "Read me first.txt" in each zip, next to the app, written for that computer only, in plain words: how to unzip it and where to keep it; how to open it the first time (Windows: "More info", then "Run anyway"; macOS: open it once, then System Settings, Privacy & Security, "Open Anyway"); and how to update (quit AutoPPT, put the new one in place of the old one; your settings and your service are kept). (Recommended: every operator has it the moment they unzip, and it also covers updating.)
B. As A, but one file covering both Windows and macOS, the same in every zip.
C. No file in the zip: you send operators the steps yourself the first time, and updating needs no guide.
X. Other (please specify)

[Answer]: A

## Q3. [Product owner] What version number does the first release carry?

Today's build calls itself 0.1.0, and the mockups show "Version 1.0.0". Operators see the number on the start-up screen and at the bottom of Settings, and the update check compares it with the next release's number. The legacy app stays in use until operators have used the new one on 4 Sundays in a row (team.md Deployment).

A. 1.0.0 for the first release operators use, the 4 trial Sundays included. Fixes after that are 1.0.1, 1.0.2 and so on; new features are 1.1.0. (Recommended: one simple rule from the first day, and it matches the mockups.)
B. 0.9.0 during the 4 trial Sundays, then 1.0.0 once the legacy app is retired.
X. Other (please specify)

[Answer]: A (trials are implicit, we can skip any considerations regarding trials here)

## Consolidated Summary Confirmation

- Q1 (A): all ten settled points stand: a pushed `vMAJOR.MINOR.PATCH` tag builds one zipped app with Java inside for each of Windows x64, macOS Apple Silicon and macOS Intel, with no installer and no paid code signing, into a draft release you check and publish by hand; rollback is marking an earlier release as latest or deleting the bad one; the update check is one request with no key to AutoPPT's public latest-release address, with a 5-second limit, where only the latest published release counts and "newer" means a higher major.minor.patch; the "new version" screen says "A new version of AutoPPT is available (x.y.z)" with Download and Continue, Continue the default, Escape meaning Continue, and Download opening this computer's zip in the browser while the screen stays open; a failed, timed-out or not-newer check shows nothing and the app never downloads or replaces itself; settings and secrets stay in the app-data folder, so replacing the app keeps them; only TeX Gyre Adventor is bundled, with its licence next to it; nothing paid; one real PPT made in Google Drive by hand before each release; no screen or guide says "GitHub", "repo", "commit", "API", "token" or "deck".
- Q2 (A): each zip holds a short "Read me first.txt" next to the app, written for that computer only, in plain words: how to unzip it and where to keep it, how to open it the first time (Windows: "More info", then "Run anyway"; macOS: open it once, then System Settings, Privacy & Security, "Open Anyway"), and how to update (quit AutoPPT and put the new one in place of the old one; settings and the service are kept).
- Q3 (A, with your note "trials are implicit, we can skip any considerations regarding trials here"): the first release is 1.0.0; fixes after it are 1.0.1, 1.0.2 and so on, and new features are 1.1.0. The documents say nothing about the trial Sundays.
- The "Decided without asking" list at the top of this file stands as written: one version number, taken from the build, with the release build stopping when the tag does not match it; a separate release workflow on the three build machines that runs `./gradlew build` first, with only its last job allowed to write releases; the three zip names, with Download choosing by operating system and processor; no screen when the latest release has no zip for this computer; the free ad-hoc signature only on the Mac app; a library and licence list in each zip, with the build failing on a library whose licence is not on the short free list; an update-check request with no key or personal data, logged as one line; no setting to turn the check off; the version comparison and zip choice tested first in `core`, `ReleaseChecker` tested against a fake of the release endpoint, and the screen's view model tested without a window.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
