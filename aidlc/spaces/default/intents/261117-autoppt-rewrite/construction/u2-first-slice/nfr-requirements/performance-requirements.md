# Performance Requirements: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). This file sets U2's measurable speed, reliability and data-compatibility targets. It stands alone: U2 is a `ui` Unit, so it has no separate scalability, reliability or observability file, and the points of those that apply to U2 are written here. Security is in `security-requirements.md`, and the tools are in `tech-stack-decisions.md`.

Inputs: `functional-spec.md` and `frontend-components.md` (U2's Functional Design), `requirements.md` (NFR1 to NFR18), `contract-summary.md` (C1 time limits, C2 failure kinds), and `nfr-requirements-questions.md` (Q1 to Q6).

Each requirement carries its inception id with a sub-number (for example `NFR2.1`). A **time limit** is a failure limit: a call that passes it ends as `TimedOut` (contract C1). A **target** is what the normal case must meet.

## Start-up speed (NFR2)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR2.1 | With every start-up check answering normally on a home connection, the slice window (the main window in U4) opens within 10 seconds of launch. | Time start-up by hand on macOS and Windows; the log's step timings add up to under 10 seconds |
| NFR2.2 | Budget for the normal case (Q6), about 8 seconds in all with 2 seconds to spare: the single-copy lock and the start-up window under 1 s; the connection check under 1 s; the update check under 1 s; the refresh of changed files under 3 s (NFR3.1); loading the keys and the configuration under 1 s; opening the window under 1 s. | Each step's duration is written to the log at INFO (security-requirements NFR9.6) |
| NFR2.3 | The app's own code adds no more than 1 second to start-up beyond the time the services take. | A test runs start-up with fakes that answer at once and checks it finishes within 1 second |
| NFR2.4 | The failure limits stay as contract C1 sets them: 5 s for the connection check, 5 s for the update check, 5 s for the refresh, 60 s for a full download. A timeout is a failure path with its own message (functional-spec SM1, the error table), not part of the 10-second target. **Each limit is enforced by the adapter** (the HTTP client's request timeout and a whole-call deadline in the adapter), not by its caller. | Adapter tests against WireMock replies delayed past the limit (with the limits scaled down through a test-only `TimeLimits` value, so a 60 s limit runs as 600 ms): each call ends as `TimedOut`; a test with a delay just under the limit succeeds |

## Library speed (NFR3)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR3.1 | A start-up refresh of changed shared-library files completes within **3 seconds** in the normal case (up to 20 changed files on a home connection). Its time limit is 5 seconds (FR1.4); passing it is the failure path, not the target. NFR3(b)'s "within 5 seconds" is met by the 3-second target. When more than 20 files changed, the refresh fetches nothing and start-up runs the full download with a progress bar (NFR3.2) instead of timing out on every start (added 2026-12-05, review S-04). | Time a refresh of 20 changed hymns against the real library; a test with a WireMock library that answers at once checks the code adds under 1 second |
| NFR3.2 | The first full download of 500 hymns completes within 30 seconds on a home connection. 30 seconds is the target; 60 seconds is the failure limit, so a slow working connection does not fail (contract C1). It is **one archive request** (the repository tarball) rather than one request per file, so it costs one of the shared token's 5,000 requests an hour, not about 500 (changed 2026-12-05, reviews S-05 and A-07). | Time a first download of the real library; a fake archive of 500 hymns checks the code adds under 3 seconds |
| NFR3.3 | Reading the cache at start-up (500 hymns and the configuration) takes under 1 second. | A test reads a cache of 500 hymn files |
| NFR3.4 | The size targets for making a 100-slide PPT are U4's (NFR3a). U2 makes one row. | Not checked in U2 |

## Call time limits (contract C1)

| Id | Call | Limit |
|---|---|---|
| NFR2.5 | Connection check, refresh, update check | 5 s each |
| NFR2.6 | ESV passage, key check, token check | 10 s each |
| NFR2.7 | Every Google call (access check, template read, copy, row write, finish, mark finished, access token) | 30 s each |
| NFR2.8 | Sign-in | 5 minutes, ending as `CANCELLED` |
| NFR2.9 | Full download | 60 s |

A limit covers the whole call and is enforced by the adapter that makes the call (NFR2.4). Every limit is held in one value object in `core`, `TimeLimits`, so U3 to U7 use the same values; a code search finds no other timeout value. **Production code uses only `TimeLimits.standard()`**, the values in the table above. Scaled-down limits are made only by test code, through a constructor or factory that lives in the test fixtures; production code reads no system property, environment variable or file to change a limit. Each limit is checked by an adapter test against a WireMock reply delayed past it, with the limits scaled down for the test.

| Id | Requirement | How it is checked |
|---|---|---|
| NFR2.10 | Production code cannot change a time limit: `TimeLimits` is a value object, the app wires only `TimeLimits.standard()` through Guice, and the scaled factory exists only in the `testFixtures` source set. | A test scans the production source sets for any read of a system property, environment variable or file that sets a limit, and for any use of the scaled factory, and finds none |

## The thin run (NFR1)

NFR1 (at most 2 minutes for a PPT of up to 60 slides) is measured on the full run in U4. U2 runs one passage row. U2's one-row run should finish in under 20 seconds on a home connection (one access check, one read, the ESV calls, one copy, one row write, finish and mark finished, each well under its 30-second limit). This is a working value for the demo and not a requirement of its own.

## Reliability of what U2 writes (NFR11)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR11.1 | `secrets.json`, `settings.json` and the cache marker are written by temporary file then rename, so an interrupted write never replaces the last good file. | A test kills the write between the two steps and reads the previous file |
| NFR11.2 | A full disk fails with a clear message and the previous good file survives. | A test with a file system that refuses the write |
| NFR11.3 | The library cache is complete only when the marker exists, and an interrupted first download is recovered at the next start (functional-spec R8, S1d). | A test removes the marker and starts the app with fakes |
| NFR11.4 | A crash never blocks the next launch: the single-copy lock is released when the process ends (FR3.10). | Kill the app and launch it again |
| NFR11.5 | One malformed or too-new hymn among good ones is skipped and reported, and every valid hymn still loads. | A test with one bad file in a fake library |

## Data compatibility (NFR12)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR12.1 | Every file U2 reads or writes carries a whole-number `schemaVersion` (contract versioning policy). | A test of each reader with a file of version 1 |
| NFR12.2 | A file with a higher version than the app knows is refused with the update message and never replaces a readable cached copy (functional-spec R9, state UR). | A test with a file of version 2 |
| NFR12.3 | A field the app does not know is ignored while the version is one it knows. | A test with an extra field |

## Usability targets U2 meets (NFR8)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR8.1 | Every U2 screen (start-up, wizard, cover, already-open message, slice window) is usable by keyboard alone, with the tab order, initial focus and default buttons of `frontend-components.md`. | A keyboard-only walk-through of each screen |
| NFR8.2 | Text contrast is at least 4.5:1 in the light theme, which is the only theme U2 ships. NFR8 is therefore only partly covered here: the dark theme and its contrast check are owned by U4 (`u4-service-builder`, Settings). | A contrast measure of each screen |

## Sources

- [Q1] The speed targets and time limits from NFR2, NFR3 and contract C1.
- [Q6] The 8-second budget for start-up, with each step logged.
- [review R-04, R-05, R-07 of iteration 1] One refresh target of 3 s with a 5 s limit, adapter-level time-limit tests, and NFR8 partly covered, as the developer decided.
- [scope] Requirement ids come from `requirements.md`; workflow and state names from `functional-spec.md`.

## Assumptions & Open Questions

- [assumption] "A home connection" means a working broadband connection of at least 10 Mbit/s. Times are measured on such a connection.
- [decided] Scaled limits come only from a test-only `TimeLimits` value, never from a setting (review R-12).
- [assumption] The 20-second figure for the one-row run is a working value for the demo only.
- [assumption] NFR8 is a usability requirement, kept here because U2 has no separate file for it.
- None otherwise.
