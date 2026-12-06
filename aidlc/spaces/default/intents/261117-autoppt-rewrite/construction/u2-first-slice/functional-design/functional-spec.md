# Functional Spec: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, size XL). This Unit is the **walking skeleton**: the smallest working version that runs the whole way through, built first to prove the pieces connect. This file is the source of truth for U2's workflows and state machines. It stands alone: a `ui` Unit has no `entities.md` or `rules.md`, so the rules are written here (section "Rules"), and the screens are in `frontend-components.md`.

Inputs: `unit-of-work.md`, `unit-of-work-story-map.md` (24 stories), the acceptance criteria of those stories (`stories.md`), `requirements.md`, `components.md`, `contract-summary.md` (C1 to C11), `mockups.md` (M0, M1, M8, M2d), `functional-design-questions.md` (Q1 to Q8), and `high-level-design.md`.

Stories this Unit implements: US1.1, US1.2, US1.3, US2.1, US2.2, US2.3, US3.5, US5.5, US5.6, US7.6, US12.1, US12.5, US13.1, US13.2, US15.2, US15.3, US15.4, US17.2, US18.1, US18.4, US18.5, US18.6, US18.7 and US18.10. A story shared with another Unit is split in the table at the end.

## Scope of U2

U2 builds these components, each completed here unless noted: `Startup`, `ConnectionMonitor`, `HttpsConnectivityProbe`, `SingleInstanceGuard`, `SecretStore`, `Redactor`, `SetupService`, `GoogleAuth`, `TemplateReader`, `EsvClient`, `LibrarySync` (reading only), `Configuration`, `SlideWriter`, and `UserSettings` (the name only). It builds **thin versions** of `MakeSlidesRun`, `Paginator` and `PassageLayout`, which U4 and U3 complete, and the start-up screens, the wizard, the connection cover and the temporary slice window of `ScreenViews`. It also defines the ten ports of contract C1, the failure kinds of C2, the `RunListener` of C3, the closed `SlidePlan` of C4 and the shared types of C5, and writes the initial `AutoPPTData` configuration files.

It does **not** build the main window, the slide editors other than the one passage field, Settings, the error dialog, hymn editing, the service file, the progress dialog, the update check, or `SlidesCleaner` (U4). So U2 does not trash leftover in-progress files: a U2 run that stops leaves its copy marked in-progress, reports where it is, and U4's cleanup at the end of a later finished run moves it to the Trash (review R-04).

## Data the Unit keeps

These are shapes only. The owner of each is in `components.md`, and the files are in contracts C6 to C9.

| Data | Where it lives | Written by | Notes |
|---|---|---|---|
| Keys and the Google refresh token | `secrets.json` in the app-data folder | `SecretStore` only | Contract C8. Atomic write. |
| The user's name | `settings.json` | `UserSettings` | U2 holds the name only. U4 adds the other settings. |
| The library cache | `library/` folder, and a marker file `library/complete.json` | `LibrarySync` | Q3. Complete only when the marker exists. The marker holds the library's tree version (the SHA of the listing it was built from), the time it was written, the number of hymns and configuration files stored, and **the SHA of each stored file** (the per-file index a refresh compares with the listing; added 2026-12-05, review S-04). Downloads arrive in `library/.staging/` and are swapped in with the marker (R8). |
| The rolling log | `logs/` folder | the logger, through `Redactor` | Up to 5 files of 1 MB each, the oldest removed first, each name starting with `autoppt` (Q5). |
| Passage text | Memory only, for the session | `EsvClient` | Never stored on disk (FR5.11). |

The **app-data folder** is `AutoPPT` in the system's app-data location: `%APPDATA%\AutoPPT` on Windows and `~/Library/Application Support/AutoPPT` on macOS. It holds `secrets.json`, `settings.json`, `library/` (the cache and its marker) and `logs/` (Q5).

## State machines

### SM1. Start-up

The start-up screen shows one status line at a time. `Startup` returns the next screen to open. The library refresh runs under "Checking for updates…" and reading the configuration under "Getting ready…". The saved keys are loaded earlier, right after the single-copy lock, because the refresh already needs the library token (W1; changed 2026-12-05, review S-07).

| State | Status line or message shown | Enters when | Leaves to |
|---|---|---|---|
| S0 Checking connection | "Checking your internet connection…" | The app starts and the single-copy lock was taken | S1 when connected; NC when not |
| NC No connection | "You're not connected to the internet. Connect, then choose Try again." with Try again and Quit | The probe says not connected | S0 on Try again, or by itself every 5 seconds |
| S1 Checking updates | "Checking for updates…" | Connected | W when the wizard must run (rule R7); S1d when the keys, name and sign-in are saved but the cache is not complete (rule R8); otherwise the update check and the 5-second refresh (rule R6) run, then S2, UR or S2 with a note; when the refresh reports more changed files than it carries (`fullDownloadNeeded`), S1d (added 2026-12-05, S-04) |
| S1d Downloading the library | "Checking for updates…" with a progress bar | The keys, name and sign-in are saved but the cache has no marker, for example after an interrupted first start | S2 when the full download (60 seconds) completes. **Entered with no complete cache:** UR on `NeedsAppUpdate` for `app.yaml` or `slide-types.yaml`; LNA on any other failure, with the error table's message for the kind. **Entered from `fullDownloadNeeded` (a complete cache exists):** any failure goes to S2 with the cached copy and the note "Couldn't check for hymn updates", and `NeedsAppUpdate` keeps the readable cached copy too (R9), so this path never shows LNA or UR (changed 2026-12-05, verification N-1) |
| S2 Getting ready | "Getting ready…" | The library is ready, from the cache or a refresh | MW (the slice window in U2, the main window in U4) |
| LNA Library not available | The message for the failure kind from the error table (for example "Couldn't get the shared hymn library. Check your connection and choose Try again." for `ServerBusy`, or "Shared library access doesn't work. Ask the developer for a new setup file." for `KeyRejected`), with Try again (default) and Quit | The full download in S1d failed with a kind other than a too-new configuration, and no complete cache exists | S1d on Try again, which runs the full download again; Quit, Escape or closing the window quits the app |
| UR Update required | "This version of AutoPPT can't read the shared library. Ask the developer for the new version." with Quit | A too-new or unreadable `app.yaml` or `slide-types.yaml` and no readable cached copy of that file (rule R9) | Quit, Escape or closing the window quits the app |
| W Wizard | (the wizard) | First start, or the keys, name or sign-in is missing (rule R7) | MW when the wizard finishes |

Escape does nothing in NC, and closing the window quits the app in every start-up state (mockups M0, Q6 of Refined Mockups). **Connection rule (R14).** At start-up, the connection check (`ConnectivityProbe`) answering not connected, or timing out, shows the no-connection state NC, which re-checks every 5 seconds and returns to S0. Other start-up calls end as the state tables say, with the error table's message for the kind (for example the refresh falls back to a complete cache, and the full download goes to LNA). After start-up (the wizard and the slice window), `ConnectionLost` shows the cover, and a `TimedOut` shows the error table's message for the call, because a timeout does not mean the connection is lost (contract C2). The error table below holds the per-kind messages and is authoritative; the state tables refer to it. The new-version screen belongs to U7, so U2's start-up runs the update check against a fake `ReleaseCheckerPort` that reports no newer version, and the line "Checking for updates…" still shows (US1.1).

How a refresh that does not succeed ends at start-up (rule R6, contract C2):

| Refresh result | With a complete cache | Notes |
|---|---|---|
| `TimedOut`, `ConnectionLost`, `ServerBusy`, `RateLimited`, `Malformed`, `Unexpected` | S2 with the cached copy and the note "Couldn't check for hymn updates" in the window | The failure is written to the log |
| `KeyRejected` | S2 with the cached copy and the note "Ask the developer for a new setup file." | Replacing the setup file is U4's Settings |
| `NeedsAppUpdate` from one or more hymns or configuration files that have a readable cached copy | S2 with the cached copy and the note "A newer version of AutoPPT is needed for some of the shared library. Ask the developer for the new version." | Too-new files are skipped and reported |
| `NeedsAppUpdate` or `Malformed` for `app.yaml` or `slide-types.yaml` with no readable cached copy | UR | |

### SM2. The wizard

Step data comes from Q2: the wizard runs whenever a readable `secrets.json` with all five keys, a saved name, or a Google refresh token is missing, and opens at the first step whose data is missing. Saved data is kept and shown filled in. Next from a step whose data is already saved moves to the next step, so a person may step back through filled-in steps and forward again without changing them. Back to step 1 after the keys are saved shows the step with both checks ticked; dropping in a different file re-runs both checks on the new file.

| State | Next on | Back | Notes |
|---|---|---|---|
| Step 1 Setup file | A file passes both checks (R10) and the keys are saved | none | The offer to delete the setup file shows after the file is accepted |
| Step 2 Your name | A name is typed | Step 1 | Next is off until a name is typed |
| Step 3 Sign in with Google | Sign-in succeeded | Step 2 | Sign in with Google is the default and has the focus (Refined Mockups R-10). While waiting for the browser, the button is off, the line "Waiting for you to sign in in your browser…" shows, Back is off, and a **Cancel** button is on and takes the focus; the wait ends at `SIGNED_IN`, `MISSING_ACCESS` or `CANCELLED` (Cancel, or 5 minutes at most) (changed 2026-12-05, reviews S-01 and S-02) |
| Step 4a Downloading | (no Next) | off while downloading | The full download (60 seconds) with a progress bar. Finish is off, and the focus is on the progress area |
| Step 4b Failed | Try again restarts the download (step 4a) | Step 3 | A plain message for the failure kind (table below), and a Try again button that is the default and has the focus |
| Step 4c Ready | Finish opens the slice window | Step 3 | "Shared library is ready". Finish is the default and has the focus |
| Done | | | Finish pressed |

Step 4 failure messages (contract C2; the same messages as the error table):

| Failure | Message at step 4b |
|---|---|
| `ConnectionLost` | The cover shows. When it closes, step 4a restarts the download by itself |
| `TimedOut` | "The download took too long. Check your connection and choose Try again." |
| `ServerBusy`, `RateLimited`, `Malformed`, `Unexpected` | "Couldn't get the shared hymn library. Check your connection and choose Try again." |
| `KeyRejected` | "Shared library access doesn't work. Ask the developer for a new setup file." |
| `NeedsAppUpdate` for `app.yaml` or `slide-types.yaml` | "This version of AutoPPT can't read the shared library. Ask the developer for the new version." (Try again is not shown) |

On resume (Q2), step 4 opens in 4a when the cache is not complete, and in 4c when it is.

Escape does nothing on any step, and closing the window quits the app. When the connection is lost, the cover shows and the wizard stays on the same step with what was typed (FR1.6). The sign-in-again variant (M8b) shows only step 3 with "⚠ Please sign in with Google again." above the button, because the keys and name are saved. In U2 it opens from the slice window after an expired sign-in (W6, rule R23), and when it succeeds the person returns to the slice window with what they typed. U4 also opens it from Settings.

### SM3. The connection cover

| State | Meaning | Changes when |
|---|---|---|
| Hidden | The probe answers yes | The probe says not connected: Covered |
| Covered | A cover blocks the window with Try again and Quit; nothing behind it takes input; Escape does nothing | The probe answers yes: Hidden (by itself); Try again re-checks at once |

`ConnectionMonitor` re-checks every 5 seconds and raises "lost" and "restored" events. A lost event while a call is running does not stop it; the call ends by its own failure kind (C2).

### SM4. The thin Make slides run

The run has one row in U2. U4 completes it. Its states are those of contract C3.

| State | Row shown as | Enters when |
|---|---|---|
| Idle | (the Make slides button is on) | The slice window is open |
| Reading | "In progress" | Make slides pressed: `TemplateReaderPort.checkAccess`, then `TemplateReaderPort.read` for the box sizes and fonts. A failure stops the run with the share-the-template message (FR12.6) |
| Preparing | "In progress" | The template was read: the passage is fetched and laid out. Nothing has been written in Drive |
| Copying | "In progress" | The row has a plan: `copyTemplate` |
| Writing | "In progress" | The copy exists: `writeRow` |
| Finishing | "In progress" | The row was written: `finish`, then `markFinished` |
| Finished | the row's result and the PPT link | Every row attempted and at least one slide written |
| Finished, nothing made | the row's result ("Problem" and its reason); no link | Every row attempted and no row produced a plan. No copy was made, `finish` and `markFinished` are not called, and no browser opens |
| Finished, row failed after copy | the row "Problem" and its reason; the copy's link as "incomplete" | The copy exists but the only row failed to write after its retries. `finish` and `markFinished` are not called, no browser opens, and the copy stays marked in-progress for U4's clean-up |
| Stopped | the row "Skipped" if it was not done | A stop condition (rule R16) |

`runEnded` (contract C3) reports `FINISHED` with no link for both "Finished, nothing made" and "Finished, row failed after copy", with the row's reason and, for the second, the incomplete copy's link in `notices`. A copy that exists when the run stops, or whose only row failed to write, is left marked in-progress. The status area says it is incomplete and gives its link, and the cleanup that U4 adds trashes it after a later finished run (rule R18). Make slides is off while a run is in progress (FR3.9), and the focus returns to the passage field when the run ends. Closing the slice window during a run quits the app; the copy, if any, is left in-progress.

## Workflows

Each workflow is the ordered steps. The step numbers are used in the tests.

### W1. Launch

1. `SingleInstanceGuard` takes the file lock. If it cannot, show "AutoPPT is already open" (mockup M8a) and exit; the first copy is not changed (R1). Then delete the stale temporary files, and load `secrets.json` through `SecretStore`, registering every value with the `Redactor` as it is read, before any call that uses a key (changed 2026-12-05, review S-07).
2. Open the start-up screen in S0 and ask `ConnectionMonitor` for one probe.
3. If not connected, go to NC and stop here until connected (R5).
4. Show "Checking for updates…". Run the update check through `ReleaseCheckerPort` (a fake in U2). Any failure, including a timeout, is ignored (R4).
5. Decide whether the wizard must run (R7). If yes, open the wizard at its first missing step and stop here. The library is downloaded in its step 4.
6. Still under "Checking for updates…": if the cache is complete, refresh it through `LibrarySyncPort.refresh` (5 seconds) and handle the result as SM1's table says (R6). If the refresh reports `fullDownloadNeeded`, or the cache is not complete (no marker), run the full download `LibrarySyncPort.firstDownload` (60 seconds) with a progress bar, and on failure go to LNA, whose Try again runs it again (state S1d, rule R8). After a `fullDownloadNeeded` failure the complete old cache is still there, so the app opens with it and the note "Couldn't check for hymn updates" instead of LNA.
7. Show "Getting ready…": read the configuration through `Configuration` (the keys were loaded at step 1; changed 2026-12-05, S-07).
8. Open the slice window (the main window in U4).

On first start the refresh and "Getting ready…" are skipped, because the wizard's step 4 downloads the library (FR1.4). If the saved keys are missing or replaced, the wizard runs from step 1 and "Getting ready…" is skipped (AC1.1.5).

### W2. Wizard step 1: the setup file

1. The user drops in or browses to a setup file.
2. Read it. A file that is not valid, or has a higher `schemaVersion` than the app knows, is refused with a plain message (`NeedsAppUpdate` gives the update message).
3. Run `BibleSource.checkKey` and `LibrarySyncPort.checkToken` on the **candidate** values in the file, before anything is saved (R10).
4. Show one line for each check. A check that passes shows "✔ Scripture text is ready" or "✔ Shared library access is ready" (mockup M1a). A check that fails shows "⚠ The scripture key doesn't work. Ask the developer for a new setup file." or "⚠ Shared library access doesn't work. Ask the developer for a new setup file." Next stays off and the old keys stay in use. A lost connection shows the cover and the step stays (R14).
5. If both pass, save every key through `SecretStore` and enable Next. Show "Delete the setup file now" (R11).

### W3. Wizard step 2 and 3: the name and Google sign-in

1. Step 2: the name field has focus. Next is off until a name is typed. The name is saved through `UserSettings`.
2. Step 3: the user chooses Sign in with Google. `GoogleAuth.signIn` opens the system browser and waits up to 5 minutes (C1). While it waits, the button and Back are off, "Waiting for you to sign in in your browser…" shows, and **Cancel** (on, with the focus) calls `GoogleAuthPort.cancelSignIn`, which ends the wait at once as `CANCELLED` and stops the loopback server. Google shows a bad client as an error page in the browser and never returns to the app, so Cancel is the way out (changed 2026-12-05, review S-01).
3. `SIGNED_IN`: show "Signed in with Google" and enable Next. The refresh token was saved through `SecretStore`. The mockup's "Signed in as grace@example.com" needs the account's email, which the sign-in result does not carry (contract C1); the line without the email is used, and adding the email is a later U2 port change if wanted (review R-09 of iteration 1).
4. `CANCELLED`: stay on step 3. Because the browser was opened, show the line "If Google showed an error, ask the developer for a new setup file." (changed 2026-12-05, S-01).
4a. `MISSING_ACCESS`: the user unticked Slides or Drive access on Google's consent screen. Nothing is saved; stay on step 3 with "⚠ Please allow all the requested access and sign in again." (added 2026-12-05, review S-02).
5. `KeyRejected` (the token endpoint answered `invalid_client`, `unauthorized_client` or `deleted_client`): show "This setup file doesn't work with Google sign-in. Ask the developer for a new setup file." (FR2.7; changed 2026-12-05, S-01).
6. A `ConnectionLost` shows the cover and the step stays as it is. `signIn` does not time out: after 5 minutes it returns `CANCELLED` (R14).

### W4. Wizard step 4: the library

1. Enter step 4a. Call `LibrarySyncPort.firstDownload` with a progress listener (60 seconds, C1). The bar shows the fraction. Back and Finish are off.
2. The archive is unpacked into staging, swapped in, and the **marker** is written last (R8). Step 4c: Finish turns on and takes the focus.
3. On a failure, step 4b shows the message for the failure kind (SM2) and a Try again button. Try again returns to step 4a. A `ConnectionLost` shows the cover, and the download restarts by itself when the cover closes.
4. Finish opens the slice window.

### W5. The connection cover

1. `ConnectionMonitor` raises "lost". `ScreenViews` shows the cover and blocks all input behind it.
2. It re-checks every 5 seconds, and Try again re-checks at once.
3. On "restored" the cover closes by itself. Typed work, and the wizard's step and values, are as they were (FR1.6).

### W6. Make slides, one passage row

The slice window's row is a Bible Passage row with no title and the reference shown (slide type `bible-passage`, tag `autoppt:title-text 2`, provisional, see "The slide types").

1. The user types a passage in the slice window and presses Make slides. An empty field shows the warning "Choose a passage" and nothing runs (R15).
2. **Read the template first.** `MakeSlidesRun` calls `TemplateReaderPort.checkAccess`, then `TemplateReaderPort.read` for the tagged slide's box size and fonts. `AccessDenied` or `NotFound` from either, or any other failure of `read`, stops the run with "Ask the developer to share the slide template with your Google account and allow copying." (FR12.6). `ConnectionLost` shows the cover and stops the run, and `SignInExpired` follows step 9.
3. **Then prepare, still before anything is written in Drive.** Split the field on a semicolon. Fetch each piece with `BibleSource.passage` and lay out the row with the thin `PassageLayout` and `Paginator` (R20). If any piece fails, the whole row is left out with its reason (R15, R19): `NotFound` gives "We couldn't find '…'", `TooLarge` and `RateLimited` a plain reason, `KeyRejected` "Ask the developer for a new setup file.", `TimedOut` and `ServerBusy` "Couldn't get the passage. Try Make slides again.", and `ConnectionLost` stops the run.
4. If no row has a plan, the run ends **Finished, nothing made**: no copy, no `finish`, no browser, and the status area shows the row's reason.
5. **Then copy.** `TemplateCopyPort.copyTemplate` makes the copy, marked **in-progress** (R17). It is never retried (R16).
5a. Clear the notes with `TemplateCopyPort.clearNotes`: the speaker notes of every slide in the copy are cleared once, so every duplicate starts with empty notes and no tag shows in the new slides (contract C10). It is retried like a row write; a failure stops the run with the copy left in progress (added 2026-12-05, reviews S-10 and A-03).
6. Write the row with `SlideWriterPort.writeRow` as one atomic batch. The batch duplicates the tagged slide for each planned slide with derived ids for the slide and every element on it, the children of groups included (changed 2026-12-05, verification of S-10), fills `{Text}` with `replaceAllText` scoped to the row's new slides, and styles the derived shapes (contract C11). A retry that finds the ids already present, or gets a 400 saying an id is not unique, counts as written. Writes are paced to at most 50 a minute. A write failure after its retries leaves the row Problem (changed 2026-12-05, S-10, A-03, A-08).
7. If the row was written, call `finish` with the written slides in order. `finish` puts them in order and deletes every original template slide, so the PPT has only the service slides (FR12.2, AC12.1.2). Then call `markFinished`. If the row was not written, the run ends **Finished, row failed after copy** (SM4): `finish` is not called, and the copy stays in-progress and is reported with its link for U4's clean-up.
8. Fire the run's events to the slice window's status area. On Finished, open the PPT link in the default browser and show it with Copy link.
9. An expired sign-in (`SignInExpired`) at any call stops the run with "⚠ Please sign in with Google again." and a **Sign in again** button that opens the sign-in-again screen (M8b). When the sign-in succeeds, the person returns to the slice window with the passage still typed (R23).

### W7. Secrets and sign-out of the token

1. `SecretStore` is the only writer of `secrets.json`: write a temporary file, then rename. Set the file permissions (R2).
2. Every secret it holds is given to the `Redactor` before it is used (R3).
3. `GoogleAuth.signOut` calls `SecretStore` to remove the refresh token. The entry point (Settings) is U4's, but the operation is U2's.

## Rules

Local rule ids `R1` to `R22` are used in the tests and the traceability file. They are not business-rule ids (`BRx.y`), which belong to `rules.md` and are not produced for a `ui` Unit.

| Id | Rule | Source |
|---|---|---|
| R1 | Only one copy may run. The lock is an operating-system file lock released when the process ends, so a crash never blocks the next launch. A second launch shows "AutoPPT is already open" and exits. | FR3.10, AC3.5.2, AC3.5.3 |
| R2 | `secrets.json` is written by temporary file then rename. On macOS the mode is 0600. On Windows the only access entry is the current user's, inherited from the owner-only app-data folder; if the folder could not be limited, a WARN is logged and the result is shown in the support details (changed 2026-12-05, S-08). A full disk fails with a clear message and the previous good file survives. | FR2.5, NFR9, NFR11, AC2.1.4, AC18.5.1, AC18.6.1 |
| R3 | No secret reaches the log or the support text. The redactor removes the authorization header values, the client secret, the refresh and access tokens, the `key`, `token`, `code` and `client_secret` values, and every value read from the setup file. The passage reference the user typed and a validated canonical reference may be logged, cleaned and quoted with secrets removed; the passage text may not. The canonical reference the ESV service returns counts as validated only when it has the shape of a reference (Changed 2026-12-05, RB-05): at most 100 characters, one or more references joined by `; `, each an optional book number 1 to 3 and a space, a book name of letters and single spaces, a space and a chapter, optionally `:verse`, optionally a range with `-` or the en dash to a verse or `chapter:verse`, and any `, verse` items. Anything else, including passage text such as `Jesus wept.` and a whole book, is logged as `canonical=invalid`. Row ids are logged cleaned and quoted the same way. The passage text the ESV service returns is never logged (Changed 2026-12-05). | FR15.4, AC15.2.2 |
| R4 | The update check and the version are one request with a 5-second limit. Any failure is silent. | FR16.5, AC1.1.1 |
| R5 | The internet check is one HTTPS request with a 5-second limit. A captive portal counts as not connected. With no connection, start-up stops at the first line and re-checks every 5 seconds. Escape does nothing. | FR1.2, FR1.3, AC1.2.1 to AC1.2.3 |
| R6 | The library refresh runs under "Checking for updates…" with a 5-second limit. On failure the app uses the complete cache and shows the note SM1's table names for the failure kind. With no complete cache it runs the full download instead (R8), and if that fails the main window does not open and the LNA message shows. | FR1.4, AC1.1.3, AC1.1.4 |
| R7 | The wizard runs when a readable `secrets.json` with all five keys, a saved name, or a refresh token is missing. It opens at the first step whose data is missing, keeps what was saved, and shows it filled in. A cache that is not complete does not by itself open the wizard: start-up runs the full download (R8). | FR2.1, AC1.1.5, AC2.1.1, Q2 |
| R8 | The library cache is complete only when the marker file `library/complete.json` exists. It holds the listing's tree version, the time it was written, the number of files stored and the SHA of each file. Every download goes into `library/.staging/` first. **The full download** (wizard step 4, S1d, and a refresh with too many changes) is one archive request: the repository tarball for the commit SHA read with the listing (the listing is `git/trees/{commit.tree.sha}`, so both come from one snapshot), with the 302 followed by hand without the `Authorization` header to `codeload.github.com`, read up to its own 50 MB cap, its single top-level folder stripped, then only `hymns/` and `config/` unpacked into staging (changed 2026-12-05, verification P-5, N-2, N-3). **A refresh** compares the listing with the marker's per-file SHAs and fetches at most 20 changed files one by one into staging; with more, it fetches nothing and asks for the full download. Only when every needed file has arrived is the staged set swapped in: first the old marker is renamed to `library/complete.json.swapping`, then the staged files are moved in, then the new marker is written by temporary file then rename, and the `.swapping` file is deleted. A start that finds `complete.json.swapping` (a crash during the swap) treats the cache as not complete and runs the full download, so a mixed set is never used (changed 2026-12-05, verification N-4). An interrupted refresh or download keeps the old marker and old files; files already staged with the listed SHA are kept for the next try, so repeated refreshes catch up. With no marker, the cache counts as absent and start-up (or wizard step 4) runs the full download (60 seconds) again. (Changed 2026-12-05, reviews S-04, S-05, A-07.) | FR1.4, FR7.8, NFR3, Q3 |
| R9 | A too-new or unreadable file is never used to replace a readable cached copy. One too-new or malformed hymn is skipped and reported. A too-new or unreadable `app.yaml` or `slide-types.yaml` with no readable cached copy blocks the configuration, and start-up shows UR. A newer app reads older files. | FR7.9, FR7.10, AC7.6.3, NFR12, contract versioning policy |
| R10 | The setup checks test the candidate keys from the new file before anything is saved, and name the failing part. Next stays off until both pass. The old keys stay in use until then. | FR2.4, FR2.9, AC2.1.3 |
| R11 | After a file is accepted, the app offers "Delete the setup file now". | FR2.5 |
| R12 | Wording: the UI never says "GitHub", "repo", "commit", "API" or "token". It uses "shared library", "Setup file" and "Sign in with Google". All UI text is in resource files, and there is no language selector. | FR13.6, FR15.7, AC13.2.2, AC15.4.1 |
| R13 | Every screen is usable by keyboard alone, each dialog has the default button the mockups name, and text contrast is at least 4.5:1. U2 ships the light theme only and is checked in it, so AC18.4.2 is only partly covered here; the dark theme and its contrast check are U4's. | NFR8, AC18.4.1, AC18.4.2 |
| R14 | At start-up, a connection check that answers not connected or times out shows the no-connection state, which re-checks every 5 seconds; other start-up calls end as SM1 says. After start-up, `ConnectionLost` shows the cover, keeps the same step or window and keeps what was typed, and a `TimedOut` shows the per-kind message of the error table. A sign-in that is cancelled stays on the step with no error. The error table's per-kind messages are authoritative. | FR1.3, FR1.6, AC1.3.1, AC1.3.2, contract C2 |
| R15 | An empty or unfindable passage shows a row warning and is left out of the run. When a field holds several pieces and any one fails, the whole row is left out with that piece's reason. | FR3.6, FR5.10, AC5.5.1, AC5.5.2 |
| R16 | The run order is: the template access check and `TemplateReaderPort.read`, then the passage is fetched and laid out, then the template is copied. A failed access check or `read` stops the run with the share-the-template message (FR12.6). A row that cannot be made creates no copy. A failed template copy stops the run, and the copy is never retried. A row write that is rate limited, busy or timed out is retried up to 3 times and then the row is Problem. A failed `finish` or `markFinished` stops the run. A lost connection, an expired sign-in or a full Drive stops the run. | FR12.3, FR12.8, contract C2 |
| R17 | A copy is marked in-progress when made, and finished (`slides`) only after a run whose every row was attempted and whose `finish` succeeded. A stopped run, or a copy whose only row failed to write, is never marked finished. | FR12.5, contract C10 |
| R18 | Not built in U2. The cleanup of leftover in-progress files at the end of a finished run is `SlidesCleaner`'s, which U4 builds. In U2 a copy left in-progress is reported in the status area with its link and is cleaned by U4's cleanup later. | FR12.4, FR12.5, contract C2, unit-of-work.md |
| R19 | Passage text is kept in memory for the session only, and never stored. A request over 500 verses shows a plain reason and the run continues. | FR5.6 (AC5.6.1, AC5.6.2), FR5.11 |
| R20 | **The thin layout rule, testable.** The `{Text}` box's width, height and font size come from `TemplateInfo` (the placeholder of the tagged slide). Text is measured with the bundled TeX Gyre Adventor through `TextMeasurer` at that size and width, with the font chosen from `fonts.yaml`. The capacity of a slide is the box height minus `layout.yaml`'s safety margin, and text wraps at the box width minus `layout.yaml`'s optional `sideInset` on each side (Google Slides' inner padding; absent means 7.2 pt, 0.1 inch, provisional until spike S1 measures it with the safety margin; added 2026-12-04, review C-06). A word wider than a line is broken between characters and its parts are joined without a space. Each verse is one paragraph: its number, then a space, then the verse text with line breaks removed; the number is styled superscript (spike S2 may change the method later). Paragraphs are separated by `layout.yaml`'s verse gap, which is also written as the space above (`updateParagraphStyle` `spaceAbove`, PT) of every paragraph after the first on a slide, the reference included, so the slide shows what was measured (Changed 2026-12-05). A line's height is the font's `fonts.yaml` `metrics` `lineHeight` times the font size when it is set, otherwise the measured line height, and measured widths are multiplied by the font's `widthScale` (Changed 2026-12-05, calibration); either way it is then multiplied by the `{Text}` paragraph's line spacing (`ParagraphStyle.lineSpacing`, percent, inherited through the slide, layout and master like the font; 100 when unset; Changed 2026-12-05). The Slides API does not give a text box's insets, so the safety margin must cover the top and bottom inset (3.6 pt each in the v3 template) plus any measurement error. Whole verses are placed on a slide until the next one does not fit, and it starts the next slide; a verse taller than a slide is split at a line boundary. Each piece separated by a semicolon starts a new slide, and so does the first verse of a new chapter within a piece (Changed 2026-12-05, the developer's rule V7): the ESV text marks that verse as `[c:v]`, for example `[2:1]`, and a verse number that is not above the one before it is read the same way. The reference ("—John 8:12") is the last paragraph of `{Text}` on the last slide of each piece, aligned to the end with `layout.yaml`'s `referenceRightIndent` (18 pt when absent) as its `indentEnd`, and wrapped at the width less that indent. A piece that crosses chapters gets a reference for each chapter on that chapter's last slide, built from the book in ESV's canonical reference: the chapter when the canonical covers it whole, otherwise chapter:first–last verse returned, or chapter:verse for one verse (Changed 2026-12-05). When the box size or the font cannot be measured, the row is Problem with "Couldn't measure the slide. Ask the developer." The balanced rule (FR5.7) and the other row types are U3's. Test cases, written first: one short verse (one slide); a passage that fills exactly one slide; a passage one verse too long (two slides, the last verse on slide two); one verse taller than a slide; two pieces (two slides, two references); a missing box size; a passage crossing a chapter (a slide per chapter, each ending with its own reference; Changed 2026-12-05). | FR5.4, FR5.5, FR5.6, FR5.8, FR5.9, FR17.2 |
| R21 | Speed: with every start-up check answering normally, the main window opens within 10 seconds. The first full download of 500 hymns takes at most 30 seconds (the target; the failure limit is 60 seconds), and a refresh of changed files takes at most 5 seconds. | NFR2, NFR3, AC18.1.2, AC18.1.3 |
| R22 | The build runs Spotless and fails on a violation, fails when line coverage on `core` is below 80%, and replaces every network client with a fake in tests. | NFR13, NFR14, AC18.7.1, AC18.7.2 |
| R23 | An expired Google sign-in during a run stops the run with "⚠ Please sign in with Google again." and a Sign in again button that opens the sign-in-again screen (M8b). A successful sign-in returns to the slice window with the typed passage kept. Any action that a lost connection interrupts ends with "The internet connection was lost"; the hymn save in U5 follows the same rule. | FR1.6, FR15.5, AC1.3.3, AC15.3.2 |
| R24 | The app sends data only to Google (sign-in, Slides, Drive and the connectivity probe), the shared library, the ESV service and the update check. Nothing else is called and the log is never sent. | NFR10, FR15.1, AC18.5.2 |

## Error handling at the Unit's boundaries

The kinds and the caller's action for each call are in contract C2. The U2 calls and what the user sees:

| Call | Failure | What the user sees |
|---|---|---|
| `ConnectivityProbe` | not connected | The no-connection state during start-up; the cover after start-up |
| `LibrarySyncPort.refresh` (complete cache) | `TimedOut`, `ConnectionLost`, `ServerBusy`, `RateLimited`, `Malformed`, `Unexpected` | The cached copy is used with "Couldn't check for hymn updates" (SM1's table; the refresh is not the connection check, so a complete cache wins) |
| `LibrarySyncPort.refresh` | `KeyRejected` | "Ask the developer for a new setup file." |
| `LibrarySyncPort.refresh` | `NeedsAppUpdate` | The cached copy is kept and the user is told to update |
| `firstDownload` at start-up (S1d) entered from `fullDownloadNeeded` (a complete cache exists) | any, including `NeedsAppUpdate` | S2 with the cached copy and the note "Couldn't check for hymn updates"; the old files and marker stay in use (R9; added 2026-12-05, verification N-1). The five rows below apply only when there is no complete cache |
| `firstDownload` at start-up (S1d) | `ConnectionLost` | LNA with "The internet connection was lost. Connect, then choose Try again." |
| `firstDownload` at start-up (S1d) | `TimedOut` | LNA with "The download took too long. Check your connection and choose Try again." |
| `firstDownload` at start-up (S1d) | `NeedsAppUpdate` for `app.yaml` or `slide-types.yaml` | UR |
| `firstDownload` at start-up (S1d) | `KeyRejected` | LNA with "Shared library access doesn't work. Ask the developer for a new setup file." |
| `firstDownload` at start-up (S1d) | `ServerBusy`, `RateLimited`, `Malformed`, `Unexpected` | LNA with "Couldn't get the shared hymn library. Check your connection and choose Try again." |
| `firstDownload` in the wizard (step 4) | any | Step 4b with the message of SM2's step 4 table, and Try again; `ConnectionLost` shows the cover first |
| `TemplateReaderPort.checkAccess`, `read` (the run) | `AccessDenied`, `NotFound`, any failure of `read` | The run stops with "Ask the developer to share the slide template with your Google account and allow copying." |
| `checkKey`, `checkToken` | `KeyRejected` | The failing part is named, Next stays off |
| `checkKey`, `checkToken`, `signIn` | `ConnectionLost` | The cover, and the same step |
| `checkKey`, `checkToken` | `TimedOut` | The check line shows "⚠ Couldn't check the setup file. Check your connection and drop it in again." and Next stays off |
| `signIn` | `KeyRejected` | "This setup file doesn't work with Google sign-in. Ask the developer for a new setup file." |
| `signIn` | `CANCELLED` (Cancel, `access_denied` or 5 minutes) | The step stays, with "If Google showed an error, ask the developer for a new setup file." (changed 2026-12-05, S-01) |
| `signIn` | `MISSING_ACCESS` | Nothing saved; "⚠ Please allow all the requested access and sign in again." (added 2026-12-05, S-02) |
| The run, any Google call | 403 insufficient scope | `SignInExpired`: "⚠ Please sign in with Google again." and Sign in again (R23; added 2026-12-05, S-02) |
| The run, any call | `SignInExpired` | "⚠ Please sign in with Google again." and Sign in again (R23) |
| The run, any Google call (including the access-token refresh) | `KeyRejected` (the Google client was rejected) | The run stops with "Ask the developer for a new setup file." (contract C2; added 2026-12-05, verification of S-01) |
| The run | see rule R16 and contract C2 | The status area shows each event, and the run's end |

## Corner sweep (the corner checklist)

The deployment shape is a single-user local program with no accounts of its own, so identity, tenant and personal-data corners reduce as in `requirements.md`.

| Surface | Corner | How U2 settles it |
|---|---|---|
| Files | Half-written file; disk full | R2 and R8: temporary file then rename, and the marker last |
| Files | Odd names, two spellings of a path | The app-data folder is one fixed path. File names it writes are fixed. Setup-file names are read from the user's pick and never reused as a path. |
| Formats | Malformed or too-new file among good ones | R9: skipped and reported; every valid file still loads |
| Formats | Encodings, BOM, CRLF | UTF-8 read; BOM and CRLF tolerated (contract C6) |
| Text | Empty or very long passage, emoji, right-to-left | R15, and R20: stored and shown without breaking the layout |
| Time | Clock | The "coming Sunday" date belongs to U3's `ServiceDates`; U2 uses none |
| Network | Slow or hanging call, offline, rate limit, retry | Time limit on every call (C1), R5, R14, R16, and a copy is never retried |
| Storage | Interrupted multi-step write | R2, R8, and an atomic `writeRow` |
| Concurrency | Two copies; two runs | R1 and the off button (FR3.9) |
| Start-up | Interrupted first start (keys, name and sign-in saved, no marker) | S1d runs the full download; LNA on failure, and its Try again runs it again |
| Network | A row that cannot be made | Fetched before any Drive call, so no copy is made (R16) |
| Upgrade | Older and newer files | R9 and the schema versions of every file |

## Story coverage in U2

| Story | What U2 does for it | Rules and workflows |
|---|---|---|
| US1.1 | The start-up screen and its lines, the refresh with fallback | W1, SM1, R4, R6, R7 |
| US1.2 | The no-connection screen and the 5-second re-check | W1, R5 |
| US1.3 | The cover, typed work kept, and the lost-connection message for an interrupted action (U5's hymn save follows it) | W5, SM3, R14, R23 |
| US2.1 | Step 1: the setup file and its checks, saved keys | W2, R2, R10, R11 |
| US2.2 | Steps 2 and 3: name and sign-in | W3 |
| US2.3 | The four steps, Back, Next and Finish. Replace setup file in Settings (AC2.3.3) is U4's. | W2 to W4, SM2 |
| US3.5 | The single-copy lock. The one-run-at-a-time rule is U4's. | W1, R1 |
| US5.5 | The not-found row error, for the slice's one row. The editor warning on any row is U4's. | W6, R15 |
| US5.6 | The 500-verse reason and no stored passage text | R19 |
| US7.6 | The refresh and its time limit, and the schema refusal. The button and the badge are U4 and U5. | W1, R6, R9 |
| US12.1 | One PPT from the template into the user's Drive, with only the service slides, no template slides and no notes, opened in the browser and the link copyable. The full list of rows is U4's. | W6 |
| US12.5 | The template access message | W6 |
| US13.1 | The template is found by tag. The checking command is U6's. | W6, contract C10 |
| US13.2 | The configuration is read-only and all text is in resource files | R12 |
| US15.2 | The log and the redactor | R3 |
| US15.3 | The key, sign-in and connection messages, including the sign-in-again route. The messages during a full run are completed in U4. | the error table, R23 |
| US15.4 | Plain words | R12 |
| US17.2 | The thin first slice, end to end | W1 to W6 |
| US18.1 | Start-up speed and the library download. The time to make slides is U4's. | R21 |
| US18.4 | Keyboard and contrast for U2's screens | R13 |
| US18.5 | Secrets and privacy, and the allowed network destinations | R2, R3, R24 |
| US18.6 | Reliable writes and data compatibility for `secrets.json`, the settings and the cache | R2, R8, R9 |
| US18.7 | The build, Spotless and the coverage gate | R22 |
| US18.10 | Wording: no "deck" in the UI strings or the PPT text | R12 |

## The initial `AutoPPTData` configuration files

U2 writes these files to `/Users/david/Documents/AutoPPTData` by explicit path. The developer approves each path in Code Generation's plan and commits them in that repository. All files carry `schemaVersion: 1` (contract C7).

| File | Contents |
|---|---|
| `config/app.yaml` | The template list with the v3 id `1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E`, language `en` |
| `config/slide-types.yaml` | One entry for each slide type in "The slide types" below: the key, the tag or tags, the layout kind, the editor and the default title (Q6) |
| `config/presets/normal.yaml` | The 25 rows of the default slide list, today's order (Q7, provisional). It is the only preset. No `presets/holy-communion.yaml` is written (changed 2026-12-04); the `presets/` folder stays so a Chinese template can have its own list later |
| `config/layout.yaml` | The spike results if they exist. Otherwise the provisional values `verseGap: 0`, `safetyMargin: 0`, `sourceIndent: 0` and `emptyRoleText: "N/A"`, with the comment "Provisional: spike S1 has not set these values yet." (Q8). `sideInset` is optional and may be left out, which means the provisional 7.2 pt (R20) |
| `config/fonts.yaml` | Century Gothic regular and bold mapped to TeX Gyre Adventor regular and bold, and nothing else (Q8) |
| `config/README.md` | A note for the developer: what each file is and who edits it. It goes in `config/` because the repository's own `README.md` already exists and is the developer's (decided in the approved Code Generation plan) |

### The tags (Q6)

The tags are added to the template's speaker notes by the developer, and `slide-types.yaml` holds the same names.

| Slides | Tag |
|---|---|
| 0 | `autoppt:opening-passage` |
| 1 to 5, 13 | `autoppt:title-text 1`, `2`, `3`, `4`, `5`, `13` (numbered by slide position until renamed) |
| 6, 7 | `autoppt:static lords-prayer 1`, `2` |
| 8 to 10 | `autoppt:static holy-communion 1`, `2`, `3` (8 is the heading) |
| 11, 12 | `autoppt:static creed 1`, `2` |
| 14 | `autoppt:offering` |
| 15 | `autoppt:static doxology` |
| 16 | `autoppt:static benediction` |
| 17 | `autoppt:schedule` |
| 18 to 33 | `autoppt:hymn-background` (a pool, the one tag that may repeat) |

### The slide types (provisional)

`slide-types.yaml` holds one entry for each slide type. **The slide-type key is the identity** of a type: presets and the service file store the key, and the tag is a property of the type. Several types may share a layout tag. A static type that spans several template slides lists them in an ordered `tags` list; every other type has one `tag`. These are U2-owned changes to contracts C7 and C9, approved by the developer and made in `contract-summary.md`. Which title-text layout each type uses is provisional: the first real run reads the template's slide titles and the developer corrects the mapping in `AutoPPTData`.

| Slide type (key) | Tag or tags | Layout kind | Editor |
|---|---|---|---|
| `opening-passage` | `autoppt:opening-passage` | passage | passage |
| `bible-passage` (Call to Worship, Monthly Scripture, Bible Verse Memorization this and next week, Prayer of Confession, Sermon Passage; the default title differs for each preset row) | `autoppt:title-text 2` | passage | passage |
| `offering` | `autoppt:offering` | passage | passage |
| `sunday-service-header`, `worship-header` | `autoppt:title-text 1` | header | header |
| `sermon-header` | `autoppt:title-text 1` | header | header (with speaker) |
| `announcements`, `supplications` | `autoppt:title-text 3` | text-blocks | text-blocks |
| `catechism` (this week and next week) | `autoppt:title-text 4` | text-blocks | text-blocks |
| `spiritual-wisdom` | `autoppt:title-text 5` | quote | quote |
| `chinese-monthly-scripture` | `autoppt:title-text 13` | title-only | title-only |
| `title-only` | `autoppt:title-text 13` | title-only | title-only |
| `hymn` | `autoppt:hymn-background` (the pool) | hymn | hymn |
| `next-week-schedule` | `autoppt:schedule` | schedule | schedule |
| `lords-prayer` | `autoppt:static lords-prayer 1`, `autoppt:static lords-prayer 2` | static | none |
| `holy-communion` | `autoppt:static holy-communion 1`, `2`, `3` | static | none |
| `apostles-creed` | `autoppt:static creed 1`, `autoppt:static creed 2` | static | none |
| `doxology` | `autoppt:static doxology` | static | none |
| `benediction` | `autoppt:static benediction` | static | none |

A preset row names a slide-type key and, for `bible-passage` and `catechism`, a default title. A preset row whose key is not in `slide-types.yaml` is skipped and reported, and the rest of the preset loads.

### The default slide list (Q7, provisional)

There is one preset, `presets/normal.yaml`: the default slide list every new service starts from, with no order or preset choice in the app (FR3.3). The Holy Communion preset was dropped on 2026-12-04 by the developer's decision. The Holy Communion slides stay as the static slide type `holy-communion` (tags `autoppt:static holy-communion 1` to `3`), which the user adds anywhere with "+ Add slide"; they are not in the default list.

**Normal**, today's order (from the 27 September and 4 October 2026 PPTs), with the slide-type key of each row:

| # | Row | Key |
|---|---|---|
| 1 | Opening Passage | `opening-passage` |
| 2 | Sunday Service Header | `sunday-service-header` |
| 3 | Monthly Scripture | `bible-passage` |
| 4 | Chinese Monthly Scripture | `chinese-monthly-scripture` |
| 5 | Announcements | `announcements` |
| 6 | Bible Verse Memorization (this week) | `bible-passage` |
| 7 | Catechism (this week) | `catechism` |
| 8 | Bible Verse Memorization (next week) | `bible-passage` |
| 9 | Catechism (next week) | `catechism` |
| 10 | Spiritual Wisdom | `spiritual-wisdom` |
| 11 | Worship Header | `worship-header` |
| 12 | Call to Worship | `bible-passage` |
| 13 | Lord's Prayer | `lords-prayer` |
| 14 | Hymn | `hymn` |
| 15 | Hymn | `hymn` |
| 16 | Prayer of Confession | `bible-passage` |
| 17 | Apostles' Creed | `apostles-creed` |
| 18 | Sermon Header | `sermon-header` |
| 19 | Sermon Passage | `bible-passage` |
| 20 | Hymn | `hymn` |
| 21 | Offering | `offering` |
| 22 | Hymn | `hymn` |
| 23 | Doxology | `doxology` |
| 24 | Benediction | `benediction` |
| 25 | Next Week's Schedule | `next-week-schedule` |

The file is marked provisional in a comment, and the developer corrects it later as a data change. U2 reads only `presets/normal.yaml`; it does not read or write any other file in `presets/`.

## Sources

- [Q1] The documents' answers for U2, including the configuration-file deliverable.
- [Q2] The wizard runs on any missing item and resumes at the first missing step.
- [Q3] The marker file for a complete cache.
- [Q4] The temporary slice window.
- [Q5] The app-data folder and the rolling log.
- [Q6] The template tag names.
- [Q7] The Normal order from real sources, marked provisional. The Q7 answer also gave a Holy Communion order; that preset was dropped on 2026-12-04 (the developer's decision, recorded as a change request in the audit log).
- [Q8] The starting `layout.yaml` and `fonts.yaml`.
- [scope] Requirement, story and contract ids come from `requirements.md`, `stories.md` and `contract-summary.md`.

## Assumptions & Open Questions

- [assumption] The static-slide tag names in Q6 may not match the real slide titles in the template. The first real run reads the titles and the names are corrected then.
- [assumption] The mapping of slide types to the numbered title-text layouts (1 headers, 2 Bible passages, 3 announcements and supplications, 4 catechism, 5 Spiritual Wisdom, 13 Chinese Monthly Scripture and Title-only) is provisional. The first real run reads the template's slide titles, and the developer corrects the mapping in `AutoPPTData`.
- [decided] The slide-type key is the identity of a type (review R-13, the developer's decision). Presets and the service file store the key, the tag is a property of the type, and static types spanning several slides use an ordered `tags` list. Contracts C7 and C9 were updated to match.
- [assumption] `TemplateInfo`'s placeholder entries carry the box width, height and font size (an additive field to contract C5, which U2 owns), because the thin layout rule needs them.
- [assumption] An interrupted first start is recovered at start-up (state S1d) and not by reopening the wizard, which matches FR1.4's "after an interrupted first start" message. Inside the wizard, step 4 runs the download whenever the cache is not complete (Q2).
- [assumption] The slice window (Q4) is temporary and not designed in the mockups. Its layout is in `frontend-components.md` and is not reviewed against the Refined Mockups, which describe the real main window.
- [assumption] The update check in U2 runs against a fake `ReleaseCheckerPort` that reports no newer version, because U7 builds the real one.
- [assumption] The thin layout of R20 places whole verses until the next does not fit. It does not balance slides (FR5.7 is U3's). The first real run shows how it looks.
- Open: the spike results (S1 to S3) may not exist when U2's code is generated. `layout.yaml` then carries provisional values (Q8).
- [decided] Developer configuration folder (Changed 2026-12-05, the developer's request): the JVM property `autoppt.dev.configDir`, set only by `./gradlew :app:run -PdevConfigDir=<folder>`, makes the app read the five configuration files from that folder on every start instead of the library cache. The first start, the download and the hymns are unchanged; one WARN names the folder; a missing, unreadable or invalid folder or file stops start-up with a message naming it (docs/layout-calibration.md).
- [decided] Psalm 119's acrostic stanza headings ("Aleph" to "Taw") stay in the ESV text with `include-headings=false`; `EsvClient` removes a heading that stands on its own line, only when the canonical reference is in Psalm 119 (Changed 2026-12-05, manual test).
- Open (added 2026-12-05, manual test): ESV answered "Psalms" with Psalm 1 and "Psalms 1-100" with part of the passage, both without an error. A bare book name is now `TooLarge` (`ESV_PASSAGE_WHOLE_BOOK`), which is reliable because no whole book is within half a book. A reply whose `passage_meta` starts after (`prev_verse`) or ends before (`next_verse`) the range in `parsed` is `TooLarge` (`ESV_PASSAGE_PARTIAL`). The ESV documentation does not say whether `parsed` holds the range asked for or the range cut to the limit; if it holds the cut range, a too-long range such as "Psalms 1-100" is still not detected. One live call for "Psalms 1-100" settles it.
