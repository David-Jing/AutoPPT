# Performance Requirements: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). This file sets U2's responsiveness, reliability and data-compatibility requirements. It stands alone: U2 is a `ui` Unit, so it has no separate scalability, reliability or observability file, and the points of those that apply to U2 are written here. Security is in `security-requirements.md`, and the tools are in `tech-stack-decisions.md`.

Inputs: `functional-spec.md` and `frontend-components.md` (U2's Functional Design), `requirements.md` (NFR1 to NFR18), `contract-summary.md` (C1 timeouts, C2 failure kinds), and `nfr-requirements-questions.md` (Q1 to Q6).

Each requirement carries its inception id with a sub-number (for example `NFR2.1`). The app is not performance sensitive: waiting is fine as long as the UI shows that work is in progress (HLD D27). A **timeout** only stops a dead connection from waiting forever; a call that passes it ends as a `TimedOut` failure (contract C2) (Changed 2026-12-06, S8 dropped). Nothing promises a time for a whole call or for start-up (Changed 2026-12-06, simplification).

## Start-up speed (NFR2)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR2.1 | Start-up is one linear flow: connection check, update check, the wizard if setup data is missing, otherwise the library refresh (or the full download when there is no complete cache, NFR3.2), loading the configuration, opening the window. The start-up screen shows its current status at each step. There is no time target (Changed 2026-12-06, per-file refresh kept). | A walk-through of start-up on macOS and Windows |
| **NFR2.2** Removed (Changed 2026-12-06, simplification): the 8-second start-up budget and its per-step timings are gone; NFR2.1's visible status replaces them. | | |
| NFR2.3 | The UI never freezes. Blocking work (every service call, the library sync, file reads and writes) never runs on the Swing thread: it runs on a virtual thread, its result is delivered on the Swing thread, and the UI shows status or progress while it waits. The button that starts a task is disabled while the task runs (Changed 2026-12-06, simplification). | One end-to-end test runs a slow action and checks the Swing thread stays free |
| NFR2.4 | Every network call has an ordinary timeout (NFR2.5 to NFR2.9), set as a plain constant on the HTTP client or request: a connect timeout and a request or read timeout. The `java.net.http` calls (the connection check, ESV, and every request to the shared library) also have a whole-call limit of the same value: the request is cancelled when the time is up, because `java.net.http`'s request timeout covers only the wait for the headers, and a body that stops arriving would otherwise wait on. Google calls use the standard transport's read timeout, which covers a stalled body. A timeout ends as a `TimedOut` failure with the message of the step that failed (functional-spec SM1, the error table) (Changed 2026-12-06, standard HTTP transports, overrides items 16 and 17; (Changed 2026-12-06, S8 dropped)). | Code review of each adapter's timeout settings |

## Library speed (NFR3)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR3.1 | **Refresh of changed files.** Every start after setup that finds a complete cache, and Check for updates, runs `refresh()`. It reads the listing from one snapshot: the latest commit of `main`, then that commit's tree. It keeps only `hymns/<id>.md` and the YAML files under `config/`, and compares the listing with the per-file SHA index in the cache marker `library/complete.json`. At most 20 changed files are fetched by blob SHA, up to 4 at a time, into `library/.staging/`. Staged files that already have the listed SHA are reused, so an interrupted refresh catches up next time. The staged files are swapped in only when every changed file has arrived (NFR11.3). More than 20 changed files fetch nothing and return `fullDownloadNeeded`, and start-up then runs the full download over the cache (NFR3.2). A failed refresh keeps the cache: the app opens with it and the start-up screen says "Couldn't check for hymn updates". Each request has an ordinary timeout (NFR2.5); there is no time target for the whole refresh (Changed 2026-12-06, per-file refresh kept). | Library adapter tests with a fake library: changed files are fetched and swapped in; more than 20 changed files return `fullDownloadNeeded` and fetch nothing; an interrupted refresh keeps the old set and the old marker, and a later refresh reuses the staged files |
| NFR3.2 | **The full download is one archive request**: the repository tarball of the commit read with the listing, so it costs one of the shared token's 5,000 requests an hour, not about 500. It runs on the first start (wizard step 4), on a start that finds no complete cache, after a refresh that returned `fullDownloadNeeded`, and on Try again on the "library not available" screen. Its files are staged in `library/.staging/` and swapped in only when all have arrived (NFR11.3). If it fails, the old cache stays when there is one; with no cache, the "library not available" screen offers Try again. There is no time target (Changed 2026-12-06, per-file refresh kept). | A library adapter test with a fake archive; a first download of the real library by hand |
| NFR3.3 | **Visible activity.** While the refresh or the full download runs, the start-up screen says "Checking for updates…"; the full download also shows a progress bar by bytes read (Changed 2026-12-06, per-file refresh kept). | A walk-through of a first start and a later start |
| NFR3.4 | The 3.5-minute value for a 100-slide PPT is U4's and is recorded only, not a pass or fail criterion (NFR3a) (Changed 2026-12-06, simplification). U2 makes one row. | Not checked in U2 |

## Call timeouts (contract C1)

(Changed 2026-12-06, simplification.) Every call also has a 10-second connect timeout. The values below are plain constants in the adapter that makes the call; they exist only so a dead connection does not wait forever.

| Id | Call | Timeout |
|---|---|---|
| NFR2.5 | Connection check and update check | 5 s each (Changed 2026-12-06, standard HTTP transports) |
| NFR2.6 | ESV passage and key check; the shared-library token check in the wizard | ESV 10 s each; the token check 5 s, because it only validates the connection (Changed 2026-12-06, overrides item 18) |
| NFR2.7 | Every Google call (access check, template read, copy, row write, finish, mark finished, access token) | 30 s read timeout each (Changed 2026-12-06, simplification) |
| NFR2.8 | Sign-in | 5 minutes, or the user's Cancel, ending as `CANCELLED` |
| NFR2.9 | Every download and listing request to the shared library: the commit, the refresh listing, each changed file, and the full download's archive request | 5 minutes each, because a weak connection or a large repository can be slow (Changed 2026-12-06, standard HTTP transports, overrides item 16) |

**NFR2.10** Removed (Changed 2026-12-06, simplification): there is no scaled test timeout factory and no source scan; timeouts are plain constants checked by code review (NFR2.4).

## The thin run (NFR1)

NFR1 (about 2 minutes for a PPT of up to 60 slides) is a reference value recorded on the full run in U4, not a pass or fail criterion (Changed 2026-12-06, simplification). U2 runs one passage row. U2's one-row run should finish in under about 20 seconds on a home connection (one access check, one read, the ESV calls, one copy, one row write, finish and mark finished). This is a working value for the demo and not a requirement of its own (Changed 2026-12-06, simplification).

## Reliability of what U2 writes (NFR11)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR11.1 | `secrets.json`, `settings.json` and the cache marker `library/complete.json` are written by temporary file then rename, so an interrupted write never replaces the last good file (Changed 2026-12-06, per-file refresh kept). | A test stops the write between the two steps and reads the previous file |
| NFR11.2 | A full disk fails with a clear message and the previous good file survives. | A test with a file system that refuses the write |
| NFR11.3 | The library cache is complete only when the marker exists, every file it lists is there with its listed SHA, and no `complete.json.swapping` file is left. The swap runs only when every file has arrived: the old marker is renamed to `complete.json.swapping`, the staged files are moved in, the new marker (commit, tree, time, per-file SHA index) is written by temporary file then rename, and the `.swapping` file is deleted. A start that finds the cache not complete runs the full download, so an interrupted first download or swap is recovered at the next start (functional-spec R8, S1d) (Changed 2026-12-06, per-file refresh kept). | Tests start with a `.swapping` file, with a listed file missing and with a listed file whose bytes changed, and check each cache is treated as not complete |
| NFR11.4 | A crash never blocks the next launch: the single-copy lock is released when the process ends (FR3.10). | Kill the app and launch it again |
| NFR11.5 | One malformed or too-new hymn among good ones is skipped and reported, and every valid hymn still loads. A too-new or unreadable file never replaces a readable cached copy; it is listed in the result (`skipped`, and `tooNew` for a too-new file). A too-new or unreadable `app.yaml` or `slide-types.yaml` with no readable cached copy blocks the configuration (the update-required screen) (Changed 2026-12-06, per-file refresh kept). | A test with one bad hymn in a fake library; a test with a too-new file and a readable cached copy |

## Data compatibility (NFR12)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR12.1 | Only the shared files (hymns and configuration) and the setup file carry a whole-number `schemaVersion` (contract versioning policy). `secrets.json` and `settings.json` carry none (Changed 2026-12-06, simplification). | A test of each shared-file and setup-file reader with a file of version 1 |
| NFR12.2 | A shared or setup file with a higher version than the app knows is refused with the update message. A too-new shared file never replaces a readable cached copy (NFR11.5) (functional-spec R9, state UR) (Changed 2026-12-06, per-file refresh kept). | A test with a setup file of version 2 |
| NFR12.3 | A field the app does not know is ignored. For `secrets.json` and `settings.json`, Jackson ignores unknown fields, so an older file that still holds `schemaVersion` reads normally with no special reader (Changed 2026-12-06, simplification). | A test with an extra field |

## Usability targets U2 meets (NFR8)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR8.1 | Every U2 screen (start-up, wizard, cover, already-open message, slice window) is usable by keyboard alone, with the tab order, initial focus and default buttons of `frontend-components.md`. | A keyboard-only walk-through of each screen |
| NFR8.2 | Text contrast is at least 4.5:1 in the light theme, which is the only theme U2 ships. NFR8 is therefore only partly covered here: the dark theme and its contrast check are owned by U4 (`u4-service-builder`, Settings). | A contrast measure of each screen |

## Sources

- [Q1] The speed targets and time limits from NFR2, NFR3 and contract C1, replaced on 2026-12-06 by visible status and ordinary timeouts (simplification).
- [Q6] Start-up steps; the 8-second budget it set was removed on 2026-12-06 (simplification).
- [review R-04, R-05, R-07 of iteration 1] NFR8 partly covered, as the developer decided. The refresh target and the time-limit tests from these reviews were removed on 2026-12-06 (simplification).
- [simplification 2026-12-06] The developer's approved simplification (HLD D27): ordinary timeouts, no budgets and no source scans.
- [per-file refresh kept 2026-12-06] The developer's decision, item 12 of `simplification-overrides.md`: the archive sync on every start was reverted (commit 70f3835), and the per-file refresh, the SHA index, staging, the swap marker and `fullDownloadNeeded` stay (Changed 2026-12-06, per-file refresh kept).
- [scope] Requirement ids come from `requirements.md`; workflow and state names from `functional-spec.md`.

## Assumptions & Open Questions

- [assumption] "A home connection" means a working broadband connection of at least 10 Mbit/s.
- [assumption] The 20-second figure for the one-row run is a working value for the demo only.
- [assumption] NFR8 is a usability requirement, kept here because U2 has no separate file for it.
- None otherwise.
