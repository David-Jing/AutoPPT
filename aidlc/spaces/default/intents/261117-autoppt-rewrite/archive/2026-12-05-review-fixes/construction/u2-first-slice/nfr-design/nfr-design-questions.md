# NFR Design Questions: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). Inputs: U2's `performance-requirements.md`, `security-requirements.md` and `tech-stack-decisions.md` (NFR Requirements), `functional-spec.md` (Functional Design), `contract-summary.md` (C1 to C11), and `components.md` (the modules and ports).

The NFR Requirements say *what* U2 must meet. This stage designs *how*: the patterns and where they live in the code. For a `ui` Unit it writes `performance-design.md`, `security-design.md`, `logical-components.md` and `traceability.json`. There is no code here, only short sketches.

Please answer by editing this file: write the letter after each `[Answer]:`.

## Q1. What your documents already answer

Each line is the point, the answer, and where it comes from.

- **Time limits and where they live.** One `TimeLimits` value object in `core`, enforced by each adapter; production uses `TimeLimits.standard()` only. Source: NFR2.4, NFR2.10.
- **Retries.** A Google row write is retried up to 3 times with increasing waits on `RateLimited`, `ServerBusy` and `TimedOut`, with a wait hint capped at 60 s; the template copy is never retried. Source: contract C2, functional-spec R16.
- **Blocking calls off the Swing thread.** Port calls block and never run on the Swing thread; events move to the Swing thread in the view. Source: contract C1, C3.
- **Secrets.** One writer (`SecretStore`), owner-only folders and temporary files, a redactor inside the logging pipeline, exception messages not logged, third-party loggers at WARN. Source: NFR9.2 to NFR9.7.
- **Sign-in.** The app's own loopback server on `com.sun.net.httpserver`, PKCE S256, `state`, one answer, the Google library for the token exchange only. Source: NFR9.9 to NFR9.11.
- **Atomic files.** Temporary file then rename, and the cache marker written last. Source: NFR11.1 to NFR11.3, functional-spec R8.
- **Reply limit.** 10 MB, larger is `Malformed`. Source: NFR9.16.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Architect] How does background work run?

Context: start-up, the wizard's checks and download, and the Make slides run all block while they wait for the network, so they must run off the Swing thread (C1). Only one run at a time (FR3.9), and the start-up steps run in order. Java 21 has virtual threads, which make blocking calls cheap.

A. One small `BackgroundWork` service in `app`: each long task (start-up, a wizard check, the full download, a run) is a single task on a **virtual thread**, started from the view model and reporting back through a listener that the view moves to the Swing thread with `SwingUtilities.invokeLater`. Only one task of each kind runs at a time (a second Make slides is refused, as the button is off). `SwingWorker` is not used. (Recommended: blocking code stays simple and readable, nothing blocks the Swing thread, and it is easy to test with a fake that runs tasks on the calling thread.)
B. `SwingWorker` for every task. The usual Swing tool, but it ties the view models to Swing, so they cannot be tested without a window.
C. A fixed pool of platform threads (for example 4). Works, but adds a size to tune and nothing gains from it.
X. Other (please specify)

[Answer]: A

## Q3. [Architect] How are retries and the whole-call limit built?

Context: retries apply only to `writeRow` (up to 3, with increasing waits and the wait hint), the time limits cover the whole call, and the scaled-down limits are made only by test code (NFR2.10). Several adapters need the same behaviour.

A. One small `RetryPolicy` in `core`: attempts 3, waits of 1 s, 2 s and 4 s each with up to 20% random extra, using the `RateLimited` wait hint when it is longer, and stopping when the hint is over 60 s. The whole-call limit is a deadline from `TimeLimits` that each adapter checks and passes to the HTTP client as the request timeout. Waits use an injected `Sleeper`, so tests run without real waiting. No retry library is added. (Recommended: the rules are short and fully tested in `core` under the 80% floor, and nothing new is pulled in.)
B. A retry library (for example Resilience4j). Ready-made, but a new dependency for one rule, and its configuration would sit outside `core`'s tests.
C. Let each adapter write its own retry loop. No shared code, but three copies of one rule.
X. Other (please specify)

[Answer]: A

## Q4. [Architect] What is cached in memory, and for how long?

Context: passage text may be kept in memory for the session only, never on disk (FR5.11). The template read gives box sizes and fonts that do not change during a session unless the developer edits the template. The library cache is on disk and is read at start-up (NFR3.3 under 1 s for 500 hymns).

A. Three in-memory caches, each cleared when the app closes: ESV passages by reference for the session (at most 500 verses in all, the oldest dropped first, as the ESV limits ask); the template's `TemplateInfo` for 10 minutes (so a template the developer edits is read again on a later run); and the parsed configuration from the disk cache, replaced after each refresh. The hymns are read from the disk cache once at start-up and kept in memory. No other caching. (Recommended: each cache has a stated size or lifetime, and passage text never reaches the disk.)
B. No in-memory caching: fetch the passage and read the template on every run. Simplest, but every run repeats the same calls and counts against the ESV limits.
C. Cache the template for the whole session. Fewer reads, but a template edit is not seen until the app is restarted.
X. Other (please specify)

[Answer]: A

## Q5. [DevSecOps] Where do the security pieces live in the modules?

Context: the module rule is that `core` depends on no other module (ADR-001). `SecretStore`, the `Redactor`, the file permission code and the logging setup each touch files or the system, which are not network or Swing, so `core` may hold them. The loopback server and the Google token exchange belong in `google`.

A. In `core`: the `SecretStore` interface and its file implementation, the `Redactor`, the owner-only file helper (`PrivateFiles`: create folder, create temporary file, atomic rename, delete stale temporary files, with the POSIX and Windows parts behind one interface and `icacls` as the Windows fallback), and `TimeLimits` and `RetryPolicy`. In `google`: `GoogleAuth` with the loopback server, PKCE and `state`. In `app`: the Logback setup (the redacting converter, the one rolling file appender, the `jul-to-slf4j` bridge, the levels) and the launch options. (Recommended: every rule that can be tested without a network or window is in `core` and counts towards the 80% floor.)
B. Put all security code in `app`. One place, but it falls outside the coverage floor and `core` could not use the redactor.
X. Other (please specify)

[Answer]: A

## Q6. [Architect] How is the start-up budget kept and shown?

Context: NFR2.2 sets a per-step budget (about 8 s) and NFR2.3 says the app's own code adds no more than 1 s. The log writes each step's duration (NFR9.6).

A. `Startup` times each step with a monotonic clock and logs one line for each at INFO ("startup step=refresh ms=…") and a total at the end. A step that goes over its budget logs a WARN line but does nothing else (the time limit is the only failure). The configuration is read and parsed once and shared. The first window is built only after the keys and configuration are loaded, so no screen is built twice. (Recommended: the budget can be confirmed from any support log, and a slow step is easy to find.)
B. Time only the total. Simpler, but a slow step cannot be found from the log.
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
