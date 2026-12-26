# Functional Spec: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, size XL). This Unit is the **walking skeleton**: the smallest working version that runs the whole way through, built first to prove the pieces connect. This file is the source of truth for U2's workflows and state machines. It stands alone: a `ui` Unit has no `entities.md` or `rules.md`, so the rules are written here (section "Rules"), and the screens are in `frontend-components.md`.

Inputs: `unit-of-work.md`, `unit-of-work-story-map.md` (24 stories), the acceptance criteria of those stories (`stories.md`), `requirements.md`, `components.md`, `contract-summary.md` (C1 to C11), `mockups.md` (M0, M1, M8, M2d), `functional-design-questions.md` (Q1 to Q8), and `high-level-design.md`.

Stories this Unit implements: US1.1, US1.2, US1.3, US2.1, US2.2, US2.3, US3.5, US5.5, US5.6, US7.6, US12.1, US12.5, US13.1, US13.2, US15.2, US15.3, US15.4, US17.2, US18.1, US18.4, US18.5, US18.6, US18.7 and US18.10. A story shared with another Unit is split in the table at the end.

## Scope of U2

U2 builds these components, each completed here unless noted: `Startup`, `ConnectionMonitor`, `HttpsConnectivityProbe`, `SingleInstanceGuard`, `SecretStore`, `Redactor`, `SetupService`, `GoogleAuth`, `TemplateReader`, `EsvClient`, `LibrarySync` (reading only), `Configuration`, `SlideWriter`, and `UserSettings` (the name only). It builds **thin versions** of `MakeSlidesRun`, `Paginator` and `PassageLayout`, which U4 and U3 complete, and the start-up screens, the wizard, the connection cover and the temporary slice window of `ScreenViews`. It also defines the ports of contract C1 that U2 uses (a port or method needed only by a later Unit is added by that Unit), the 14 failure kinds of C2 (Changed 2026-12-06, S8 dropped), the `RunListener` of C3, the closed `SlidePlan` of C4 and the shared types of C5, and writes the initial `AutoPPTData` configuration files.

It does **not** build the main window, the slide editors other than the one passage field, Settings, the error dialog, hymn editing, the service file, the progress dialog, the update check, or `SlidesCleaner` (U4). So U2 does not trash leftover in-progress files: a U2 run that stops leaves its copy marked in-progress, reports where it is, and U4's cleanup at the end of a later finished run moves it to the Trash (review R-04).

## Data the Unit keeps

These are shapes only. The owner of each is in `components.md`, and the files are in contracts C6 to C9.

| Data | Where it lives | Written by | Notes |
|---|---|---|---|
| Keys and the Google refresh token | `secrets.json` in the app-data folder | `SecretStore` only | Contract C8. Atomic write. No `schemaVersion` (Changed 2026-12-06, simplification). |
| The user's name | `settings.json` | `UserSettings` | U2 holds the name only. U4 adds the other settings. No `schemaVersion` (Changed 2026-12-06, simplification). |
| The library cache | `library/` folder | `LibrarySync` | Q3. The `library/` folder holds `hymns/<id>.md`, the YAML files under `config/`, and the cache marker `library/complete.json`. The cache is complete only when the marker exists and every file it lists is there with its SHA. The marker holds the commit and tree it was built from, the time it was written, and the Git blob SHA of each stored file (the per-file SHA index a refresh compares with the listing). Downloads arrive in `library/.staging/` and are swapped in with the marker (R8) (Changed 2026-12-06, per-file refresh kept). |
| The rolling log | `logs/` folder | the logger, through `Redactor` | One rolling file log: up to 5 files of 1 MB each, the oldest removed first, each name starting with `autoppt` (Q5). It is never sent anywhere, there is no console output, and third-party loggers log at WARN. Known secret values are replaced with `[removed]` (R3; Changed 2026-12-06, simplification). |
| Passage text | Memory only, for the session | `EsvClient` | Never stored on disk (FR5.11). Each `Verse` carries its chapter, taken from the ESV verse id (BBCCCVVV), and `Passage` carries ESV's `parsed` ranges, which `EsvClient` already reads; U3 needs both for its references (Changed 2026-12-12, u3-layout functional-design, U3 Q28: a change to this U2-owned model, built in U3's Code Generation). |

The **app-data folder** is `AutoPPT` in the system's app-data location: `%APPDATA%\AutoPPT` on Windows and `~/Library/Application Support/AutoPPT` on macOS. It holds `secrets.json`, `settings.json`, `library/` (the cache, with `library/.staging/` for downloads), and `logs/` (Q5; Changed 2026-12-06, per-file refresh kept).

## State machines

### SM1. Start-up

Start-up is one linear flow: the connection check, the update check, the wizard if setup data is missing, otherwise the library refresh (with a complete cache) or the full download (without one), then reading the configuration, then the window (W1). The start-up screen shows one status line at a time, the current step's. `Startup` returns the next screen to open. The library refresh (`LibrarySyncPort.refresh`) and the full download (`LibrarySyncPort.firstDownload`) run under "Checking for updates…" and reading the configuration under "Getting ready…". The saved keys are loaded earlier, right after the single-copy lock, because the refresh already needs the library token (W1; changed 2026-12-05, review S-07). There are no time targets, per-step budgets or timing records: waiting is accepted while the screen shows that work is in progress (Changed 2026-12-06, per-file refresh kept).

| State | Status line or message shown | Enters when | Leaves to |
|---|---|---|---|
| S0 Checking connection | "Checking your internet connection…" | The app starts and the single-copy lock was taken | S1 when connected; NC when not |
| NC No connection | "You're not connected to the internet. Connect, then choose Try again." with Try again and Quit | The probe says not connected | S0 on Try again, or by itself every 5 seconds |
| S1 Checking updates | "Checking for updates…" | Connected | W when the wizard must run (rule R7). Otherwise the update check runs (R4), then: with a complete cache (R8), the refresh runs in this state (R6) and S2 follows whether it succeeds or fails (on failure with the note in the table below); when the refresh returns `fullDownloadNeeded`, S1d over the complete cache; when a too-new `app.yaml` or `slide-types.yaml` has no readable cached copy, UR (R9); with no complete cache, S1d (Changed 2026-12-06, per-file refresh kept) |
| S1d Downloading the library | "Checking for updates…" with a progress bar | The keys, name and sign-in are saved but the cache is not complete (no marker, a `complete.json.swapping` file, or a listed file missing or with another SHA), for example after an interrupted first start or a stop during the swap; or the refresh returned `fullDownloadNeeded` over a complete cache | S2 when the full download completes. **With no complete cache:** UR when the full download fails with `NeedsAppUpdate` (a too-new or unreadable `app.yaml` or `slide-types.yaml`); LNA on any other failure, with the error table's message for the failure. **Over a complete cache (from `fullDownloadNeeded`):** any failure goes to S2 with the cache and the note "Couldn't check for hymn updates"; this path never shows LNA or UR (Changed 2026-12-06, per-file refresh kept) |
| S2 Getting ready | "Getting ready…" | The library is ready, from the cache, a refresh or a full download | MW (the slice window in U2, the main window in U4); UR when the cached `app.yaml` or `slide-types.yaml` is too new for this version (Changed 2026-12-06, per-file refresh kept) |
| LNA Library not available | The error table's message for the failure (for example "Couldn't get the shared hymn library. Check your connection and choose Try again." for a `ServerBusy` failure, or "Shared library access doesn't work. Ask the developer for a new setup file." for `KeyRejected`; (Changed 2026-12-06, S8 dropped)), with Try again (default) and Quit | The full download in S1d failed with anything other than a too-new configuration file, and there is no complete cache | S1d on Try again, which runs the full download again; Quit, Escape or closing the window quits the app (Changed 2026-12-06, per-file refresh kept) |
| UR Update required | "This version of AutoPPT can't read the shared library. Ask the developer for the new version." with Quit | With no complete cache, the full download failed because `app.yaml` or `slide-types.yaml` is too new; a refresh found a too-new `app.yaml` or `slide-types.yaml` with no readable cached copy; or the cached copy of one of them is too new (rule R9; Changed 2026-12-06, per-file refresh kept) | Quit, Escape or closing the window quits the app |
| W Wizard | (the wizard) | First start, or the keys, name or sign-in is missing (rule R7) | MW when the wizard finishes |

Escape does nothing in NC, and closing the window quits the app in every start-up state (mockups M0, Q6 of Refined Mockups). **Connection rule (R14).** At start-up, the connection check (`ConnectivityProbe`) answering not connected, or timing out, shows the no-connection state NC, which re-checks every 5 seconds and returns to S0. Other start-up calls end as the state tables say, with the error table's message for the failure (a failed refresh, or a failed full download over a complete cache, keeps the cache, and a failed full download with no complete cache goes to LNA). After start-up, a call that fails with `ConnectionLost` (offline or a network error) is handled by its operation: in the wizard it shows the cover and keeps the step, and in a run it stops the run with "The internet connection was lost". A `TimedOut` keeps its own handling, as the error table says (contract C2; (Changed 2026-12-06, S8 dropped)). The error table below holds the messages and is authoritative; the state tables refer to it. The new-version screen belongs to U7, so U2's start-up runs the update check against a fake `ReleaseCheckerPort` that reports no newer version, and the line "Checking for updates…" still shows (US1.1).

How a refresh that does not fully succeed ends at start-up with a complete cache (rule R6, contract C2; Changed 2026-12-06, per-file refresh kept):

| Refresh result | With a complete cache | Notes |
|---|---|---|
| A failure of any kind other than `KeyRejected` and `NeedsAppUpdate` (for example `ConnectionLost`, `TimedOut`, `RateLimited`, `ServerBusy`, `Malformed`) | S2 with the cached copy and the note "Couldn't check for hymn updates" in the window | The cached files and the marker are not touched. Files already staged with the listed SHA are kept, so the next refresh catches up. The failure is written to the log (Changed 2026-12-06, S8 dropped) |
| `KeyRejected` | S2 with the cached copy and the note "Ask the developer for a new setup file." | Replacing the setup file is U4's Settings (Changed 2026-12-06, S8 dropped) |
| `tooNew` is not empty: one or more hymns or configuration files are too new and have a readable cached copy | S2 with the cached copy and the update note "A newer version of AutoPPT is needed for the shared library. Ask the developer for the new version." | A too-new file never replaces a readable cached copy; it is skipped and reported (R9) |
| `skipped` lists an unreadable hymn (or a hymn whose blob answered 404) | S2 with the rest of the refresh; a readable cached copy of that hymn stays in use | One bad hymn is skipped and reported; the rest load (R9) |
| A too-new or unreadable `app.yaml` or `slide-types.yaml` with no readable cached copy (`NeedsAppUpdate`) | UR | It blocks the configuration (R9) |
| `fullDownloadNeeded` (more than 20 changed files) | S1d over the complete cache; if the full download fails, S2 with the cached copy and the note "Couldn't check for hymn updates" | Never LNA or UR on this path |

### SM2. The wizard

Step data comes from Q2: the wizard runs whenever a readable `secrets.json` with all five keys, a saved name, or a Google refresh token is missing, and opens at the first step whose data is missing. Saved data is kept and shown filled in. Next from a step whose data is already saved moves to the next step, so a person may step back through filled-in steps and forward again without changing them. Back to step 1 after the keys are saved shows the step with both checks ticked; dropping in a different file re-runs both checks on the new file.

| State | Next on | Back | Notes |
|---|---|---|---|
| Step 1 Setup file | A file passes both checks (R10) and the keys are saved | none | The offer to delete the setup file shows after the file is accepted |
| Step 2 Your name | A name is typed | Step 1 | Next is off until a name is typed |
| Step 3 Sign in with Google | Sign-in succeeded | Step 2 | Sign in with Google is the default and has the focus (Refined Mockups R-10). While waiting for the browser, the button is off, the line "Waiting for you to sign in in your browser…" shows, Back is off, and a **Cancel** button is on and takes the focus; the wait ends at `SIGNED_IN`, `MISSING_ACCESS` or `CANCELLED` (Cancel, or 5 minutes at most) (changed 2026-12-05, reviews S-01 and S-02) |
| Step 4a Downloading | (no Next) | off while downloading | The full download (`LibrarySyncPort.firstDownload`, R8) with a progress bar by bytes read, and no time limit. Finish is off, and the focus is on the progress area (Changed 2026-12-06, per-file refresh kept) |
| Step 4b Failed | Try again restarts the download (step 4a) | Step 3 | A plain message for the failure kind (table below), and a Try again button that is the default and has the focus |
| Step 4c Ready | Finish opens the slice window | Step 3 | "Shared library is ready". Finish is the default and has the focus |
| Done | | | Finish pressed |

Step 4 failure messages (contract C2; the same messages as the error table; (Changed 2026-12-06, S8 dropped)):

| Failure | Message at step 4b |
|---|---|
| `ConnectionLost` | The cover shows. When it closes, step 4a restarts the download by itself |
| `TimedOut` | "The download took too long. Check your connection and choose Try again." |
| `KeyRejected` | "Shared library access doesn't work. Ask the developer for a new setup file." |
| `NeedsAppUpdate` (a too-new or unreadable `app.yaml` or `slide-types.yaml`) | "This version of AutoPPT can't read the shared library. Ask the developer for the new version." (Try again is not shown) |
| any other kind (`ServerBusy`, `RateLimited`, `Malformed`, `Unexpected`) | "Couldn't get the shared hymn library. Check your connection and choose Try again." |

On resume (Q2), step 4 opens in 4a when the cache is not complete (R8), and in 4c when it is (Changed 2026-12-06, per-file refresh kept).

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
| Reading | "In progress" | Make slides pressed: `TemplateReaderPort.checkAccess`, then `TemplateReaderPort.read` for the box sizes and fonts. A failure stops the run: `SignInExpired` with the sign-in-again message (R23), `KeyRejected` with "Ask the developer for a new setup file." and Try again, `DriveFull` with "Your Google Drive is full", `ConnectionLost` with the connection message, `TimedOut` with "Couldn't make the slides. Try again. If it keeps happening, contact the developer." and Try again, anything else (`AccessDenied`, `NotFound`, `RateLimited`, `ServerBusy`, `Malformed`, `Unexpected`) with the share-the-template message (FR12.6; (Changed 2026-12-06, S8 dropped); (Changed 2026-12-06, item 21)) |
| Preparing | "In progress" | The template was read: the passage is fetched and laid out. Nothing has been written in Drive |
| Copying | "In progress" | The row has a plan: `copyTemplate` |
| Writing | "In progress" | The copy exists: `writeRow` |
| Finishing | "In progress" | The row was written: `finish`, then `markFinished` |
| Finished | "Done" and the PPT link | Every row is Done: the row was written, `finish` and `markFinished` succeeded |
| Nothing made | the row "Problem" and its reason; no link | Preparing found a row that cannot be made (W6 step 3). Every row is checked first, so each row's problem shows; then the run ends before the copy. No copy was made, `finish` and `markFinished` are not called, and no browser opens (Changed 2026-12-06, all or nothing) |
| Stopped | the row "Skipped" if it was not done; the stop's message; no link | A stop condition (rule R16). After the copy the copy is moved to the Trash first, except after a lost connection (R17; Changed 2026-12-06, all or nothing) |

The state "Finished, row failed after copy" and the "incomplete" copy link are removed (Changed 2026-12-06, all or nothing): a run makes the whole PPT or none. `runEnded` (contract C3) reports `FINISHED` with the link only for Finished. "Nothing made" is a stop to the person (no PPT, the row's reason) and reports `FINISHED` with no link and the row's reason, so contract C3's two outcomes are unchanged; every stop after the copy reports `STOPPED` with no link. `runEnded` also says whether to offer **Try again**: for "Couldn't make the slides. Try again. If it keeps happening, contact the developer." and for "Ask the developer for a new setup file.", whether it is a stop or a row's reason. The slice window then shows a Try again button, which is the same as pressing Make slides with what is in the passage field now. Make slides is off while a run is in progress (FR3.9), and the focus returns to the passage field when the run ends. Closing the slice window during a run quits the app; the copy, if any, is left in-progress for the clean-up after a later finished run (R18).

**How the run executes (Changed 2026-12-06, simplification).** `MakeSlidesRun` is a linear pipeline: read the template, prepare the row, copy, clear the notes, write the row, finish. It has one outer failure exit, fires one terminal event for the row and one run-end event. An exception thrown by a listener is logged and absorbed, so the run goes on: S13 was done only partly, so the guards in `rowEnd` and `end` stay (Changed 2026-12-07, review R-02). The run, like all blocking work, runs on a virtual thread, never on the Swing thread; its events are delivered on the Swing thread, and the status area shows "In progress" while it waits. The disabled Make slides button stops a second click, and the task registry `TaskKind` also refuses a second run of the same kind while the first is still being freed: S13 was done only partly, so the registry stays (Changed 2026-12-07, review R-02).

## Workflows

Each workflow is the ordered steps. The step numbers are used in the tests.

### W1. Launch

1. `SingleInstanceGuard` takes the file lock. If it cannot, show "AutoPPT is already open" (mockup M8a) and exit; the first copy is not changed (R1). Then delete the stale temporary files; files in `library/.staging/` are kept, so an interrupted refresh catches up next time (Changed 2026-12-06, per-file refresh kept), and load `secrets.json` through `SecretStore`, registering every value with the `Redactor` as it is read, before any call that uses a key (changed 2026-12-05, review S-07).
2. Open the start-up screen in S0 and ask `ConnectionMonitor` for one probe.
3. If not connected, go to NC and stop here until connected (R5).
4. Show "Checking for updates…". Run the update check through `ReleaseCheckerPort` (a fake in U2). Any failure, including a timeout, is ignored (R4).
5. Decide whether the wizard must run (R7). If yes, open the wizard at its first missing step and stop here. The library is downloaded in its step 4.
6. Still under "Checking for updates…": if the cache is complete (R8), refresh it through `LibrarySyncPort.refresh` and handle the result as SM1's table says (R6). A failed refresh keeps the cache, and the app opens with the note "Couldn't check for hymn updates" (or "Ask the developer for a new setup file." for `KeyRejected`); a non-empty `tooNew` gives the note "A newer version of AutoPPT is needed…". If the refresh returns `fullDownloadNeeded`, or the cache is not complete, run the full download `LibrarySyncPort.firstDownload` with a progress bar (state S1d). With no complete cache, a failure goes to LNA, whose Try again runs it again, or to UR for `NeedsAppUpdate`. After a `fullDownloadNeeded` the complete cache is still there, so a failed full download opens the app with it and the note "Couldn't check for hymn updates" instead of LNA or UR (Changed 2026-12-06, per-file refresh kept).
7. Show "Getting ready…": read the configuration through `Configuration` (the keys were loaded at step 1; changed 2026-12-05, S-07).
8. Open the slice window (the main window in U4).

On first start the start-up refresh and "Getting ready…" are skipped, because the wizard's step 4 downloads the library (FR1.4; Changed 2026-12-06, per-file refresh kept). If the saved keys are missing or replaced, the wizard runs from step 1 and "Getting ready…" is skipped (AC1.1.5).

### W2. Wizard step 1: the setup file

1. The user drops in or browses to a setup file.
2. Read it. A file that is not valid is refused with a plain message, A file that is not a setup file (`Malformed`) shows "⚠ This isn't a setup file AutoPPT can read. Ask the developer for a new setup file."; one with a higher `schemaVersion` than the app knows (`NeedsAppUpdate`) shows "⚠ This setup file needs a newer version of AutoPPT. Ask the developer for the new version."; any other failure shows "⚠ Something went wrong with the setup file. Drop it in again." (Changed 2026-12-06, S8 dropped).
3. Run `BibleSource.checkKey` and `LibrarySyncPort.checkToken` on the **candidate** values in the file, before anything is saved (R10).
4. Show one line for each check. A check that passes shows "✔ Scripture text is ready" or "✔ Shared library access is ready" (mockup M1a). A check that fails shows "⚠ The scripture key doesn't work. Ask the developer for a new setup file." or "⚠ Shared library access doesn't work. Ask the developer for a new setup file." Next stays off and the old keys stay in use. A `ConnectionLost` shows the cover and the step stays with what was there (R14). A check that times out (`TimedOut`) or fails in any other way shows "⚠ Couldn't check the setup file. Check your connection and drop it in again." and Next stays off (Changed 2026-12-06, S8 dropped).
5. If both pass, save every key through `SecretStore` and enable Next. Show "Delete the setup file now" (R11).

### W3. Wizard step 2 and 3: the name and Google sign-in

1. Step 2: the name field has focus. Next is off until a name is typed. The name is saved through `UserSettings`.
2. Step 3: the user chooses Sign in with Google. `GoogleAuth.signIn` opens the system browser and waits up to 5 minutes (C1). While it waits, the button and Back are off, "Waiting for you to sign in in your browser…" shows, and **Cancel** (on, with the focus) calls `GoogleAuthPort.cancelSignIn`, which ends the wait at once as `CANCELLED` and stops the loopback server. Google shows a bad client as an error page in the browser and never returns to the app, so Cancel is the way out (changed 2026-12-05, review S-01).
3. `SIGNED_IN`: show "Signed in with Google" and enable Next. The refresh token was saved through `SecretStore`. The mockup's "Signed in as grace@example.com" needs the account's email, which the sign-in result does not carry (contract C1); the line without the email is used, and adding the email is a later U2 port change if wanted (review R-09 of iteration 1).
4. `CANCELLED`: stay on step 3. Because the browser was opened, show the line "If Google showed an error, ask the developer for a new setup file." (changed 2026-12-05, S-01).
4a. `MISSING_ACCESS`: the user unticked Slides or Drive access on Google's consent screen. Nothing is saved; stay on step 3 with "⚠ Please allow all the requested access and sign in again." (added 2026-12-05, review S-02).
5. `KeyRejected` (the token endpoint answered `invalid_client`, `unauthorized_client` or `deleted_client`, or any 401): show "This setup file doesn't work with Google sign-in. Ask the developer for a new setup file." (FR2.7; changed 2026-12-05, S-01; (Changed 2026-12-06, S8 dropped)).
6. A `ConnectionLost` shows the cover and the step stays as it is. Any other failure, a `TimedOut` of the code exchange included, shows "⚠ Couldn't sign in with Google. Choose Sign in with Google again." The wait for the browser does not time out: after 5 minutes it returns `CANCELLED` (R14; (Changed 2026-12-06, S8 dropped)).

### W4. Wizard step 4: the library

1. Enter step 4a. Call `LibrarySyncPort.firstDownload` with a progress listener (C1). The bar shows the bytes read. Back and Finish are off (Changed 2026-12-06, per-file refresh kept).
2. The archive of the listed commit is downloaded and unpacked into `library/.staging/`, swapped in, and the **marker** is written last (R8). Step 4c: Finish turns on and takes the focus (Changed 2026-12-06, per-file refresh kept).
3. On a failure, step 4b shows the message for the failure (SM2) and a Try again button. Try again returns to step 4a. A `ConnectionLost` shows the cover, and the download restarts by itself when the cover closes; a `TimedOut` shows "The download took too long…" with Try again (Changed 2026-12-06, S8 dropped).
4. Finish opens the slice window.

### W5. The connection cover

1. `ConnectionMonitor` raises "lost". `ScreenViews` shows the cover and blocks all input behind it.
2. It re-checks every 5 seconds, and Try again re-checks at once.
3. On "restored" the cover closes by itself. Typed work, and the wizard's step and values, are as they were (FR1.6).

### W6. Make slides, one passage row

The slice window's row is a Bible Passage row with no title and the reference shown (slide type `bible-passage`, tag `autoppt:title-text 2`, see "The slide types"; Changed 2026-12-19, u3-layout code-generation, Step 15 Q18: the tag is no longer provisional).

1. The user types a passage in the slice window and presses Make slides. An empty field shows the warning "Choose a passage" and nothing runs (R15).
2. **Read the template first.** `MakeSlidesRun` calls `TemplateReaderPort.checkAccess`, then `TemplateReaderPort.read` for the tagged slide's box size and fonts. `SignInExpired` and `KeyRejected` follow step 9, `ConnectionLost` stops the run with "The internet connection was lost" (R23), `DriveFull` with "Your Google Drive is full", `TimedOut` with "Couldn't make the slides. Try again. If it keeps happening, contact the developer." and Try again, and any other failure of either call (`AccessDenied` or `NotFound` for a template that is not shared or not copyable, and `RateLimited`, `ServerBusy`, `Malformed`, `Unexpected`) stops the run with "Ask the developer to share the slide template with your Google account and allow copying." (FR12.6; (Changed 2026-12-06, S8 dropped); (Changed 2026-12-06, item 21)).
3. **Then prepare, still before anything is written in Drive.** Split the field on a semicolon. Fetch each piece with `BibleSource.passage` and lay out the row with the thin `PassageLayout` and `Paginator` (R20). If any piece fails, or the row cannot be laid out, the row is Problem with its reason and no PPT is made (R15, R19). With more than one row (U4), every row is fetched and laid out first, so every row's problem shows at once, and the run makes nothing if any row is Problem (Changed 2026-12-06, all or nothing). The reason comes from the kind: `NotFound` gives "We couldn't find '…'"; `TooLarge` (over the ESV limit, a whole book, or a partial reply) gives "This passage is too long for one request. Choose a shorter passage."; `RateLimited` gives "Too many passages were asked for just now. Wait a minute and try again."; `KeyRejected` gives "Ask the developer for a new setup file." with Try again; `TimedOut` and `ServerBusy` give "Couldn't get the passage. Try Make slides again."; any other kind (`Malformed`, `Unexpected`) gives "Something went wrong with this row. Try Make slides again."; and `ConnectionLost`, `SignInExpired` and `DriveFull` stop the run with their own messages (Changed 2026-12-06, S8 dropped).
4. If any row has no plan, the run ends **Nothing made** (SM4): no copy, no `finish`, no browser, and the status area shows each row's reason. "Ask the developer for a new setup file." also shows Try again (Changed 2026-12-06, all or nothing).
5. **Then copy.** `TemplateCopyPort.copyTemplate` makes the copy, marked **in-progress** (R17). It is never retried (R16).
5a. Clear the notes with `TemplateCopyPort.clearNotes`: the speaker notes of every slide in the copy are cleared once, so every duplicate starts with empty notes and no tag shows in the new slides (contract C10). It is retried once, like a row write (R16); a failure after that stops the run as step 7a says (added 2026-12-05, reviews S-10 and A-03; Changed 2026-12-06, all or nothing).
6. Write the row with `SlideWriterPort.writeRow` as one atomic batch. The batch duplicates the tagged slide for each planned slide with derived ids for the slide and every element on it, the children of groups included (changed 2026-12-05, verification of S-10), fills `{Text}` with `replaceAllText` scoped to the row's new slides, and styles the derived shapes (contract C11). The derived ids stay, because the batch needs them to name the new slide and shapes. A rate-limited (429) or server-error (5xx) answer is retried once (R16). A second failure stops the run as step 7a says, and so does a retried write that fails because the ids already exist: there is no recovery of a write that may have landed. Writes are not paced (changed 2026-12-05, S-10, A-03, A-08; Changed 2026-12-06, all or nothing).
7. If the row was written, call `finish` with the written slides in order. `finish` puts them in order and deletes every original template slide, so the PPT has only the service slides (FR12.2, AC12.1.2). Then call `markFinished`.
7a. **Any failure after the copy stops the run at once (all or nothing, Changed 2026-12-06).** This covers `clearNotes`, `writeRow`, `finish` and `markFinished` after their retries where R16 allows them, a retried write whose ids already exist, and an unexpected error. The row shows Skipped and no link is shown. The copy is moved to the Drive Trash with `TemplateCopyPort.trashCopy` (Drive `files.update` with `trashed=true`, never a permanent delete), and the status area shows "Couldn't make the slides. Try again. If it keeps happening, contact the developer." with Try again. Two failures keep their own message: a lost connection shows "The internet connection was lost" with the cover and leaves the copy marked in-progress (no Trash call); an expired sign-in shows step 9's message and Sign in again, and the copy is still moved to the Trash; a full Drive shows "Your Google Drive is full" without Try again, and the copy is still moved to the Trash (Changed 2026-12-06, item 21). If the Trash call fails, nothing extra is shown and the copy stays in-progress for the clean-up after a later finished run (R18). An unexpected error after `markFinished` has succeeded leaves the run Finished with its link.
8. Fire the run's events to the slice window's status area. On Finished, open the PPT link in the default browser and show it with Copy link. Try again, when shown, runs step 1 with what is in the passage field now.
9. A Google `SignInExpired` or `KeyRejected` at any call stops the run (R23). `SignInExpired` (an expired or revoked sign-in, or missing access) shows "⚠ Please sign in with Google again." and a **Sign in again** button that opens the sign-in-again screen (M8b); when the sign-in succeeds, the person returns to the slice window with the passage still typed. `KeyRejected` (the Google client was rejected) before the copy shows "Ask the developer for a new setup file." with Try again; after the copy it stops as step 7a says (Changed 2026-12-06, all or nothing; S8 dropped.)

### W7. Secrets and sign-out of the token

1. `SecretStore` is the only writer of `secrets.json`: write a temporary file, then rename. On macOS the file is `0600` (R2; Changed 2026-12-06, simplification: Windows keeps the profile's inherited permissions).
2. Every secret it holds is given to the `Redactor` before it is used (R3).
3. `GoogleAuth.signOut` calls `SecretStore` to remove the refresh token. The entry point (Settings) is U4's, but the operation is U2's.

## Rules

Local rule ids `R1` to `R22` are used in the tests and the traceability file. They are not business-rule ids (`BRx.y`), which belong to `rules.md` and are not produced for a `ui` Unit.

| Id | Rule | Source |
|---|---|---|
| R1 | Only one copy may run. The lock is an operating-system file lock released when the process ends, so a crash never blocks the next launch. A second launch shows "AutoPPT is already open" and exits. | FR3.10, AC3.5.2, AC3.5.3 |
| R2 | `secrets.json`, `settings.json` and every other app-data file are written by temporary file then rename, stale temporary files are deleted at start, and every path is checked to stay inside the app-data folder. On macOS the app-data folders are `0700` and their files `0600`. On Windows the folders and files are made normally under `%APPDATA%\AutoPPT` and keep the profile's inherited permissions; Windows administrators and SYSTEM keep their normal access, which is an accepted risk. A full disk fails with a clear message and the previous good file survives. (Changed 2026-12-06, simplification: no Windows permission rewriting, WARN or support-detail line.) | FR2.5, NFR9, NFR11, AC2.1.4, AC18.5.1, AC18.6.1 |
| R3 | No secret reaches the log or the support text. The log is one local rolling file in `logs/`, never sent anywhere, with no console output and third-party loggers at WARN. A converter in the file log replaces every known secret value with `[removed]`: the values loaded from the setup file and `secrets.json`, and each token as it is obtained (W7). There is no pattern-based redaction. The passage reference the user typed, the canonical reference ESV returned and row ids may be logged, each quoted, on one line with line breaks removed so one value cannot start another log line, and cut to 100 characters. Passage text and reply bodies are never logged. An exception is logged as its failure code, kind and exception class names, with its stack frames, and never its exception message. "Copy details for support" holds the version, the operating system, the Java version, the error code, the exception class and the affected row. One end-to-end test shows a known secret never reaches the log. (Changed 2026-12-06, simplification and S9: no reference shape check and no `canonical=invalid`; stack frames are logged.) | FR15.4, AC15.2.2 |
| R4 | The update check and the version are one request with a 5-second timeout, an ordinary client timeout so a dead connection does not wait forever (Changed 2026-12-06, simplification). Any failure is silent. | FR16.5, AC1.1.1 |
| R5 | The internet check is one HTTPS request with a 5-second timeout, an ordinary client timeout (Changed 2026-12-06, simplification). A captive portal counts as not connected. With no connection, start-up stops at the first line and re-checks every 5 seconds. Escape does nothing. | FR1.2, FR1.3, AC1.2.1 to AC1.2.3 |
| R6 | On every start after setup that finds a complete cache, one library refresh (`LibrarySyncPort.refresh`, R8) runs under "Checking for updates…", with no time limit beyond the ordinary client timeouts. On a failure the cache stays, the app opens with it, and the window shows the note SM1's table names ("Couldn't check for hymn updates", or "Ask the developer for a new setup file." for `KeyRejected`); a non-empty `tooNew` shows the note "A newer version of AutoPPT is needed…" (R9). With no complete cache, or when the refresh returns `fullDownloadNeeded`, the full download (`LibrarySyncPort.firstDownload`, R8) runs with a progress bar (S1d). If it fails with no complete cache, the main window does not open and the LNA message shows (UR for `NeedsAppUpdate`). If it fails over a complete cache, the app opens with the cache and the note "Couldn't check for hymn updates", never LNA or UR. (Changed 2026-12-06, per-file refresh kept.) | FR1.4, AC1.1.3, AC1.1.4 |
| R7 | The wizard runs when a readable `secrets.json` with all five keys, a saved name, or a refresh token is missing. It opens at the first step whose data is missing, keeps what was saved, and shows it filled in. A missing or incomplete cache does not by itself open the wizard: start-up runs the full download with a progress bar (S1d; Changed 2026-12-06, per-file refresh kept). | FR2.1, AC1.1.5, AC2.1.1, Q2 |
| R8 | **The library cache, refresh and full download (Changed 2026-12-06, per-file refresh kept).** The cache is complete only when the marker `library/complete.json` exists and every file it lists is there with its SHA. The marker holds the commit and tree it was built from, the time it was written, and the Git blob SHA of each stored file. **The listing** is the latest commit of the branch `main` (`commits/main`), then that commit's tree (`git/trees/{tree sha}?recursive=1`), so the listing and a full download come from one snapshot; only `hymns/<id>.md` and the YAML files under `config/` are kept. **A refresh** (`LibrarySyncPort.refresh`; every start that finds a complete cache, and Check for updates) compares the listing with the marker's per-file SHA index and fetches at most 20 changed files by blob SHA, up to 4 at a time, into `library/.staging/`. Staged files that already have the listed SHA are reused, so an interrupted refresh catches up next time. With more than 20 changed files it fetches nothing and returns `fullDownloadNeeded`. Each request has a 5-minute limit, except the setup-file token check in the wizard, which has 5 seconds (Changed 2026-12-06, standard HTTP transports, overrides items 16 to 18). **The full download** (`LibrarySyncPort.firstDownload`; wizard step 4, a start that finds no complete cache, a refresh that returned `fullDownloadNeeded`, and Try again on LNA) is one archive request, `tarball/{commit sha}` of the listed commit. GitHub answers with a redirect; the app follows it by hand, only to `codeload.github.com`, with no `Authorization` header. Apache Commons Compress reads the archive; its single top-level folder is stripped, and only regular files under `config/` and `hymns/` are kept. Links and every other entry are skipped, each destination must stay inside `library/.staging/`, and a second top-level folder fails the archive. The progress bar follows the bytes read. The archive request has the same 5-minute limit (connect 10 seconds); every request is cancelled when its limit is reached (Changed 2026-12-06, standard HTTP transports). **The swap** happens only when every needed file has arrived: the marker is renamed to `library/complete.json.swapping`, the staged files are moved in, the new marker (commit, tree, time, per-file SHA index) is written by temporary file then rename, and the `.swapping` file is deleted. An interrupted refresh or download keeps the old marker and old files. A start that finds `complete.json.swapping`, or a marker whose listed files are missing or have another SHA, treats the cache as not complete and runs the full download, so a mixed set is never used. | FR1.4, FR7.8, NFR3, Q3 | FR1.4, FR7.8, NFR3, Q3 |
| R9 | A too-new or unreadable file never replaces a readable cached copy. It is listed in the result (`skipped`, and `tooNew` for a too-new file), and a non-empty `tooNew` shows the note "A newer version of AutoPPT is needed for the shared library. Ask the developer for the new version." (SM1's table). One bad hymn is skipped and reported, and the rest load. A too-new or unreadable `app.yaml` or `slide-types.yaml` with no readable cached copy blocks the configuration and shows UR; so does a too-new cached copy at S2. A newer app reads older files. Only shared files and the setup file carry `schemaVersion` (Changed 2026-12-06, per-file refresh kept). | FR7.9, FR7.10, AC7.6.3, NFR12, contract versioning policy |
| R10 | The setup checks test the candidate keys from the new file before anything is saved, and name the failing part. Next stays off until both pass. The old keys stay in use until then. | FR2.4, FR2.9, AC2.1.3 |
| R11 | After a file is accepted, the app offers "Delete the setup file now". | FR2.5 |
| R12 | Wording: the UI never says "GitHub", "repo", "commit", "API" or "token". It uses "shared library", "Setup file" and "Sign in with Google". All UI text is in resource files, and there is no language selector. | FR13.6, FR15.7, AC13.2.2, AC15.4.1 |
| R13 | Every screen is usable by keyboard alone, each dialog has the default button the mockups name, and text contrast is at least 4.5:1. U2 ships the light theme only and is checked in it, so AC18.4.2 is only partly covered here; the dark theme and its contrast check are U4's. | NFR8, AC18.4.1, AC18.4.2 |
| R14 | At start-up, a connection check that answers not connected or times out shows the no-connection state, which re-checks every 5 seconds; other start-up calls end as SM1 says. After start-up, a `ConnectionLost` (offline or a network error) shows the cover in the wizard, keeping the same step and what was typed, and stops a run with "The internet connection was lost" (R23), keeping the typed passage. A `TimedOut` is not a lost connection: each operation gives it the message the error table names (Changed 2026-12-06, S8 dropped). The cover also shows whenever the probe says not connected (SM3). A sign-in that is cancelled stays on the step with no error. The error table's messages are authoritative. (Changed 2026-12-06, S8 dropped) | FR1.3, FR1.6, AC1.3.1, AC1.3.2, contract C2 |
| R15 | An empty passage field shows "Choose a passage" and nothing runs. An unfindable passage shows a row warning, and no PPT is made: every row is checked first so each row's problem shows, then the run ends before the copy. When a field holds several pieces and any one fails, the row is Problem with that piece's reason. (Changed 2026-12-06, all or nothing.) | FR3.6, FR5.10, AC5.5.1, AC5.5.2 |
| R16 | The run order is: the template access check and `TemplateReaderPort.read`, then the passage is fetched and laid out, then `MakeSlidesRun` runs U3's settings check (Changed 2026-12-12, u3-layout functional-design, U3 Q47), then the template is copied. A failed access check or `read` stops the run, with the share-the-template message (FR12.6) unless it is `ConnectionLost`, `SignInExpired`, `KeyRejected`, `DriveFull` (R23) or `TimedOut`, which shows "Couldn't make the slides…" with Try again (Changed 2026-12-06, item 21). A row that cannot be made creates no copy. A failed template copy stops the run, and the copy is never retried. `clearNotes` and `writeRow` are retried once (`RetryOnce`) on `RateLimited` (429) or `ServerBusy` (5xx), never on `TimedOut`: the wait is the service's hint capped at 5 seconds, or 2 seconds without one. A second failure stops the run. A retried write that fails because its ids already exist stops the run too; there is no duplicate-id recovery. Nothing else is retried and writes are not paced. A failed `finish` or `markFinished` stops the run. Before the copy, a `ConnectionLost`, `SignInExpired` or Google `KeyRejected` stops the run with its own message, a full Drive (`DriveFull`) stops it with "Your Google Drive is full", and any other failure of the copy, a `TimedOut` included, stops it with "Couldn't make a copy of the slide template. Try Make slides again." Any failure after the copy stops the run at once as W6 step 7a says: the copy goes to the Trash (except after a lost connection) and the message is "Couldn't make the slides. Try again. If it keeps happening, contact the developer." with Try again, except that a lost connection, an expired sign-in and a full Drive keep their own messages; a `TimedOut` after the copy gets the generic message (Changed 2026-12-06, item 21). (Changed 2026-12-06, all or nothing; (Changed 2026-12-06, S8 dropped)) | FR12.3, FR12.8, contract C2 |
| R17 | A copy is marked in-progress when made, and finished (`slides`) only after a run whose every row is Done and whose `finish` succeeded. A stopped run's copy is never marked finished: it is moved to the Drive Trash (`files.update` with `trashed=true`, never a permanent delete), except after a lost connection, when it is left in-progress. A failed Trash call adds nothing to the message and leaves the copy in-progress. No link to a half-built copy is ever shown. (Changed 2026-12-06, all or nothing.) | FR12.5, contract C10 |
| R18 | Not built in U2. The cleanup of leftover in-progress files at the end of a finished run is `SlidesCleaner`'s, which U4 builds. In U2 a copy left in-progress (after a lost connection, a failed Trash call, or a window closed during a run) is not reported in the status area and is cleaned by U4's cleanup after a later finished run. The run's own move of its copy to the Trash on a stop (R17) is built in U2. (Changed 2026-12-06, all or nothing.) | FR12.4, FR12.5, contract C2, unit-of-work.md |
| R19 | Passage text is kept in memory for the session only, and never stored. A request over 500 verses shows a plain reason on its row, the other rows are still checked, and no PPT is made (Changed 2026-12-06, all or nothing). | FR5.6 (AC5.6.1, AC5.6.2), FR5.11 |
| R20 | **The thin layout rule, testable.** The `{Text}` box's width, height and font size come from `TemplateInfo` (the placeholder of the tagged slide). Text is measured with the bundled TeX Gyre Adventor through `TextMeasurer` at that size and width, with the font chosen from `fonts.yaml`. The capacity of a slide is the box height minus `layout.yaml`'s safety margin, and text wraps at the box width minus `layout.yaml`'s `sideInset` on each side (Google Slides' inner padding, 7.2 pt; required with no fallback, Changed 2026-12-12, u3-layout functional-design, U3 Q38 C). A word wider than a line is broken between characters and its parts are joined without a space. Each verse is one paragraph: its number, then a space, then the verse text with line breaks removed; the number is styled superscript (spike S2 may change the method later). Paragraphs are separated by `layout.yaml`'s verse gap, which is also written as the space above (`updateParagraphStyle` `spaceAbove`, PT) of every paragraph after the first on a slide, the reference included, so the slide shows what was measured (Changed 2026-12-05). A line's height is the font's `fonts.yaml` `metrics` `lineHeight` times the font size (required for every font a measured box uses, no fallback to the measured line height; Changed 2026-12-12, u3-layout functional-design, U3 Q38 C), and measured widths are multiplied by the font's `widthScale` (Changed 2026-12-05, calibration); either way it is then multiplied by the `{Text}` paragraph's line spacing (`ParagraphStyle.lineSpacing`, percent, inherited through the slide, layout and master like the font; 100 when unset; Changed 2026-12-05). The Slides API does not give a text box's insets, so the safety margin must cover the top and bottom inset (3.6 pt each in the v3 template) plus any measurement error. Whole verses are placed on a slide until the next one does not fit, and it starts the next slide; a verse taller than a slide is split at a line boundary. Each piece separated by a semicolon starts a new slide, and so does the first verse of a new chapter within a piece (Changed 2026-12-05, the developer's rule V7): the ESV text marks that verse as `[c:v]`, for example `[2:1]`, and a verse number that is not above the one before it is read the same way. The reference ("—John 8:12") is the last paragraph of `{Text}` on the last slide of each piece, aligned to the end with `layout.yaml`'s `referenceRightIndent` (required, no fallback; Changed 2026-12-12, u3-layout functional-design, U3 Q38 C; it was 18 pt when absent) as its `indentEnd`, and wrapped at the width less that indent. A piece that crosses chapters gets a reference for each chapter on that chapter's last slide, built from the book in ESV's canonical reference: the chapter when the canonical covers it whole, otherwise chapter:first–last verse returned, or chapter:verse for one verse (Changed 2026-12-05). When the box size or the font cannot be measured, the row is Problem with "Couldn't measure the slide. Ask the developer." The balanced rule (FR5.7) and the other row types are U3's. Test cases, written first: one short verse (one slide); a passage that fills exactly one slide; a passage one verse too long (two slides, the last verse on slide two); one verse taller than a slide; two pieces (two slides, two references); a missing box size; a passage crossing a chapter (a slide per chapter, each ending with its own reference; Changed 2026-12-05). | FR5.4, FR5.5, FR5.6, FR5.8, FR5.9, FR17.2 |
| R21 | Removed (Changed 2026-12-06, simplification): there are no start-up or download time targets; blocking work stays off the Swing thread and the screen shows its status or a progress bar while it waits (SM1, W4, SM4). | NFR2, NFR3, AC18.1.2, AC18.1.3 |
| R22 | The build runs Spotless and fails on a violation, fails when line coverage on `core` is below 80%, and replaces every network client with a fake in tests. | NFR13, NFR14, AC18.7.1, AC18.7.2 |
| R23 | A Google `SignInExpired` or `KeyRejected` during a run stops the run. `SignInExpired` (an expired or revoked sign-in, or missing access) shows "⚠ Please sign in with Google again."; `KeyRejected` (the Google client was rejected) shows "Ask the developer for a new setup file." with Try again before the copy, and the generic "Couldn't make the slides…" after it (contract C2; Changed 2026-12-06, all or nothing). The sign-in-expired message comes with a Sign in again button that opens the sign-in-again screen (M8b). A successful sign-in returns to the slice window with the typed passage kept. Any action that a `ConnectionLost` interrupts ends with "The internet connection was lost"; the hymn save in U5 follows the same rule. (Changed 2026-12-06, S8 dropped) | FR1.6, FR15.5, AC1.3.3, AC15.3.2 |
| R24 | The app sends data only to Google (sign-in, Slides, Drive and the connectivity probe), the shared library, the ESV service and the update check. Nothing else is called and the log is never sent. | NFR10, FR15.1, AC18.5.2 |

## Error handling at the Unit's boundaries

The 14 kinds and the caller's action for each operation are in contract C2. A failure carries its kind and a stable code for the support details; the operation and the kind choose the message (Changed 2026-12-06, S8 dropped: the five-kind collapse is not done, and these are the messages the code shows). The U2 calls and what the user sees:

| Call | Failure | What the user sees |
|---|---|---|
| `ConnectivityProbe` | not connected | The no-connection state during start-up; the cover after start-up |
| `LibrarySyncPort.refresh` (complete cache) | any kind other than `KeyRejected` and `NeedsAppUpdate` (`ConnectionLost`, `TimedOut`, `RateLimited` for a 429 or a 403 with rate-limit headers, `ServerBusy`, `Malformed`, `Unexpected` for a redirect to another host) | The cached copy is used with "Couldn't check for hymn updates" (SM1's table; the refresh is not the connection check, so a complete cache wins); the cached files and the marker are not touched (R6, R8; Changed 2026-12-06, per-file refresh kept) |
| `LibrarySyncPort.refresh` (complete cache) | `KeyRejected` (401, a 404 on the listing, or a 403 saying the token cannot reach the repository) | The cached copy is used with "Ask the developer for a new setup file." (Changed 2026-12-06, per-file refresh kept) |
| `LibrarySyncPort.refresh` (complete cache) | A 404 for one blob while the listing works, or an unreadable file | That file is skipped and reported (`skipped`); a readable cached copy stays in use (R9; Changed 2026-12-06, per-file refresh kept) |
| `LibrarySyncPort.refresh` (complete cache) | `tooNew` not empty | The cached copy is kept and used with the update note "A newer version of AutoPPT is needed for the shared library. Ask the developer for the new version." (R9; Changed 2026-12-06, per-file refresh kept) |
| `LibrarySyncPort.refresh` (complete cache) | `NeedsAppUpdate` (a too-new or unreadable `app.yaml` or `slide-types.yaml` with no readable cached copy) | UR (R9; Changed 2026-12-06, per-file refresh kept) |
| `firstDownload` at start-up (S1d) over a complete cache (from `fullDownloadNeeded`) | any | S2 with the cached copy and the note "Couldn't check for hymn updates"; the old files and marker stay in use, and this path never shows LNA or UR. The rows below apply only when there is no complete cache (Changed 2026-12-06, per-file refresh kept) |
| `firstDownload` at start-up (S1d) | `ConnectionLost` | LNA with "The internet connection was lost. Connect, then choose Try again." (Changed 2026-12-06, S8 dropped) |
| `firstDownload` at start-up (S1d) | `TimedOut` | LNA with "The download took too long. Check your connection and choose Try again." (Changed 2026-12-06, S8 dropped) |
| `firstDownload` at start-up (S1d) | `NeedsAppUpdate` (a too-new or unreadable `app.yaml` or `slide-types.yaml`) | UR (Changed 2026-12-06, per-file refresh kept) |
| `firstDownload` at start-up (S1d) | `KeyRejected` (401, a 404 on the listing or the archive, or a 403 saying the token cannot reach the repository) | LNA with "Shared library access doesn't work. Ask the developer for a new setup file." (Changed 2026-12-06, per-file refresh kept) |
| `firstDownload` at start-up (S1d) | any other kind (`ServerBusy`, `RateLimited`, `Malformed` for an archive that cannot be read, `Unexpected` for a redirect to another host) | LNA with "Couldn't get the shared hymn library. Check your connection and choose Try again." (Changed 2026-12-06, S8 dropped) |
| `firstDownload` in the wizard (step 4) | any | Step 4b with the message of SM2's step 4 table, and Try again; `ConnectionLost` shows the cover first (Changed 2026-12-06, S8 dropped) |
| `TemplateReaderPort.checkAccess`, `read` (the run) | `ConnectionLost`, `SignInExpired`, `KeyRejected`, `DriveFull` | The run stops with the message for the kind (rows below) (Changed 2026-12-06, S8 dropped) |
| `TemplateReaderPort.checkAccess`, `read` (the run) | `TimedOut` | The run stops with "Couldn't make the slides. Try again. If it keeps happening, contact the developer." and Try again; no PPT is made (Changed 2026-12-06, item 21) |
| `TemplateReaderPort.checkAccess`, `read` (the run) | any other kind (`AccessDenied`, `NotFound`, `RateLimited`, `ServerBusy`, `Malformed`, `Unexpected`) | The run stops with "Ask the developer to share the slide template with your Google account and allow copying." (Changed 2026-12-06, S8 dropped) |
| Reading the setup file | `Malformed` | "⚠ This isn't a setup file AutoPPT can read. Ask the developer for a new setup file." (W2) (Changed 2026-12-06, S8 dropped) |
| Reading the setup file | `NeedsAppUpdate` | "⚠ This setup file needs a newer version of AutoPPT. Ask the developer for the new version." (Changed 2026-12-06, S8 dropped) |
| Reading the setup file | any other kind | "⚠ Something went wrong with the setup file. Drop it in again." (Changed 2026-12-06, S8 dropped) |
| `checkKey`, `checkToken` | `KeyRejected` | The failing part is named, Next stays off (Changed 2026-12-06, S8 dropped) |
| `checkKey`, `checkToken`, `signIn` | `ConnectionLost` | The cover, and the same step (Changed 2026-12-06, S8 dropped) |
| `checkKey`, `checkToken` | `TimedOut`, or any other kind | The check line shows "⚠ Couldn't check the setup file. Check your connection and drop it in again." and Next stays off (Changed 2026-12-06, S8 dropped) |
| `signIn` | `KeyRejected` | "This setup file doesn't work with Google sign-in. Ask the developer for a new setup file." (Changed 2026-12-06, S8 dropped) |
| `signIn` | any other kind, a `TimedOut` of the code exchange included | "⚠ Couldn't sign in with Google. Choose Sign in with Google again." (Changed 2026-12-06, S8 dropped) |
| `signIn` | `CANCELLED` (Cancel, `access_denied` or 5 minutes) | The step stays, with "If Google showed an error, ask the developer for a new setup file." (changed 2026-12-05, S-01) |
| `signIn` | `MISSING_ACCESS` | Nothing saved; "⚠ Please allow all the requested access and sign in again." (added 2026-12-05, S-02) |
| The run, any Google call | 403 insufficient scope | `SignInExpired`: "⚠ Please sign in with Google again." and Sign in again (R23; added 2026-12-05, S-02) (Changed 2026-12-06, S8 dropped) |
| The run, any Google call (including the access-token refresh) | `SignInExpired` | The run stops with "⚠ Please sign in with Google again." and Sign in again; a copy that exists is moved to the Trash (R23; Changed 2026-12-06, all or nothing) |
| The run, any Google call before the copy (including the access-token refresh) | `KeyRejected` | The run stops with "Ask the developer for a new setup file." and Try again; after the copy, the generic message of W6 step 7a (R23; (Changed 2026-12-06, S8 dropped)) |
| The run, any call | `ConnectionLost` | The run stops with "The internet connection was lost" and the cover; the typed passage stays, and a copy that exists stays in-progress (R23; Changed 2026-12-06, all or nothing) |
| The run, any call | `DriveFull` | The run stops with "Your Google Drive is full", before or after the copy; a copy that exists is moved to the Trash, and Try again is not offered (FR12.8) (Changed 2026-12-06, S8 dropped; (Changed 2026-12-06, item 21)) |
| The run, `copyTemplate` | `AccessDenied`, `NotFound` (template not shared or not copyable) | The run stops with the share-the-template message (FR12.6) |
| The run, `copyTemplate` | any other kind, `TimedOut`, `RateLimited` and `ServerBusy` included (never retried) | The run stops with "Couldn't make a copy of the slide template. Try Make slides again." (R16) (Changed 2026-12-06, S8 dropped) |
| The run, `clearNotes`, `writeRow`, `finish`, `markFinished` | any kind other than `ConnectionLost`, `SignInExpired` and `DriveFull`, `TimedOut` included, after the one retry on `RateLimited` or `ServerBusy` where R16 allows it, including ids that already exist on a retried write | The run stops at once, the copy is moved to the Trash, and the status area shows "Couldn't make the slides. Try again. If it keeps happening, contact the developer." with Try again; a failed Trash call adds nothing (W6 step 7a, R17; Changed 2026-12-06, all or nothing) |
| The run, `BibleSource.passage` | `NotFound`, `TooLarge`, `RateLimited`, `KeyRejected`, `TimedOut`, `ServerBusy`, `Malformed`, `Unexpected` | The row is Problem with the reason W6 step 3 names for the kind, and no PPT is made; `KeyRejected` ("Ask the developer for a new setup file.") also shows Try again (Changed 2026-12-06, all or nothing; S8 dropped) |
| The run, `BibleSource.passage` | `ConnectionLost`, `SignInExpired`, `DriveFull` | The run stops with the message for the kind (Changed 2026-12-06, S8 dropped) |
| The run | see rule R16 and contract C2 | The status area shows each event, and the run's end |

## Corner sweep (the corner checklist)

The deployment shape is a single-user local program with no accounts of its own, so identity, tenant and personal-data corners reduce as in `requirements.md`.

| Surface | Corner | How U2 settles it |
|---|---|---|
| Files | Half-written file; disk full | R2 and R8: temporary file then rename, library files staged in `library/.staging/`, and the marker written last (Changed 2026-12-06, per-file refresh kept) |
| Files | Odd names, two spellings of a path | The app-data folder is one fixed path. File names it writes are fixed. Setup-file names are read from the user's pick and never reused as a path. |
| Formats | Malformed or too-new file among good ones | R9: a bad file is skipped and reported, never replaces a readable cached copy, and every valid file still loads; a too-new or unreadable `app.yaml` or `slide-types.yaml` with no readable cached copy shows UR (Changed 2026-12-06, per-file refresh kept) |
| Formats | Encodings, BOM, CRLF | UTF-8 read; BOM and CRLF tolerated (contract C6) |
| Text | Empty or very long passage, emoji, right-to-left | R15, and R20: stored and shown without breaking the layout |
| Time | Clock | The "coming Sunday" date belongs to U3's `ServiceDates`; U2 uses none |
| Network | Slow or hanging call, offline, rate limit, retry | An ordinary client timeout on every call so a dead connection does not wait forever (C1), R5, R14, R16 (one retry for `clearNotes` and `writeRow`), and a copy is never retried. A slow call only waits; the UI shows it is working (Changed 2026-12-06, simplification) |
| Storage | Interrupted multi-step write | R2, R8 (the swap through `complete.json.swapping`; an interrupted refresh or download keeps the old marker and files, and staged files with the listed SHA are reused), and an atomic `writeRow` (Changed 2026-12-06, per-file refresh kept) |
| Concurrency | Two copies; two runs | R1 and the off button (FR3.9) |
| Start-up | Interrupted first start, or a stop during the swap (keys, name and sign-in saved, no marker, a `complete.json.swapping` file, or a listed file missing or with another SHA) | S1d runs the full download with a progress bar; LNA on failure, and its Try again runs it again (Changed 2026-12-06, per-file refresh kept) |
| Network | A row that cannot be made | Fetched before any Drive call, so no copy is made (R16) |
| Upgrade | Older and newer files | R9 and the schema versions of the shared files and the setup file; `secrets.json` and `settings.json` have none and unknown fields are ignored (Changed 2026-12-06, simplification) |

## Story coverage in U2

| Story | What U2 does for it | Rules and workflows |
|---|---|---|
| US1.1 | The start-up screen and its lines, the refresh with fallback to the complete cache, and the full download when there is none (Changed 2026-12-06, per-file refresh kept) | W1, SM1, R4, R6, R7 |
| US1.2 | The no-connection screen and the 5-second re-check | W1, R5 |
| US1.3 | The cover, typed work kept, and the lost-connection message for an interrupted action (U5's hymn save follows it) | W5, SM3, R14, R23 |
| US2.1 | Step 1: the setup file and its checks, saved keys | W2, R2, R10, R11 |
| US2.2 | Steps 2 and 3: name and sign-in | W3 |
| US2.3 | The four steps, Back, Next and Finish. Replace setup file in Settings (AC2.3.3) is U4's. | W2 to W4, SM2 |
| US3.5 | The single-copy lock. The one-run-at-a-time rule is U4's. | W1, R1 |
| US5.5 | The not-found row error, for the slice's one row. The editor warning on any row is U4's. | W6, R15 |
| US5.6 | The 500-verse reason and no stored passage text | R19 |
| US7.6 | The start-up refresh of changed files, and the schema refusal. The button and the badge are U4 and U5 (Changed 2026-12-06, per-file refresh kept). | W1, R6, R9 |
| US12.1 | One PPT from the template into the user's Drive, with only the service slides, no template slides and no notes, opened in the browser and the link copyable. The full list of rows is U4's. | W6 |
| US12.5 | The template access message | W6 |
| US13.1 | The template is found by tag. The checking command is U6's. | W6, contract C10 |
| US13.2 | The configuration is read-only and all text is in resource files | R12 |
| US15.2 | The log and the redactor | R3 |
| US15.3 | The key, sign-in and connection messages, including the sign-in-again route. The messages during a full run are completed in U4. | the error table, R23 |
| US15.4 | Plain words | R12 |
| US17.2 | The thin first slice, end to end | W1 to W6 |
| US18.1 | Visible status during start-up and the refresh, and a progress bar during the full download; there are no time targets. The time to make slides is U4's (Changed 2026-12-06, per-file refresh kept). | SM1, W4, R21 (removed) |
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
| `config/layout.yaml` | The spike results if they exist. Otherwise the provisional values `verseGap: 0`, `safetyMargin: 0`, `sourceIndent: 0` and `emptyRoleText: "N/A"`, with the comment "Provisional: spike S1 has not set these values yet." (Q8). `sideInset` (7.2 pt) is required, with no fallback (Changed 2026-12-12, u3-layout functional-design, U3 Q38 C; it was optional with a 7.2 pt fallback; the code change is made in U3's Code Generation) |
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

`slide-types.yaml` holds one entry for each slide type. **The slide-type key is the identity** of a type: presets and the service file store the key, and the tag is a property of the type. Several types may share a layout tag. A static type that spans several template slides lists them in an ordered `tags` list; every other type has one `tag`. These are U2-owned changes to contracts C7 and C9, approved by the developer and made in `contract-summary.md`. Which title-text layout each type uses was checked against the template in U3's spike S2: `autoppt:title-text 3` is a dynamic Apostles' Creed layout that no type uses, because the static creed is used, and `autoppt:title-text 5` is Prayer of Confession's alone (Changed 2026-12-19, u3-layout code-generation, Step 15 Q18 and Q19).

| Slide type (key) | Tag or tags | Layout kind | Editor |
|---|---|---|---|
| `opening-passage` | `autoppt:opening-passage` | passage | passage |
| `bible-passage` (Monthly Scripture, Bible Verse Memorization this and next week; the default title differs for each preset row) | `autoppt:title-text 2` | passage | passage |
| `prayer-of-confession` (default title "Prayer of Confession"; laid out like a Bible Passage row) (Added 2026-12-19, u3-layout code-generation, Step 15 Q19) | `autoppt:title-text 5` | passage | passage |
| `reference-titled-passage` (Call to Worship, Sermon Passage; the preset row's title is the row label only) (Added 2026-12-08, u3-layout functional-design) | `autoppt:title-text 2` | reference-passage | reference-passage |
| `offering` (default title "Offering", Changed 2026-12-08, u3-layout functional-design) | `autoppt:offering` | passage | passage |
| `sunday-service-header`, `worship-header` | `autoppt:title-text 1` | header | header |
| `sermon-header` (no date, Changed 2026-12-08, u3-layout functional-design) | `autoppt:title-text 13` | header | header (with speaker) |
| `announcements`, `supplications` (Changed 2026-12-19, u3-layout code-generation, Step 15 Q18) | `autoppt:title-text 2` | text-blocks | text-blocks |
| `catechism` (this week and next week) | `autoppt:title-text 4` | text-blocks | text-blocks |
| `spiritual-wisdom` (Changed 2026-12-19, u3-layout code-generation, Step 15 Q18) | `autoppt:title-text 2` | quote | quote |
| `chinese-monthly-scripture` (Changed 2026-12-08, u3-layout functional-design: was `autoppt:title-text 13`; the `title-only` type is removed) | `autoppt:title-text 2` | title-only | title-only |
| `hymn` | `autoppt:hymn-background` (the pool) | hymn | hymn |
| `next-week-schedule` | `autoppt:schedule` | schedule | schedule |
| `lords-prayer` | `autoppt:static lords-prayer 1`, `autoppt:static lords-prayer 2` | static | none |
| `holy-communion` | `autoppt:static holy-communion 1`, `2`, `3` | static | none |
| `apostles-creed` | `autoppt:static creed 1`, `autoppt:static creed 2` | static | none |
| `doxology` | `autoppt:static doxology` | static | none |
| `benediction` | `autoppt:static benediction` | static | none |

A preset row names a slide-type key and, for `bible-passage`, `prayer-of-confession` (Changed 2026-12-19, u3-layout code-generation, Step 15 Q19) and `catechism`, a default title; for `reference-titled-passage` the same `title` field holds the row label shown in the slide list only (Changed 2026-12-09, u3-layout functional-design). A preset row whose key is not in `slide-types.yaml` is skipped and reported, and the rest of the preset loads.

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
| 6 | BIBLE VERSE MEMORIZATION (was "Bible Verse Memorization (this week)", Changed 2026-12-08, u3-layout functional-design) | `bible-passage` |
| 7 | Catechism (this week) | `catechism` |
| 8 | BIBLE VERSE MEMORIZATION (NEXT WEEK) (was "Bible Verse Memorization (next week)", Changed 2026-12-08) | `bible-passage` |
| 9 | Catechism (next week) | `catechism` |
| 10 | Spiritual Wisdom | `spiritual-wisdom` |
| 11 | Worship Header | `worship-header` |
| 12 | Call to Worship | `reference-titled-passage` (Changed 2026-12-08, u3-layout functional-design) |
| 13 | Lord's Prayer | `lords-prayer` |
| 14 | Hymn | `hymn` |
| 15 | Hymn | `hymn` |
| 16 | Prayer of Confession | `prayer-of-confession` (Changed 2026-12-19, u3-layout code-generation, Step 15 Q19) |
| 17 | Apostles' Creed | `apostles-creed` |
| 18 | Sermon Header | `sermon-header` |
| 19 | Sermon Passage | `reference-titled-passage` (Changed 2026-12-08, u3-layout functional-design) |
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
- [Q3] The marker file for a complete cache. (Changed 2026-12-06, per-file refresh kept: the marker stays, R8.)
- [Q4] The temporary slice window.
- [Q5] The app-data folder and the rolling log.
- [Q6] The template tag names.
- [Q7] The Normal order from real sources, marked provisional. The Q7 answer also gave a Holy Communion order; that preset was dropped on 2026-12-04 (the developer's decision, recorded as a change request in the audit log).
- [Q8] The starting `layout.yaml` and `fonts.yaml`.
- [scope] Requirement, story and contract ids come from `requirements.md`, `stories.md` and `contract-summary.md`.

## Assumptions & Open Questions

- [assumption] The static-slide tag names in Q6 may not match the real slide titles in the template. The first real run reads the titles and the names are corrected then.
- [decided] The mapping of slide types to the numbered title-text layouts, checked against the template in U3's spike S2: 1 the headers; 2 Bible passages, the reference-titled passages, Chinese Monthly Scripture, announcements, supplications and Spiritual Wisdom; 3 a dynamic Apostles' Creed layout that no type uses; 4 catechism; 5 Prayer of Confession only; 13 the Sermon Header only. The Offering is on `autoppt:offering` only (Changed 2026-12-19, u3-layout code-generation, Step 15 Q18 and Q19).
- [decided] The slide-type key is the identity of a type (review R-13, the developer's decision). Presets and the service file store the key, the tag is a property of the type, and static types spanning several slides use an ordered `tags` list. Contracts C7 and C9 were updated to match.
- [assumption] `TemplateInfo`'s placeholder entries carry the box width, height and font size (an additive field to contract C5, which U2 owns), because the thin layout rule needs them.
- [assumption] An interrupted first start is recovered at start-up (state S1d) and not by reopening the wizard, which matches FR1.4's "after an interrupted first start" message. Inside the wizard, step 4 runs the full download whenever the cache is not complete (Q2; Changed 2026-12-06, per-file refresh kept).
- [assumption] The slice window (Q4) is temporary and not designed in the mockups. Its layout is in `frontend-components.md` and is not reviewed against the Refined Mockups, which describe the real main window.
- [assumption] The update check in U2 runs against a fake `ReleaseCheckerPort` that reports no newer version, because U7 builds the real one.
- [assumption] The thin layout of R20 places whole verses until the next does not fit. It does not balance slides (FR5.7 is U3's). The first real run shows how it looks.
- Open: the spike results (S1 to S3) may not exist when U2's code is generated. `layout.yaml` then carries provisional values (Q8).
- [decided] Developer configuration folder (Changed 2026-12-05, the developer's request): the JVM property `autoppt.dev.configDir`, set only by `./gradlew :app:run -PdevConfigDir=<folder>`, makes the app read the five configuration files from that folder on every start instead of the library cache. The first start, the download and the hymns are unchanged; one WARN names the folder; a missing, unreadable or invalid folder or file stops start-up with a message naming it (docs/layout-calibration.md).
- [decided] Psalm 119's acrostic stanza headings ("Aleph" to "Taw") stay in the ESV text with `include-headings=false`; `EsvClient` removes a heading that stands on its own line, only when the canonical reference is in Psalm 119 (Changed 2026-12-05, manual test).
- [decided] A missing `layout.yaml` or `fonts.yaml` value no longer fails the configuration load, and `sourceIndent` is no longer read. `MakeSlidesRun` runs U3's settings check before the template copy, and a missing setting makes no slides and shows "A setting is missing from the shared library. Ask the developer." (Changed 2026-12-12, u3-layout functional-design, U3 Q38 C, Q39, Q47; the code change is made in U3's Code Generation).
- Open (added 2026-12-05, manual test): ESV answered "Psalms" with Psalm 1 and "Psalms 1-100" with part of the passage, both without an error. A bare book name is now `TooLarge` with the code `ESV_PASSAGE_WHOLE_BOOK`, which is reliable because no whole book is within half a book. A reply whose `passage_meta` starts after (`prev_verse`) or ends before (`next_verse`) the range in `parsed` is `TooLarge` with the code `ESV_PASSAGE_PARTIAL`; both show the too-long message (Changed 2026-12-06, S8 dropped). The ESV documentation does not say whether `parsed` holds the range asked for or the range cut to the limit; if it holds the cut range, a too-long range such as "Psalms 1-100" is still not detected. One live call for "Psalms 1-100" settles it.
