# Logical Components: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). This file lists where each NFR design part lives, which failure stays inside which part, and what the parts share. It stands alone: the parts are designed in `performance-design.md` (D1 to D8) and `security-design.md` (S1 to S8). U2 is one desktop program with no server and no cloud resources, so there is no infrastructure to place; the boundaries here are the five Gradle modules and the app-data folder.

Inputs: `components.md` (the modules, the ports and ADR-001), U2's `functional-spec.md`, `performance-design.md`, `security-design.md`, and `nfr-design-questions.md` (Q5).

## Parts by module

The module direction holds: `core` depends on no other module; `google`, `esv` and `library` depend only on `core`; `app` depends on all (ADR-001).

| Module | NFR parts | Uses |
|---|---|---|
| `core` | `TimeLimits`, `RetryPolicy`, `WritePacer` (A-08, 2026-12-05) and `Sleeper` (D2, D3); `AppDataLocation`, the one small class that knows the app-data folder of each system (NFR4.1); `PrivateFiles` and `PlatformPermissions` (S1, D7); `SecretStore` and its file implementation (S1); `Redactor`, `RedactorHolder` and `SafeThrowableFormatter` (S3); `Startup` with its step timing (D6); the passage, template and configuration caches (D4); the `schemaVersion` readers (D7); the failure kinds (contract C2) | The file system only |
| `google` | `GoogleAuth` with the loopback server, PKCE and `state` (S4); `JdkHttpTransport`, the Google clients' transport on `java.net.http`, for the reply cap and the deadline (S5, D2; replaces the unbuildable `LimitedHttpTransport`, 2026-12-05, S-03); `SlideWriter` with the link builder (S5); `TemplateReader`; `HttpsConnectivityProbe` | `core`, the Google client libraries, the JDK HTTP server |
| `esv` | `EsvClient` with the key header, the reply limit and the passage encoding (S5) | `core`, `java.net.http` |
| `library` | `LibrarySync` with the staged refresh, the one-request tarball download with its redirect rule, the marker with its per-file SHA index, and per-file parsing (D5, D7; changed 2026-12-05, S-04, S-05) | `core`, `java.net.http` |
| `app` | `BackgroundWork` with the connection monitor task (D1); the Logback setup through a `Configurator` service file (S-06, 2026-12-05) with the thin redacting converter and the safe-throwable converter (a `ThrowableHandlingConverter`), the JUL bridge, the uncaught-exception handler and the levels (S3); `SingleInstanceGuard` (D7); the screens' focus and default buttons (D8); the Gradle `run` task's launch options (S7) | every module |

`Startup` itself is in `core` (components.md), and so is its step timing (D6); it logs through SLF4J. Only the window it opens is built in `app`.

## Failure domains

Each row is a part whose failure is kept inside it, and what the rest of the app sees.

| Part | What can fail | What the rest sees | Blast radius |
|---|---|---|---|
| A port adapter (`google`, `esv`, `library`) | The service, the network, a reply over 10 MB (50 MB for the library archive; changed 2026-12-05, N-3), a time limit | One `PortFailure` kind (contract C2), never an exception of the service's own library | The one call; the caller decides from the kind (functional-spec error table) |
| `RetryPolicy` | All retries fail | The last failure kind | One row (the row is Problem) |
| `BackgroundWork` task | An unhandled exception | `Unexpected` with an error code, logged | That task only; the window stays usable |
| `PrivateFiles` write | Disk full, permission refused | A clear message; the old file is untouched | That file |
| `PlatformPermissions` on Windows | Both ACL and `icacls` fail | A WARN line; inheritance restored if the user would lose access; the app continues; the result (limited or not) is kept for the support details (S-08, 2026-12-05) | The folders keep their parent's access (accepted) |
| Logging pipeline | The log file cannot be written | Logback's own fallback drops the lines; the app continues | Logging only |
| The loopback server | Port in use, wrong `state`, the user leaves, or Google never redirects (a bad client) | A refusal page, or `CANCELLED` when the user presses Cancel or after 5 minutes (S-01, 2026-12-05) | The sign-in step only |
| `LibrarySync` refresh | One bad file | The file is skipped and reported | That file; the rest load |

## Shared resources

| Resource | Shared by | Rule |
|---|---|---|
| The app-data folder `AutoPPT` (`secrets.json`, `settings.json`, `library/`, `logs/`, the lock file) | Every part that writes a file | Owner-only (S1); one writer for each file (`SecretStore`, `UserSettings`, `LibrarySync`, the logger, `SingleInstanceGuard`) |
| `TimeLimits.standard()` | Every adapter | One instance bound by Guice |
| The `Redactor`'s set of secrets | `SecretStore` (adds), the log converter and the support text (read) | Thread-safe set; filled before any secret is used |
| The Swing thread | Every view | Only views touch it; tasks report through `invokeLater` (D1) |
| The shared Jackson mapper | Every reader | Configured once with the safe settings (S6) |

## Sources

- [Q5] The placement of each security part.
- [scope] Modules and the module direction from `components.md` (ADR-001); parts from `performance-design.md` and `security-design.md`.

## Assumptions & Open Questions

- [assumption] `Startup` stays in `core` as `components.md` places it, and only the window it opens is built in `app`.
- [assumption] `RedactorHolder` is the one static holder in the app, because Logback builds converters by reflection; everything else uses constructor injection (C-T1).
- None otherwise.
