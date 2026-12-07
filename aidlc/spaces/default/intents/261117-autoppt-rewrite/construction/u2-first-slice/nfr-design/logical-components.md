# Logical Components: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). This file lists where each NFR design part lives, which failure stays inside which part, and what the parts share. It stands alone: the parts are designed in `performance-design.md` (D1 to D8) and `security-design.md` (S1 to S9; S9 added 2026-12-06, simplification). U2 is one desktop program with no server and no cloud resources, so there is no infrastructure to place; the boundaries here are the five Gradle modules and the app-data folder.

Inputs: `components.md` (the modules, the ports and ADR-001), U2's `functional-spec.md`, `performance-design.md`, `security-design.md`, and `nfr-design-questions.md` (Q5).

## Parts by module

The module direction holds: `core` depends on no other module; `google`, `esv` and `library` depend only on `core`; `app` depends on all (ADR-001).

| Module | NFR parts | Uses |
|---|---|---|
| `core` | `RetryOnce`, one retry for `clearNotes` and `writeRow` (D3); `AppDataLocation`, the one small class that knows the app-data folder of each system (NFR4.1); `PrivateFiles` with POSIX attributes on macOS, atomic writes, stale-file cleanup and the inside-app-data path check (S1, D7); `SecretStore` and its file implementation (S1); `Redactor` (the set of known secrets) and `RedactorHolder` (S3); `Startup` as one linear flow (D6); the passage, template and configuration caches (D4); the `schemaVersion` reader for shared and setup files only (D7); `PortFailure` with its 14 kinds (contract C2) (Changed 2026-12-06, S8 dropped) | The file system only |
| `google` | `GoogleAuth` with the loopback server, PKCE and `state` (S4); the standard `NetHttpTransport` wired through the existing `HttpRequestInitializer`, which sets the connect and read timeouts and turns off automatic redirects (S5, D2); `SlideWriter` with the link builder (S5); `TemplateReader`; `HttpsConnectivityProbe` (Changed 2026-12-06, simplification) | `core`, the Google client libraries, the JDK HTTP server |
| `esv` | `EsvClient` with the key header, its timeouts and the passage encoding (S5, D2) (Changed 2026-12-06, simplification) | `core`, `java.net.http` |
| `library` | `LibrarySync` with the staged refresh of changed files (`refresh()`, at most 20 by blob SHA, `fullDownloadNeeded` above that), the one-request tarball full download (`firstDownload`) with its redirect rule, the swap with the marker and its per-file SHA index, and per-file parsing (D5, D7); `ArchiveExtractor` on Apache Commons Compress for the full download (S9) (Changed 2026-12-06, per-file refresh kept) | `core`, `java.net.http`, Apache Commons Compress |
| `app` | `BackgroundWork` on virtual threads with Swing-thread delivery and the connection monitor task, with no per-kind task registry (D1); the Logback setup through a `Configurator` service file with the known-secret converter and a pattern that writes no exception text, the JUL bridge, the uncaught-exception handler and the levels (S3); `SingleInstanceGuard` (D7); the screens' focus and default buttons (D8); the Gradle `run` task's launch options (S7) (Changed 2026-12-06, simplification) | every module |

`Startup` itself is in `core` (components.md); it logs through SLF4J. Only the window it opens is built in `app`.

`Sleeper` and `MonotonicClock` stay in `core`: `RetryOnce`, the connection monitor, the start-up screen and the template cache use them (S7; Changed 2026-12-06, simplification).

Removed (Changed 2026-12-06, simplification): the time-limit value object and its scaled test factory, the whole-call deadline, the write pacer, the three-retry policy with jitter, the random source of the retry wait, the Windows access-list classes and their result type, the safe exception formatter and its converter, the custom Google transport classes, the limiting body handler and its reply-too-large exception, the hand-written archive reader, start-up step timing, the per-kind task type, and the source-guard tests (no module owns them now). The cache marker, the staging folder and the per-file SHA index stay in `library` (Changed 2026-12-06, per-file refresh kept).

## Failure domains

Each row is a part whose failure is kept inside it, and what the rest of the app sees.

| Part | What can fail | What the rest sees | Blast radius |
|---|---|---|---|
| A port adapter (`google`, `esv`, `library`) | The service, the network, a timeout | One `PortFailure` of the 14 kinds of contract C2 with a stable code, never an exception of the service's own library (Changed 2026-12-06, S8 dropped) | The one call; the operation that failed chooses the message from the kind (functional-spec error table) |
| `RetryOnce` | The retry fails too | The second failure (Changed 2026-12-06, simplification) | One row (the row is Problem), or the run for `clearNotes` |
| `BackgroundWork` task | An unhandled exception | `Unexpected` with an error code, logged as code, kind and class names (Changed 2026-12-06, S8 dropped) | That task only; the window stays usable |
| `PrivateFiles` write | Disk full, permission refused, a path outside the app-data folder | A clear message; the old file is untouched | That file |
| `PlatformPermissions` on Windows | Removed (Changed 2026-12-06, simplification): Windows folders keep the profile's inherited permissions, so nothing here can fail. `PlatformPermissions` is now one final class with no Windows variant and no result type (Changed 2026-12-06, S10) | — | — |
| Logging pipeline | The log file cannot be written | Logback's own fallback drops the lines; the app continues | Logging only |
| The loopback server | Port in use, wrong `state`, the user leaves, or Google never redirects (a bad client) | A refusal page, or `CANCELLED` when the user presses Cancel or after 5 minutes (S-01, 2026-12-05) | The sign-in step only |
| `LibrarySync` refresh | The listing or a changed file fails, or the refresh is interrupted | The old set and the old marker stay; the staged files help the next refresh catch up. Start-up opens with the cache and "Couldn't check for hymn updates" ("Ask the developer for a new setup file" for rejected credentials). More than 20 changed files return `fullDownloadNeeded` with nothing fetched (Changed 2026-12-06, per-file refresh kept) | That start's update only |
| `LibrarySync` full download | The archive request, the redirect, or the extraction (including an entry that would land outside the staging folder) fails, or the download is interrupted | Nothing is swapped in. With a cache (after `fullDownloadNeeded`): the app opens with it and "Couldn't check for hymn updates". With no complete cache: the "library not available" screen with Try again, or the update-required screen for a blocking too-new configuration. An interrupted swap leaves `complete.json.swapping`, so the next start runs the full download (Changed 2026-12-06, per-file refresh kept) | That start's update only |
| `LibrarySync` file parsing | One bad or too-new file | The file is skipped and reported (`skipped`, `tooNew`); it never replaces a readable cached copy. A blocking `app.yaml` or `slide-types.yaml` with no readable copy blocks the configuration (Changed 2026-12-06, per-file refresh kept) | That file; the rest load |

## Shared resources

| Resource | Shared by | Rule |
|---|---|---|
| The app-data folder `AutoPPT` (`secrets.json`, `settings.json`, `library/`, `logs/`, the lock file) | Every part that writes a file | Owner-only on macOS; the profile's permissions on Windows (S1); one writer for each file (`SecretStore`, `UserSettings`, `LibrarySync`, the logger, `SingleInstanceGuard`) (Changed 2026-12-06, simplification) |
| The timeout constants | Each adapter | Removed as a shared resource (Changed 2026-12-06, simplification): each adapter holds its own plain constants (D2) |
| The `Redactor`'s set of secrets | `SecretStore`, `GoogleAuth` and `SetupService` (add), the log converter and the support text (read) | Thread-safe set; filled before any secret is used |
| The Swing thread | Every view | Only views touch it; tasks report through `invokeLater` (D1) |
| The shared Jackson mapper | Every reader | Configured once with the safe settings (S6) |

## Sources

- [Q5] The placement of each security part.
- [scope] Modules and the module direction from `components.md` (ADR-001); parts from `performance-design.md` and `security-design.md`; the simplification decisions of 2026-12-06 (HLD D27).

## Assumptions & Open Questions

- [assumption] `Startup` stays in `core` as `components.md` places it, and only the window it opens is built in `app`.
- [assumption] `RedactorHolder` is the one static holder in the app, because Logback builds converters by reflection; everything else uses constructor injection (C-T1).
- None otherwise.
