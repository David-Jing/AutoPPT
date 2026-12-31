# NFR Design Questions: u7-packaging

Unit U7 (kind `packaging`). For a `packaging` Unit this stage writes the security design and the traceability. Inputs: U7 `security-requirements.md` and `tech-stack-decisions.md` (NFR Requirements, confirmed and reviewed), `contract-summary.md` (`ReleaseCheckerPort`, `ReleaseInfo`, `Version`, the time limits), `components.md` (`Startup`, `ReleaseChecker`, `ScreenViews`), the mockup M0c and U2's start-up code. Most of the design follows from those, so Q1 lists it for you to confirm. Q2 asks the one thing an operator would see that nothing settles yet.

## Decided without asking (say if any should change)

- **Where start-up waits.** `Startup` reports a new release as one more next screen, "new version" (as `components.md` says it reports), carrying the release's version and this computer's link. The start-up screen shows the message and the two buttons in place of its status line. Continue carries on with start-up from where it stopped (the wizard, or the library refresh and the main window); nothing else of start-up runs while the screen is up. This follows the way U2's "library not available" screen carries on with Try again.
- **Every start asks again.** The screen shows at every start while a newer published release exists; there is nothing to remember and no "don't ask again".
- **Keys on the screen.** As the mockups' keyboard rule says: Enter presses the default button, Continue; Space presses the focused button; Tab moves between Download and Continue; Escape means Continue. (NFR Requirements' NFR8.1 said "Enter presses the focused button"; the design follows the mockups and the U4 dialogs instead.)
- **What `ReleaseChecker` returns.** Nothing when the release is not newer, has no zip for this computer, or the check fails; otherwise the version and only this computer's checked link, so the screen opens exactly that link and makes no choice of its own.
- **Logging.** `ReleaseChecker`'s one log line is checked in its three tests (a newer release, no zip for this computer, one failure); the other outcomes are covered by code review, with no deadline test (NFR13).
- **The Mac zip layout.** Each Mac zip unpacks to a folder `AutoPPT` holding `AutoPPT.app` and "Read me first.txt", because Q2 A puts the guide next to the app; high-level-design F11 drew the Mac zip as the app alone. The design records this as a departure from F11.
- **Intel Macs after August 2027.** When GitHub retires the `macos-15-intel` build machine, the Intel job and its zip are removed from the release build; the update check on Intel Macs then stays silent (no zip for this computer).
- **The release check list** lives in the project as `docs/release-checklist.md`: unzip and open each zip on its kind of computer, the version on the start-up screen, replace one installed copy and find the service and settings kept, one real PPT made in Google Drive, then publish. From the second release, it also checks that the older version shows no prompt while the release is a draft and the prompt once it is published.
- **No new security component.** The update check uses U2's HTTP set-up and `Redactor`; it never reads `secrets.json`, so it needs nothing from the secret store.

## Q1. What your documents already answer

1. **The update check.** One request with no key to AutoPPT's public latest-release address, with a short limit for the whole call inside `ReleaseChecker`, so start-up never waits long on it; the limit is the same as U2's other start-up network calls use, with no number of its own and no setting, and no test waits it out (Changed 2026-12-31, u7-packaging nfr-design, David: no hard 5-second limit). Start-up adds no limit of its own and stays silent on any failure or time-out. It runs off the Swing thread, as all start-up work does. Source: security NFR2.1, NFR9.1, NFR10.1; contract time limits.
2. **Only AutoPPT's own zip.** `ReleaseChecker` keeps only links that start with AutoPPT's release download address and uses `core`'s zip rule to pick this computer's zip by its name. The app never downloads, unpacks or replaces anything itself. Source: security NFR10.1, NFR13.1.
3. **The release build.** A pushed tag that matches the build's version builds and tests on the three build machines, makes one zip each with the licence list and "Read me first.txt", and only the last job, which creates the draft release, may write releases; every action stays pinned. Source: security NFR4.1, NFR16.1, NFR17.1, NFR17.2.
4. **Settings kept on update.** Nothing of the operator's is in the app folder, so replacing it keeps the service and settings. Source: security NFR11.1.
5. **Plain words.** The screen and the three guides never say "GitHub", "repo", "commit", "API", "token" or "deck". Source: security NFR18.1.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Product owner] What does the "new version" screen say once Download is pressed?

Download opens this computer's zip in the web browser, and the screen stays open so the operator can still choose Continue (FR16.4). The browser saves the zip, usually in the Downloads folder, and the operator then has to quit AutoPPT and put the new version in place of the old one; "Read me first.txt" in the new zip says how. Today nothing on the screen says what to do next, so an operator may press Continue and forget the downloaded zip.

A. After Download is pressed, one more line shows under the message: "The new version is downloading in your web browser. To update, quit AutoPPT and follow Read me first.txt in the new download." Download stays on, so it can be pressed again. (Recommended: one short line tells the operator the next step at the moment they need it.)
B. No extra line: the screen stays as M0c draws it, and the guide in the zip covers updating.
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Q1 (A, with your change below): all five settled points stand: the update check is one request with no key to AutoPPT's public latest-release address, off the Swing thread, with a short limit for the whole call inside `ReleaseChecker` so start-up never waits long on it; the limit is the same as U2's other start-up network calls use, with no number of its own and no setting, and no test waits it out; start-up adds no limit and stays silent on any failure or time-out; `ReleaseChecker` keeps only links that start with AutoPPT's release download address and picks this computer's zip with `core`'s zip rule, and the app never downloads, unpacks or replaces anything itself; a pushed tag that matches the build's version builds and tests on the three build machines, makes one zip each with the licence list and "Read me first.txt", and only the last job, which creates the draft release, may write releases, with every action pinned; nothing of the operator's is in the app folder, so replacing it keeps the service and settings; the screen and the three guides never say "GitHub", "repo", "commit", "API", "token" or "deck".
- Q2 (A): after Download is pressed, one more line shows under the message on the "new version" screen: "The new version is downloading in your web browser. To update, quit AutoPPT and follow Read me first.txt in the new download." Download stays on, so it can be pressed again.
- Your change ("The 5-second limit should not be a hard requirements"): the fixed 5-second number is no longer a requirement anywhere. FR16.3, AC16.2.3, high-level-design F11, the contract's time limits and `ReleaseCheckerPort`, components, the mockups, the scope documents and U7's NFR Requirements now say "a short time limit, the same as the other start-up network calls"; each was archived first and marked.
- The "Decided without asking" list at the top of this file stands as written: start-up reports a new release as one more next screen and Continue carries on from where it stopped; the screen shows at every start while a newer release exists; on the screen Enter presses Continue (the default), Space the focused button, Tab moves between the two and Escape means Continue; `ReleaseChecker` returns nothing, or the version with only this computer's checked link; its log line is checked in its three tests; each Mac zip holds a folder `AutoPPT` with `AutoPPT.app` and "Read me first.txt", recorded as a departure from high-level-design F11; the Intel job and zip leave the release build when the `macos-15-intel` build machine is retired; the release check list lives in `docs/release-checklist.md`; no new security component.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct

## Requested Changes Feedback

What should change?

[Answer]: The 5-second limit should not be a hard requirements
