# Performance Design: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). This file designs how U2 meets its speed, time-limit, reliability and data-compatibility requirements (`performance-requirements.md`). It stands alone: the security design is in `security-design.md`, and the place of each part in the modules is in `logical-components.md`. U2 is a `ui` Unit, so the points of reliability that apply to it are designed here.

Inputs: U2's `performance-requirements.md`, `security-requirements.md` and `tech-stack-decisions.md`, `functional-spec.md`, `contract-summary.md` (C1 to C3, C11), `components.md`, and `nfr-design-questions.md` (Q1 to Q6). Sketches are short and illustrative; the code is Code Generation's.

## D1. Background work (Q2)

One `BackgroundWork` service in `app` runs every long task off the Swing thread.

| Part | Design |
|---|---|
| Thread | Each task runs as one **virtual thread** (`Thread.ofVirtual()`), so blocking port calls stay simple and cost little |
| Kinds of task | Start-up, a wizard check (key, token), the full download, a sign-in wait, a Make slides run, and the **connection monitor**: one long-lived task that loops on a virtual thread, calls the probe, sleeps 5 s through the injected `Sleeper`, and raises lost and restored events; it is stopped when the app quits |
| One at a time | At most one task of each kind runs at once. A second request of the same kind is refused (the button is also off, FR3.9) |
| Reporting | The task reports to a listener held by the view model. The view moves each event to the Swing thread with `SwingUtilities.invokeLater` (contract C3) |
| Failure | An exception the task does not handle is written to the log (through the redactor) and reported to the view model as `Unexpected` with its error code |
| Tests | A fake `BackgroundWork` runs tasks on the calling thread, so view models are tested without Swing or real threads |

`SwingWorker` is not used, because it would tie view models to Swing.

```
// sketch
interface BackgroundWork { <T> void run(TaskKind kind, Task<T> task, TaskListener<T> listener); }
```

## D2. Time limits (NFR2.4 to NFR2.10)

| Part | Design |
|---|---|
| Where the values live | `TimeLimits`, an immutable value object in `core`. `TimeLimits.standard()` holds the values of NFR2.5 to NFR2.9 (5 s, 10 s, 30 s, 5 minutes, 60 s) |
| Who enforces them | Each adapter, with a **hard whole-call deadline**. The adapter runs the call on a virtual thread as a future and waits for it until the deadline (`Future.get(remaining, ...)`) from a monotonic clock. At the deadline it cancels the future and closes the connection (for `java.net.http`, cancelling the response future aborts the exchange; the Google clients run over `JdkHttpTransport`, the app's own `HttpTransport` on `java.net.http.HttpClient`, so the same `sendAsync` future is cancelled; there is one deadline mechanism for every adapter (changed 2026-12-05, review S-03)), so a reply that dribbles its body slowly cannot outlast the limit. It also passes the remaining time to the HTTP client as the request and read timeouts, and checks the deadline between the steps of a multi-request call (for example a full download) |
| Result of passing a limit | The adapter throws `PortFailure` of kind `TimedOut` (contract C2) |
| Production | Guice binds `TimeLimits.standard()` only. No code in `app`, `google`, `esv` or `library` reads a system property, environment variable or file to change a limit |
| Tests | A scaled factory (for example a factor of 0.01, so 60 s becomes 600 ms) lives in the `testFixtures` source set only. Adapter tests run against WireMock replies delayed just past and just under each scaled limit, and against a reply whose body is sent in small chunks over twice the limit (it must end as `TimedOut` at the limit) |
| Guard | A test scans the production source sets for a read of a property, variable or file that sets a limit, and for any use of the scaled factory (NFR2.10) |

## D3. Retries (contract C2, functional-spec R16)

One `RetryPolicy` in `core` holds the retry rule (Q3). No retry library is added.

| Rule | Value |
|---|---|
| Which call | `SlideWriterPort.writeRow` and `TemplateCopyPort.clearNotes` (both idempotent; clearNotes added 2026-12-05). `copyTemplate` is never retried; no other call is retried |
| Which failures | `RateLimited`, `ServerBusy`, `TimedOut` |
| Attempts | 3 retries after the first try |
| Waits | `ServerBusy` and `TimedOut`: 1 s, 2 s and 4 s, each with up to 20% random extra. `RateLimited` with a wait hint: the hint. `RateLimited` with no hint: 10 s, 20 s and 40 s plus up to 20%, so the three waits cover Slides' 60-second quota window (changed 2026-12-05, review A-08) |
| Pacing | A `WritePacer` in `core` lets at most 50 Slides write requests (`clearNotes`, `writeRow`, `finish`, `markFinished`) through in any rolling 60 s, below Slides' 60 per minute per user; a call that would pass it waits through the injected `Sleeper`. The clock and sleeper are injected, so tests do not wait (added 2026-12-05, review A-08) |
| Stop | When a wait hint is over 60 s, the retries stop and the row is Problem |
| Waiting | Through an injected `Sleeper`, so tests do not wait. The random part comes from an injected source, so tests are repeatable |
| Safety | A retry is safe because `writeRow` is one atomic batch with object ids derived from the row id and position (contract C1) |

```
// sketch
RetryPolicy.run(call, failure -> failure.kind() in {RateLimited, ServerBusy, TimedOut})
```

## D4. In-memory caches (Q4)

| Cache | Key | Lifetime and size | Why |
|---|---|---|---|
| ESV passages | The reference as typed | The session; at most 500 verses in all, the oldest dropped first | Fewer calls against the ESV limits; passage text never reaches the disk (FR5.11) |
| `TemplateInfo` | The template id | 10 minutes; cleared on sign-out and when a different Google account signs in | A run reads the template once; an edited template is read again on a later run. `checkAccess` is **never cached**: every run checks access (functional-spec R16), so a changed share is seen at once |
| Parsed configuration | — | Replaced after each refresh | Parsed once and shared (D6) |
| Hymns | The hymn id | Read once from the disk cache at start-up, replaced after a refresh | NFR3.3: reading the cache stays under 1 s |

Nothing else is cached. Every cache is emptied when the app closes, because it lives only in memory.

## D5. Library speed (NFR3.1 to NFR3.4)

| Requirement | Design |
|---|---|
| NFR3.1 refresh within 3 s | One listing request, compared with the per-file SHA index in the marker. Up to 20 changed files are downloaded (up to 4 at a time on virtual threads) into `library/.staging/`; files already staged with the listed SHA are reused. Only when all have arrived is the staged set moved in and the new marker written last; a timeout keeps the old set and the old marker, and the staged files help the next refresh catch up. More than 20 changed files: nothing is downloaded and `fullDownloadNeeded` sends start-up to the full download with progress (changed 2026-12-05, review S-04) |
| NFR3.2 full download of 500 hymns within 30 s | **One archive request**: `GET /repos/{owner}/{repo}/tarball/{commit sha}` for the commit read with the listing (changed 2026-12-05, P-5/N-2: not the tree SHA), the 302 followed by hand without the `Authorization` header to `codeload.github.com` (any other host refused), the body read up to its own 50 MB cap (N-3) with progress by bytes read, its single top-level folder stripped (P-5), unpacked into staging (only `hymns/` and `config/` entries; no links, no `..`), then swapped in with the marker. The whole call is limited to 60 s. Reload all hymns uses the same download into its temporary copy (changed 2026-12-05, reviews S-05 and A-07) |
| NFR3.3 cache read under 1 s | Files are read in one pass at start-up and parsed once; the configuration is parsed before the hymns, so the window can be built first |
| NFR3.4 | U4's (100-slide runs); nothing in U2 |

The limit of 4 downloads at a time is a working value, low enough to stay inside the shared library service's rate limits (contract C11).

## D6. Start-up budget (Q6, NFR2.1 to NFR2.3)

| Part | Design |
|---|---|
| Timing | `Startup` times each step with a monotonic clock (`System.nanoTime`) |
| Log | One INFO line per step, for example `startup step=refresh ms=812`, and a total at the end (`startup total ms=4120`) |
| Over budget | A step that goes over its budget in NFR2.2 writes one WARN line and does nothing else. The time limit (D2) is the only failure |
| Shared work | The configuration is read and parsed once and shared with every consumer |
| One window build | The first window is built only after the keys and configuration are loaded, so no screen is built twice |
| Check | A test runs start-up with fakes that answer at once and checks the total is under 1 s (NFR2.3) |

The single-copy lock is taken first, before any other work, so a second copy exits at once (FR3.10). Then the stale temporary files are deleted and `secrets.json` is loaded (registering every secret with the `Redactor`, `security-design.md` S3), before any call that uses a key. The timing of D6 lives in `Startup` in `core`.

## D7. Reliable writes and data compatibility (NFR11, NFR12)

| Requirement | Design |
|---|---|
| NFR11.1, NFR11.2 atomic writes, full disk | Every write goes through `PrivateFiles` in `core`: create an owner-only temporary file in the same folder, write, flush to disk, then rename over the old file with an atomic move. A failure at any step removes the temporary file and leaves the old file untouched, and the caller gets a clear message |
| NFR11.3 cache complete only with the marker | `LibrarySync` writes `library/complete.json` last, through the same atomic write; a missing marker means "no complete cache" (functional-spec R8). Before moving staged files in, it renames the old marker to `library/complete.json.swapping`, and deletes that file after the new marker is written; a start that finds it treats the cache as not complete and runs the full download, so a crash mid-swap never leaves a mixed set under a complete marker (changed 2026-12-05, verification N-4) |
| NFR11.4 lock released on a crash | `SingleInstanceGuard` holds a `FileChannel.tryLock` on a lock file in the app-data folder for the life of the process; the operating system releases it when the process ends |
| NFR11.5 one bad hymn among good ones | Each hymn is parsed on its own; a failure is collected in the refresh result and the rest are kept |
| NFR12.1 to NFR12.3 schema versions | Every reader first reads `schemaVersion`. A known version is parsed with unknown fields ignored (Jackson `FAIL_ON_UNKNOWN_PROPERTIES` off); a higher version is refused as `NeedsAppUpdate` and the readable cached copy is kept |

## D8. Keyboard and contrast (NFR8.1, NFR8.2)

| Requirement | Design |
|---|---|
| NFR8.1 keyboard | Each screen sets its focus order with a `FocusTraversalPolicy` that follows the table in `frontend-components.md`, its initial focus when shown, and its default button through the root pane (`JRootPane.setDefaultButton`). Escape is bound per screen as the functional spec says |
| NFR8.2 contrast | U2 uses FlatLaf's light theme with its standard colours; the status symbols and words use the theme's text colours, not a custom colour. U4 adds and checks the dark theme |

## Sources

- [Q1] Time limits, retries, blocking calls, atomic files and the reply limit, as the NFR Requirements set them.
- [Q2] One `BackgroundWork` service on virtual threads.
- [Q3] One `RetryPolicy` in `core`, with an injected `Sleeper`.
- [Q4] The three in-memory caches.
- [Q6] Per-step timing and logging at start-up.
- [scope] Requirement ids from U2's `performance-requirements.md`; contract ids from `contract-summary.md`.

## Assumptions & Open Questions

- [assumption] Up to 4 downloads at a time stays inside the shared library service's rate limits for a 500-hymn library. A `RateLimited` reply slows the download down by the wait hint.
- [assumption] The 500-verse cap on the passage cache counts verses, using the number of verses each reply returns.
- None otherwise.
