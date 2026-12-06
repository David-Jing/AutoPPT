# Performance Design: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). This file designs how U2 meets its speed, time-limit, reliability and data-compatibility requirements (`performance-requirements.md`). It stands alone: the security design is in `security-design.md`, and the place of each part in the modules is in `logical-components.md`. U2 is a `ui` Unit, so the points of reliability that apply to it are designed here.

Inputs: U2's `performance-requirements.md`, `security-requirements.md` and `tech-stack-decisions.md`, `functional-spec.md`, `contract-summary.md` (C1 to C3, C11), `components.md`, and `nfr-design-questions.md` (Q1 to Q6). Sketches are short and illustrative; the code is Code Generation's.

The principle (HLD D27, Changed 2026-12-06, simplification): all users are trusted and the app is not performance sensitive. Waiting is fine as long as the UI shows that work is in progress. The design below builds the happy path simply and keeps only what prevents data loss, UI freezes, duplicate PPTs and writes outside the cache.

## D1. Background work (Q2)

One `BackgroundWork` service in `app` runs every long task off the Swing thread.

| Part | Design |
|---|---|
| Thread | Each task runs as one **virtual thread** (`Thread.ofVirtual()`), so blocking port calls stay simple and cost little |
| Tasks | Start-up, a wizard check (key, token), the library sync, a sign-in wait, a Make slides run, and the **connection monitor**: one long-lived task that loops on a virtual thread, calls the probe, sleeps 5 s, and raises lost and restored events; it is stopped when the app quits (Changed 2026-12-06, simplification: no injected `Sleeper`) |
| One at a time | The button or control that starts a task is disabled while the task runs (FR3.9). There is no per-kind task registry (Changed 2026-12-06, simplification) |
| Reporting | The task reports to a listener held by the view model. The view moves each event to the Swing thread with `SwingUtilities.invokeLater` (contract C3). The UI shows status or progress while it waits |
| Failure | An exception the task does not handle is logged as its code, kind and exception class names (`security-design.md` S3) and reported to the view model as a `PortFailure` of kind `SERVICE` with its error code (Changed 2026-12-06, simplification: the five failure kinds) |
| Tests | A fake `BackgroundWork` runs tasks on the calling thread, so view models are tested without Swing or real threads. One end-to-end test checks that slow work stays off the Swing thread |

`SwingWorker` is not used, because it would tie view models to Swing.

```
// sketch (Changed 2026-12-06, simplification)
interface BackgroundWork { <T> void run(Task<T> task, TaskListener<T> listener); }
```

## D2. Time limits (NFR2.4 to NFR2.10)

(Changed 2026-12-06, simplification.) The limits are ordinary client timeouts. They exist only so a dead connection does not wait forever. Nothing promises a whole-call limit, and there is no future, cancel or grace wrapper around a call.

| Part | Design |
|---|---|
| Values | Plain constants in the adapter that uses them: connect 10 s for every client; connectivity probe and update check 5 s; ESV 10 s; Google read 30 s; library archive 5 minutes. The sign-in wait stays 5 minutes (`security-design.md` S4) |
| Google clients | The Google library's standard `NetHttpTransport`. The existing `HttpRequestInitializer` sets the connect timeout and the read timeout on every request |
| ESV, library, update check, probe | Plain synchronous `java.net.http.HttpClient.send`, with the connect timeout on the client and the call's value in `HttpRequest.timeout` |
| Result of a timeout | The adapter throws `PortFailure` of kind `CONNECTION` (contract C2). Timeout and offline share one message |
| Production | The constants are the only values. No code reads a system property, environment variable or file to change a timeout |
| Tests | No timing tests. Adapter tests check one successful request, the main credentials failure and one representative service failure (NFR13) |
| Guard | Removed (Changed 2026-12-06, simplification): no source scan for timeout values; NFR2.10's guard test is deleted |

## D3. Retries (contract C2, functional-spec R16)

(Changed 2026-12-06, simplification.) One small `RetryOnce` in `core` holds the retry rule. No retry library is added.

| Rule | Value |
|---|---|
| Which call | `SlideWriterPort.writeRow` and `TemplateCopyPort.clearNotes` (both safe to repeat). `copyTemplate` is never retried; no other call is retried |
| Which failures | A `PortFailure` that carries a retry hint: Google answered rate limited (429) or a server error (5xx) |
| Attempts | One retry after the first try |
| Wait | The service's wait hint capped at 5 s, or 2 s when there is no hint. The wait is a plain sleep on the background thread |
| Second failure | Ends the row as Problem (`writeRow`), or ends the run (`clearNotes`) |
| Pacing | Removed (Changed 2026-12-06, simplification): no `WritePacer`, no rolling-minute limit |
| Safety | A retry is safe because `writeRow` is one atomic batch with object ids derived from the row id and position (contract C1). If the retried write fails because the ids already exist, the row is Problem; there is no duplicate-ID recovery |

```
// sketch (Changed 2026-12-06, simplification)
RetryOnce.run(call)   // retries once when failure.retryHint() is present
```

## D4. In-memory caches (Q4)

| Cache | Key | Lifetime and size | Why |
|---|---|---|---|
| ESV passages | The reference as typed | The session; at most 500 verses in all, the oldest dropped first | Fewer calls against the ESV limits; passage text never reaches the disk (FR5.11) |
| `TemplateInfo` | The template id | 10 minutes; cleared on sign-out and when a different Google account signs in | A run reads the template once; an edited template is read again on a later run. `checkAccess` is **never cached**: every run checks access (functional-spec R16), so a changed share is seen at once |
| Parsed configuration | — | Replaced after each sync (Changed 2026-12-06, simplification) | Parsed once and shared (D6) |
| Hymns | The hymn id | Read once from the disk cache at start-up, replaced after each sync (Changed 2026-12-06, simplification) | Parsed once and shared, so each screen reads the same copy |

Nothing else is cached. Every cache is emptied when the app closes, because it lives only in memory.

## D5. Library sync (NFR3.1 to NFR3.4)

(Changed 2026-12-06, simplification.) `LibrarySync` has one operation, `sync(progress)`. The first start and every later start after setup use it, and Reload all hymns uses it too.

| Requirement | Design |
|---|---|
| NFR3.1 | **Archive sync on every start** (Changed 2026-12-06, simplification): there is no changed-file refresh and no refresh time target; the first start and every later start run the same `sync`, with the status "Checking for updates…" shown |
| NFR3.2 | **One archive request**: `GET /repos/{owner}/{repo}/tarball/main`. GitHub answers with a redirect to its download host; the app follows that one redirect by hand, only to `codeload.github.com` and without the `Authorization` header (any other host is refused). The body is read into a temporary folder next to the cache folder and extracted there (`security-design.md` S9). Then `LibrarySync` checks that the `config/` files parse, deletes the old cache folder, and renames the temporary folder to the cache folder. The first download shows a progress bar by bytes read. A later start can take longer and downloads unchanged data; that is accepted. There is no time target |
| Failure | If the download, the extraction or the config check fails, the temporary folder is deleted, the old cache stays, the start-up screen says "Couldn't check for hymn updates", and the app opens with the old cache. With no old cache, the failure shows the "library not available" screen with Try again |
| Hymns | A malformed hymn is skipped and reported and does not block the sync; only `config/` must parse |
| NFR3.3 visible activity | While the sync runs the start-up screen shows "Checking for updates…"; the first download shows a progress bar by bytes read (Changed 2026-12-06, simplification: no cache-read time target) |
| NFR3.4 | U4's (100-slide runs); nothing in U2 |

Removed (Changed 2026-12-06, simplification): per-file refresh, parallel downloads, the persistent per-file index, the more-than-20-files switch to a full download, and the archive size cap. No blob SHA is stored in U2; first-save-wins in U5 computes it from the file's bytes when it saves.

## D6. Start-up flow (Q6, NFR2.1 to NFR2.3)

(Changed 2026-12-06, simplification.) `Startup` in `core` is one linear flow. The screen shows its current status at each step.

| Part | Design |
|---|---|
| Flow | The single-copy lock; delete stale temporary files and a leftover temporary library folder; load `secrets.json`; connectivity probe (no connection: the NC screen, which checks again every 5 s); update check; the wizard if setup data is missing; otherwise `sync` (old cache on failure with the note; the "library not available" screen when there is no cache); load the configuration; open the window |
| Timing | Removed (Changed 2026-12-06, simplification): no start-up time target, no per-step budgets, no timing log lines, no over-budget warnings |
| Shared work | The configuration is read and parsed once and shared with every consumer |
| One window build | The first window is built only after the keys and configuration are loaded, so no screen is built twice |
| Check | A `Startup` test with fakes checks the successful screen sequence, the old-cache fallback and the no-cache screen |

The single-copy lock is taken first, before any other work, so a second copy exits at once (FR3.10). Then the stale temporary files are deleted and `secrets.json` is loaded (registering every secret with the `Redactor`, `security-design.md` S3), before any call that uses a key.

## D7. Reliable writes and data compatibility (NFR11, NFR12)

| Requirement | Design |
|---|---|
| NFR11.1, NFR11.2 atomic writes, full disk | Every write goes through `PrivateFiles` in `core`: create a temporary file in the same folder (owner-only on macOS, `security-design.md` S1), write, flush to disk, then rename over the old file with an atomic move. A failure at any step removes the temporary file and leaves the old file untouched, and the caller gets a clear message |
| NFR11.3 interrupted download | (Changed 2026-12-06, simplification.) There is no marker file. The cache folder only ever appears by renaming a complete, checked temporary folder (D5). A leftover temporary folder is deleted at the next start. If the app stops between deleting the old cache and the rename, the next start finds no cache and runs the first download |
| NFR11.4 lock released on a crash | `SingleInstanceGuard` holds a `FileChannel.tryLock` on a lock file in the app-data folder for the life of the process; the operating system releases it when the process ends |
| NFR11.5 one bad hymn among good ones | Each hymn is parsed on its own; a failure is collected in the sync result and the rest are kept |
| NFR12.1 to NFR12.3 schema versions | (Changed 2026-12-06, simplification.) Only shared files (hymns, configuration) and the setup file carry `schemaVersion`. Their reader reads it first; a known version is parsed with unknown fields ignored (Jackson `FAIL_ON_UNKNOWN_PROPERTIES` off); a higher version is refused as `INPUT` with a `…_TOO_NEW` code and the update message. `secrets.json` and `settings.json` have no `schemaVersion`; Jackson ignores unknown fields, so an older file that still has the field reads normally |

## D8. Keyboard and contrast (NFR8.1, NFR8.2)

| Requirement | Design |
|---|---|
| NFR8.1 keyboard | Each screen sets its focus order with a `FocusTraversalPolicy` that follows the table in `frontend-components.md`, its initial focus when shown, and its default button through the root pane (`JRootPane.setDefaultButton`). Escape is bound per screen as the functional spec says |
| NFR8.2 contrast | U2 uses FlatLaf's light theme with its standard colours; the status symbols and words use the theme's text colours, not a custom colour. U4 adds and checks the dark theme |

## Sources

- [Q1] Time limits, retries, blocking calls and atomic files, as the NFR Requirements set them; the time limits are now ordinary client timeouts (Changed 2026-12-06, simplification).
- [Q2] One `BackgroundWork` service on virtual threads.
- [Q3] One retry rule in `core`; now `RetryOnce` with one retry (Changed 2026-12-06, simplification).
- [Q4] The three in-memory caches.
- [Q6] Start-up as a sequence of steps; the per-step timing it chose is removed (Changed 2026-12-06, simplification).
- [scope] Requirement ids from U2's `performance-requirements.md`; contract ids from `contract-summary.md`; the simplification decisions of 2026-12-06 (HLD D27).

## Assumptions & Open Questions

- [assumption] The 500-verse cap on the passage cache counts verses, using the number of verses each reply returns.
- [assumption] Downloading the whole archive on every start stays within the shared library service's rate limits, because it is one request per start (Changed 2026-12-06, simplification).
- None otherwise.
