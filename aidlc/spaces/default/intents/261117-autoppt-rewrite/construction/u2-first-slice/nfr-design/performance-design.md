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
| Failure | An exception the task does not handle is logged as its code, kind and exception class names (`security-design.md` S3) and reported to the view model as a `PortFailure` of kind `Unexpected` with its error code (Changed 2026-12-06, S8 dropped) |
| Tests | A fake `BackgroundWork` runs tasks on the calling thread, so view models are tested without Swing or real threads. One end-to-end test checks that slow work stays off the Swing thread |

`SwingWorker` is not used, because it would tie view models to Swing.

```
// sketch (Changed 2026-12-06, simplification)
interface BackgroundWork { <T> void run(Task<T> task, TaskListener<T> listener); }
```

## D2. Time limits (NFR2.4 to NFR2.10)

(Changed 2026-12-06, standard HTTP transports, overrides items 16 and 17.) The limits are ordinary client timeouts plus, for `java.net.http`, a whole-call limit of the same value. They exist only so a dead connection does not wait forever. There is no shared deadline class and no grace wrapper: each `java.net.http` call is `sendAsync(...).get(limit)`, and the request is cancelled when the time is up.

| Part | Design |
|---|---|
| Values | Plain constants in the adapter that uses them: connect 10 s for every client; connectivity probe and update check 5 s; ESV 10 s; Google read 30 s; the shared-library token check 5 s (it only validates the connection); every other shared-library request (commit, listing, each file, archive) 5 minutes. The sign-in wait stays 5 minutes (`security-design.md` S4) |
| Google clients | The Google library's standard `NetHttpTransport`, one shared instance. The existing `HttpRequestInitializer` sets the connect timeout and the read timeout on every request and turns the library's retries and redirects off. The transport has no `PATCH`, so Drive `files.update` goes as `POST` with `X-HTTP-Method-Override: PATCH`, which Google accepts. It does not pass a 401 reply's body on, so a 401 from the token endpoint is mapped by status (contract C11; Changed 2026-12-06, standard HTTP transports) |
| ESV, library, update check, probe | `java.net.http.HttpClient.sendAsync(...).get(limit)`, with the connect timeout on the client and the same value in `HttpRequest.timeout`. The request timeout covers only the wait for the headers, so the `get(limit)` is what ends a body that stops arriving; on the limit the request is cancelled and the call is `TimedOut`. Automatic redirects are off; only the archive redirect is followed, by hand, to the archive host and without the token |
| Result of a timeout | The adapter throws `PortFailure` of kind `TimedOut` (contract C2), its own kind, not `ConnectionLost`; each operation shows the message the functional spec's error table names for it (Changed 2026-12-06, S8 dropped) |
| Production | The constants are the only values. No code reads a system property, environment variable or file to change a timeout |
| Tests | No timing tests. Adapter tests check one successful request, the main credentials failure and one representative service failure (NFR13) |
| Guard | Removed (Changed 2026-12-06, simplification): no source scan for timeout values; NFR2.10's guard test is deleted |

## D3. Retries (contract C2, functional-spec R16)

(Changed 2026-12-06, simplification.) One small `RetryOnce` in `core` holds the retry rule. No retry library is added.

| Rule | Value |
|---|---|
| Which call | `SlideWriterPort.writeRow` and `TemplateCopyPort.clearNotes` (both safe to repeat). `copyTemplate` is never retried; no other call is retried |
| Which failures | Google answered rate limited (429, kind `RateLimited`) or with a server error (5xx, kind `ServerBusy`), with or without a wait hint. Any other failure, a timeout included, is thrown at once (Changed 2026-12-06, simplification) |
| Attempts | One retry after the first try |
| Wait | The service's wait hint capped at 5 s, or 2 s when there is no hint. The wait is a plain sleep on the background thread, through an injected `Sleeper` so tests do not wait. An interrupted wait ends the call as `Unexpected` (`RETRY_INTERRUPTED`) |
| Second failure | Stops the run for both `writeRow` and `clearNotes`: the copy is moved to the Trash and the app shows "Couldn't make the slides…" (Changed 2026-12-06, all or nothing) |
| Pacing | Removed (Changed 2026-12-06, simplification): no `WritePacer`, no rolling-minute limit |
| Safety | A retry is safe because `writeRow` is one atomic batch with object ids derived from the row id and position (contract C1). If the retried write fails because the ids already exist, the run stops and the copy is moved to the Trash; there is no duplicate-ID recovery (Changed 2026-12-06, all or nothing) |

```
// sketch (Changed 2026-12-06, simplification)
RetryOnce.run(call)   // retries once on RateLimited or ServerBusy, after min(hint, 5 s) or 2 s
```

## D4. In-memory caches (Q4)

| Cache | Key | Lifetime and size | Why |
|---|---|---|---|
| ESV passages | The reference as typed | The session; at most 500 verses in all, the oldest dropped first | Fewer calls against the ESV limits; passage text never reaches the disk (FR5.11) |
| `TemplateInfo` | The template id | 10 minutes; cleared on sign-out and when a different Google account signs in | A run reads the template once; an edited template is read again on a later run. `checkAccess` is **never cached**: every run checks access (functional-spec R16), so a changed share is seen at once |
| Parsed configuration | — | Replaced after a refresh or a full download (Changed 2026-12-06, per-file refresh kept) | Parsed once and shared (D6) |
| Hymns | The hymn id | Read once from the disk cache at start-up, replaced after a refresh or a full download (Changed 2026-12-06, per-file refresh kept) | Parsed once and shared, so each screen reads the same copy |

Nothing else is cached. Every cache is emptied when the app closes, because it lives only in memory.

## D5. Library refresh and full download (NFR3.1 to NFR3.4)

(Changed 2026-12-06, per-file refresh kept.) `LibrarySync` implements `LibrarySyncPort`: `refresh()`, `firstDownload(progress)`, `checkToken(candidateToken, candidateRepository)`, `cachedHymns()` and `cachedFile(path)`. `RefreshResult` carries `changedPaths`, `skipped`, `tooNew` and `fullDownloadNeeded`. Each `Hymn` and `LibraryFile` carries the file's Git blob `sha`, which first save wins in U5 sends.

| Requirement | Design |
|---|---|
| Listing | The latest commit of `main` (`commits/main`), then that commit's tree (`git/trees/{tree sha}?recursive=1`), so the listing and a full download come from one snapshot. Only `hymns/<id>.md` and the YAML files under `config/` are kept (Changed 2026-12-06, per-file refresh kept) |
| NFR3.1 refresh of changed files | Runs on every start after setup that finds a complete cache, and on Check for updates. The listing is compared with the per-file SHA index in the marker `library/complete.json`. At most 20 changed files are fetched by blob SHA, up to 4 at a time on virtual threads, into `library/.staging/`; staged files that already have the listed SHA are reused, so an interrupted refresh catches up next time. The staged set is swapped in (below) only when every changed file has arrived; a failure keeps the old set and the old marker. More than 20 changed files: nothing is fetched and `fullDownloadNeeded` sends start-up to the full download. Each request has the ordinary 5 s timeout (D2); there is no time target for the whole refresh (Changed 2026-12-06, per-file refresh kept) |
| NFR3.2 full download | Runs on the first start (wizard step 4), on a start that finds no complete cache, after a refresh that returned `fullDownloadNeeded`, and on Try again on the "library not available" screen. **One archive request**: `GET /repos/{owner}/{repo}/tarball/{commit sha}` for the commit read with the listing. GitHub answers with a redirect; the app follows it by hand, only to `codeload.github.com` and without the `Authorization` header (any other host is refused, `Unexpected`). Apache Commons Compress reads the archive and its files are staged in `library/.staging/` (`security-design.md` S9), then swapped in with the marker. The first download shows a progress bar by bytes read. The request timeout is 5 minutes (connect 10 s), an ordinary timeout (D2); there is no time target (Changed 2026-12-06, per-file refresh kept) |
| Swap | Only when every file has arrived: the marker is renamed to `complete.json.swapping`, the staged files are moved in, the new marker (commit, tree, time, per-file SHA index) is written by temporary file then rename (D7), and the `.swapping` file is deleted. A start that finds `.swapping`, or a marker whose listed files are missing or have another SHA, treats the cache as not complete and runs the full download (Changed 2026-12-06, per-file refresh kept) |
| Bad files | A too-new or unreadable file never replaces a readable cached copy; it is listed in the result (`skipped`, and `tooNew` for too new). One bad hymn is skipped and reported; the rest load. A too-new or unreadable `app.yaml` or `slide-types.yaml` with no readable cached copy blocks the configuration (the update-required screen) (Changed 2026-12-06, per-file refresh kept) |
| Errors | The failure kinds of contract C2: 401, a 404 on the listing, the archive or the token check, and a 403 saying the token cannot reach the repository are `KeyRejected`; a 404 for one blob while the listing works skips that file; 429 and a 403 with rate-limit headers are `RateLimited` with the wait hint where given, 5xx is `ServerBusy`; an archive or reply that cannot be read is `Malformed` (one unreadable file is skipped); a blocking too-new or unreadable configuration is `NeedsAppUpdate`; a timeout is `TimedOut` and a network failure `ConnectionLost` (Changed 2026-12-06, S8 dropped) |
| NFR3.3 visible activity | While the refresh or the full download runs the start-up screen shows "Checking for updates…"; the full download also shows a progress bar by bytes read (Changed 2026-12-06, per-file refresh kept) |
| NFR3.4 | U4's (100-slide runs); nothing in U2 |

The limit of 4 downloads at a time is a working value, low enough to stay inside the shared library service's rate limits (contract C11). Removed (Changed 2026-12-06, simplification): the archive size cap and the whole-call time limits.

## D6. Start-up flow (Q6, NFR2.1 to NFR2.3)

(Changed 2026-12-06, simplification.) `Startup` in `core` is one linear flow. The screen shows its current status at each step.

| Part | Design |
|---|---|
| Flow | The single-copy lock; delete stale temporary files; load `secrets.json`; connectivity probe (no connection: the NC screen, which checks again every 5 s); update check (silent on failure); the wizard at the first missing step if setup data is missing. **No complete cache**: `firstDownload` with the status "Checking for updates…" and the progress bar; a failure shows the "library not available" screen with Try again, or the update-required screen for a blocking too-new configuration. **A complete cache**: `refresh()`. A non-empty `tooNew` gives the note "A newer version of AutoPPT is needed…". `fullDownloadNeeded` runs the full download over the cache (S1d); if that fails, the app opens with the cache and "Couldn't check for hymn updates", never the "library not available" or update-required screen. A failed refresh opens with the cache and "Couldn't check for hymn updates", or "Ask the developer for a new setup file" for rejected credentials; a blocking too-new configuration with no readable copy goes to the update-required screen. Then "Getting ready…", load the configuration, open the window (Changed 2026-12-06, per-file refresh kept) |
| Timing | Removed (Changed 2026-12-06, simplification): no start-up time target, no per-step budgets, no timing log lines, no over-budget warnings |
| Shared work | The configuration is read and parsed once and shared with every consumer |
| One window build | The first window is built only after the keys and configuration are loaded, so no screen is built twice |
| Check | A `Startup` test with fakes checks the successful screen sequence, the cache fallback with its note and the no-cache screen (Changed 2026-12-06, per-file refresh kept) |

The single-copy lock is taken first, before any other work, so a second copy exits at once (FR3.10). Then the stale temporary files are deleted and `secrets.json` is loaded (registering every secret with the `Redactor`, `security-design.md` S3), before any call that uses a key.

## D7. Reliable writes and data compatibility (NFR11, NFR12)

| Requirement | Design |
|---|---|
| NFR11.1, NFR11.2 atomic writes, full disk | Every write goes through `PrivateFiles` in `core`: create a temporary file in the same folder (owner-only on macOS, `security-design.md` S1), write, flush to disk, then rename over the old file with an atomic move. A failure at any step removes the temporary file and leaves the old file untouched, and the caller gets a clear message |
| NFR11.3 cache complete only with the marker | (Changed 2026-12-06, per-file refresh kept.) `LibrarySync` writes `library/complete.json` last, through the same atomic write; a missing marker means "no complete cache" (functional-spec R8). Before moving staged files in, it renames the old marker to `library/complete.json.swapping`, and deletes that file after the new marker is written. A start that finds `.swapping`, or a marker whose listed files are missing or have another SHA, treats the cache as not complete and runs the full download, so a crash mid-swap never leaves a mixed set under a complete marker (D5) |
| NFR11.4 lock released on a crash | `SingleInstanceGuard` holds a `FileChannel.tryLock` on a lock file in the app-data folder for the life of the process; the operating system releases it when the process ends |
| NFR11.5 one bad hymn among good ones | Each hymn is parsed on its own; a failure is collected in the refresh result (`skipped`, and `tooNew` for too new) and the rest are kept. A bad file never replaces a readable cached copy (D5) (Changed 2026-12-06, per-file refresh kept) |
| NFR12.1 to NFR12.3 schema versions | (Changed 2026-12-06, simplification.) Only shared files (hymns, configuration) and the setup file carry `schemaVersion`. Their reader reads it first; a known version is parsed with unknown fields ignored (Jackson `FAIL_ON_UNKNOWN_PROPERTIES` off); a higher version is refused as `NeedsAppUpdate` with the update message (Changed 2026-12-06, S8 dropped). `secrets.json` and `settings.json` have no `schemaVersion`; Jackson ignores unknown fields, so an older file that still has the field reads normally |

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
- [assumption] Up to 4 downloads at a time and at most 20 changed files per refresh stay inside the shared library service's rate limits for a 500-hymn library; a larger change costs one archive request (Changed 2026-12-06, per-file refresh kept).
- None otherwise.
