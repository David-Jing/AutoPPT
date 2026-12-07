# Security Design: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). This file designs how U2 meets `security-requirements.md`: secrets at rest, logging, Google sign-in, network use and safe input. It stands alone: speed and reliability are in `performance-design.md`, and module placement is in `logical-components.md`.

Inputs: U2's `security-requirements.md`, `performance-requirements.md` and `tech-stack-decisions.md`, `functional-spec.md` (R2, R3, R10, R12, R23, R24), `contract-summary.md` (C1, C8, C11), `components.md` (ADR-001), and `nfr-design-questions.md` (Q1, Q5). Sketches are short and illustrative.

The principle (HLD D27, Changed 2026-12-06, simplification): all users are trusted (fewer than 10 operators, no hostile local users). The design keeps what prevents ordinary data loss, Google-account mistakes, token leakage into logs and writing outside the cache, and adds no defence against attacks by users.

## S1. Private files and folders (NFR9.1 to NFR9.3, NFR9.2a, NFR9.2b, NFR9.7)

(Changed 2026-12-06, simplification.) One helper, `PrivateFiles` in `core`, owns every file and folder U2 writes in the app-data folder (Q5).

| Operation | macOS (POSIX) | Windows |
|---|---|---|
| Create a folder (`AutoPPT`, `library`, `logs`) | `Files.createDirectories` with the attribute `rwx------` | `Files.createDirectories` under `%APPDATA%\AutoPPT`; the folder keeps the profile's inherited permissions |
| Narrow an existing folder | Set `rwx------` | Nothing |
| Create a temporary file | `Files.createFile` with the attribute `rw-------`, named `.autoppt-tmp-<random>`, in the same folder as the target. If the attribute cannot be applied, the write fails and nothing is left | `Files.createFile` with the same name rule; the file keeps the folder's inherited permissions |
| Write a file | Write the temporary file, force it to disk (`FileChannel.force(true)`), then `Files.move` with `ATOMIC_MOVE` (which replaces the target; on Windows this is `MoveFileEx` with replace). If the file system refuses an atomic move, the write fails with a clear message rather than falling back to a copy | The same |
| Path check | Every path `PrivateFiles` writes is resolved, normalised and checked to stay inside the app-data folder; any other path fails the write | The same |
| Clean up | At start, **after the single-copy lock is taken** (so a second launch never deletes the first copy's live temporary file) and before anything reads the folder, delete every `.autoppt-tmp-*` file in the app-data folder and its sub-folders. The lock file itself is created like any other file | The same |

`PlatformPermissions` is one final class: it applies the POSIX attributes when the default file system supports the `posix` attribute view (macOS), and creates folders and files normally otherwise (Windows) (Changed 2026-12-06, S10). `PrivateFiles` calls it and keeps no result of its own. Accepted risk (Changed 2026-12-06, simplification): on Windows, administrators and SYSTEM keep their normal access to `%APPDATA%\AutoPPT`. Removed (Changed 2026-12-06, simplification): Windows access-list rewriting, the `icacls` fallback and the account lookup for it, the limited-or-not result and its WARN line and support-detail line. A macOS test checks the `0700` folders and the `0600` files, the temporary file included.

`SecretStore` is the only writer of `secrets.json` (NFR9.3). It writes through `PrivateFiles`, and no other class opens the path for writing (Changed 2026-12-06, simplification: no source-scan test checks this).

## S2. The setup file (NFR9.4, NFR9.8a, functional-spec R10)

| Step | Design |
|---|---|
| Read | Parsed with the safe settings of S6, from the file the user picked; the content is held in memory only |
| Check | `BibleSource.checkKey(candidate)` and `LibrarySyncPort.checkToken(candidate, repository)` with the candidate values; nothing is saved before both pass |
| Save | `SecretStore` writes all keys at once through `PrivateFiles` |
| Delete the setup file | `Files.delete` on the path the user picked: a permanent delete, never `Desktop.moveToTrash`. A failure shows a plain message and leaves the file |

## S3. Logging and the redactor (NFR9.5 to NFR9.7, NFR9.6a to NFR9.6c)

(Changed 2026-12-06, simplification.)

```
app code --SLF4J--> Logback root
JUL (java.util.logging) --jul-to-slf4j bridge--> Logback root
Logback root --> one RollingFileAppender (logs/autoppt.log, 5 x 1 MB)
                    layout = pattern with RedactingMessageConverter, ending in %nopex
no ConsoleAppender
```

| Part | Design |
|---|---|
| Redactor | `Redactor` in `core` holds a thread-safe set of known secret values and replaces each one in a line with `[removed]`. There is no pattern-based redaction: a string that only looks like a secret and was never registered is not changed (Changed 2026-12-06, simplification and S9) |
| When secrets reach it | **On load and on save**: `SecretStore` registers every value it reads from `secrets.json` as the very first thing it does, before it returns any key, and every value it saves. `secrets.json` is loaded at the start of start-up, right after the single-copy lock, before any call that uses a key. **Google access tokens**: `GoogleAuth` registers each access token as soon as it receives it from the token exchange and each time the client library refreshes it (through the credential's refresh listener), before the token is used in any call. **Setup-file candidates**: `SetupService` registers every value it reads from a setup file as soon as the file is parsed, before the checks run |
| One instance | A static `RedactorHolder` in `core` holds the single `Redactor`. `Main` sets it before anything logs, and the holder answers with an empty `Redactor` until then, so the converter always finds one. This is the one static holder in the app, used only because Logback creates converters by reflection |
| Configuration before the first logger | Logback is configured by `AutoPptLogConfigurator`, a `ch.qos.logback.classic.spi.Configurator` registered in `app/src/main/resources/META-INF/services/ch.qos.logback.classic.spi.Configurator`. Logback runs it when the first logger is created, so no logger ever falls back to Logback's default console configuration. There is no `logback.xml`. `configure()` returns `ExecutionStatus.DO_NOT_INVOKE_NEXT_IF_ANY`, so Logback never goes on to `BasicConfigurator`, which logs to the console |
| In the pipeline | A Logback `RedactingMessageConverter` in the file appender's layout calls the `Redactor` on every formatted message, so no caller can skip it. An exception is written through `SafeThrowableConverter` (`%safeThrowable`), never Logback's default, so no exception message is written (Changed 2026-12-06, S9) |
| Exceptions | A failure is logged as a line with its failure code and kind (`code=… kind=…`), then the exception class name of each cause on its own line, then its stack frames; never an exception message. `SafeThrowableFormatter` and `SafeThrowableConverter` stay (Changed 2026-12-06, S9, the developer's decision) |
| Levels | The app's own packages (`autoppt.*`) at INFO, or DEBUG when the system property `autoppt.log.level=DEBUG` or the variable `AUTOPPT_LOG_LEVEL=DEBUG` is set. Every other logger is fixed at WARN in every mode |
| JUL | `SLF4JBridgeHandler.removeHandlersForRootLogger()` then `install()` at start, with Logback's `LevelChangePropagator`, so `java.util.logging` output goes through the same converter into the same file |
| Nothing on the console | A default uncaught-exception handler (`Thread.setDefaultUncaughtExceptionHandler`, which also covers virtual threads and the Swing thread) logs the failure as code, kind and class names instead of printing to stderr; Logback's own status output is silenced (a no-op status listener); no console appender exists |
| What is logged | Step names, port call names and result kinds, run start and end with row results, failures (as above). Never reply bodies, passage or hymn text, file contents or schedule names. **References** (Changed 2026-12-06, simplification): the reference the user typed is logged as `ref="..."` and the canonical reference ESV returned as `canonical="..."`, each quoted, on one line with line breaks removed so one value cannot start another log line, and cut to 100 characters. There is no reference grammar and no check of the canonical value, so ESV's canonical reference is always logged quoted (Changed 2026-12-06, S9). `MakeSlidesRun` puts `row="..."` (line breaks removed the same way) and `ref=` on every row line, and `kind=` and `code=` on a Problem line. The passage text is never logged |
| Support details | "Copy details for support" holds the version, the operating system, the Java version, the error code, the exception class and the affected row, passed through the `Redactor` |
| Files | Kept in the `logs` folder (S1); the files keep Logback's default mode |

One end-to-end test puts a known token only in `secrets.json`, makes the library fake fail with that token inside an exception message, and checks the log holds neither the token nor the message (Changed 2026-12-06, simplification: this one test replaces the matrix of failing cases).

## S4. Google sign-in (NFR9.9 to NFR9.13, NFR10.2)

```
GoogleAuth.signIn():
  verifier = 32 random bytes (SecureRandom), challenge = S256(verifier)
  state    = 32 random bytes (SecureRandom)
  server   = HttpServer.create(new InetSocketAddress(127.0.0.1, 0)) ; one path /callback
  open browser at Google's authorization address (client id, redirect http://127.0.0.1:<port>/callback,
       scopes presentations and drive, challenge, state)
  wait (at most 5 minutes) for one request whose state matches -> code
  stop server; exchange code + verifier for tokens with the Google client library
```

| Part | Design |
|---|---|
| Server | The JDK's `com.sun.net.httpserver.HttpServer`, bound to `127.0.0.1` port 0 (a random free port), with a single-thread executor, one handler for `/callback` and one for `/done`. A request whose `Host` header is not `127.0.0.1:<port>` is refused |
| Checking a request | `state` is compared in constant time (`MessageDigest.isEqual`). A request with a wrong or missing `state`, another path, or after the good one is answered with a plain refusal page and does not end the wait. A request with `error=access_denied` ends the wait as `CANCELLED` |
| Page | The good `/callback` request is answered with a redirect (303) to `/done`, so the address bar and history keep only `http://127.0.0.1:<port>/done`. `/done` shows "You can close this window and return to AutoPPT." with headers `Cache-Control: no-store`, `Referrer-Policy: no-referrer` and `Content-Security-Policy: default-src 'none'`; no query text is echoed. The code in the history before the redirect is single use and bound to the PKCE verifier |
| Stopping | The server is stopped after the `/done` page is sent (with a 1 s grace), when the 5-minute wait ends, when the user presses **Cancel** (`cancelSignIn`, which ends the wait as `CANCELLED`), and from a shutdown hook if the app quits during the wait. Google shows a bad client or a redirect mismatch as an error page in the browser and never redirects, so Cancel is the way out (changed 2026-12-05, review S-01) |
| Token exchange | The Google OAuth client library exchanges the code with the PKCE verifier and later refreshes the access token. Its own local receiver is not used. A token-endpoint error `invalid_client`, `unauthorized_client` or `deleted_client` (the Google client is disabled), at the exchange and at a refresh, (and any 401, whose body the standard transport does not pass on) are `KeyRejected`, which says "Ask the developer for a new setup file."; `invalid_grant` at a refresh is `SignInExpired`, which asks the user to sign in again (Changed 2026-12-06, S8 dropped) |
| Granted scopes | The token response's `scope` is read after the exchange. If `presentations` or `drive` is missing, no token is saved and `signIn` returns `MISSING_ACCESS`. The `scope` value is split on spaces and each required full URL (`https://www.googleapis.com/auth/presentations`, `https://www.googleapis.com/auth/drive`) must be a member, compared case-sensitively, never as a substring. A Drive or Slides 403 whose reason is exactly `ACCESS_TOKEN_SCOPE_INSUFFICIENT` or `insufficientPermissions` is `SignInExpired`; Drive's `insufficientFilePermissions` (the template is not shared) is `AccessDenied` (Changed 2026-12-06, S8 dropped) |
| Saving | The refresh token is given to `SecretStore` only on `SIGNED_IN` |
| Sign out | Local only: `SecretStore` removes the refresh token; no network call (contract C1, functional-spec W7) |
| Plain HTTP | The loopback redirect is the only `http://` address in the app, and it is served only on `127.0.0.1` |

## S5. Network use (NFR10.1 to NFR10.3, NFR9.16, NFR9.17)

| Part | Design |
|---|---|
| Hosts | Each adapter has its fixed production base address (Google, the shared library service, the ESV service, the update check, the connectivity endpoint). No address comes from user input except the passage and file id, which are only parameters |
| Redirects | No client follows a redirect by itself: `java.net.http.HttpClient` uses its default `Redirect.NEVER`, and the Google `HttpRequestInitializer` turns off following redirects on each request. The one followed redirect is the library archive's redirect, followed by hand only to `codeload.github.com` and **without the `Authorization` header** (the link is temporary and carries its own access); a redirect to any other host is refused (Changed 2026-12-06, simplification) |
| Transports | (Changed 2026-12-06, simplification.) The Google clients use the Google library's standard `NetHttpTransport`, wired with the existing `HttpRequestInitializer`, which sets the connect and read timeouts (`performance-design.md` D2). ESV, the library, the update check and the probe use plain synchronous `java.net.http.HttpClient.send` |
| HTTPS | Both transports use the Java runtime's default TLS settings and certificate checks; no custom trust manager or host-name check anywhere (Changed 2026-12-06, simplification: no code-search test) |
| Keys | The ESV key goes in the `Authorization: Token` header, the library token in the `Authorization` header, and Google tokens in their client library's header; never in an address |
| Reply size | Removed (Changed 2026-12-06, simplification): no reply size caps and no counting of decompressed bytes; replies are read with the transports' normal handling. NFR9.16 no longer applies |
| The PPT link | `SlideWriter.link` builds `https://docs.google.com/presentation/d/<id>/edit` from the Drive file id after checking the id holds only `A-Z a-z 0-9 - _`; a bad id from the copy is `Malformed` (Changed 2026-12-06, S8 dropped). The same built link is opened with `Desktop.browse` and put on the clipboard by Copy link |
| Passage | Sent as an encoded query parameter (`URLEncoder` with UTF-8) |

## S6. Safe parsing (NFR9.14, NFR9.15)

| Part | Design |
|---|---|
| JSON | One shared Jackson `ObjectMapper` with default typing off, no polymorphic types, `FAIL_ON_UNKNOWN_PROPERTIES` off (NFR12.3) |
| YAML | Jackson's YAML factory with the SnakeYAML loader options set to a code-point limit of 1 MB, a nesting depth of 50, and aliases limited to 50 |
| Size | A file over 1 MB is refused before parsing |
| Hymn files | Read as UTF-8, a byte-order mark and CRLF tolerated, and the front matter parsed as YAML with the same limits |

## S7. Crash dumps (NFR9.7a)

The packaged java-options (U7) and the Gradle `run` task (U2) carry `-XX:-HeapDumpOnOutOfMemoryError` and `-XX:-CreateCoredumpOnCrash`. The JVM fatal-error file stays at its default location, as an accepted risk (`security-requirements.md`, Assumptions).

## S8. Wording (NFR18.1)

All UI text is in `ResourceBundle` files. A build test searches them for "GitHub", "repo", "commit", "API", "token" and "deck" (whole words, any case) and fails if any is found.

## S9. Archive extraction (NFR10.1, FR1.4)

(Changed 2026-12-06, per-file refresh kept.) `ArchiveExtractor` in `library` unpacks the library archive of the full download into the staging folder `library/.staging/` (`performance-design.md` D5). The refresh of changed files fetches single files by blob SHA and does not use it.

| Part | Design |
|---|---|
| Reader | Apache Commons Compress `TarArchiveInputStream` over the JDK `GZIPInputStream`; the dependency is pinned in the version catalogue. No hand-written archive reader |
| Top-level folder | The archive's single top-level folder is stripped from every entry name; a second top-level folder fails the archive as `Malformed` (Changed 2026-12-06, S8 dropped) |
| Entries kept | Only regular files whose remaining path starts with `config/` or `hymns/`. Every other entry (links, folders, other files) is skipped |
| Destination | Each destination is resolved against the staging folder and normalised, and must stay inside it; an entry that would land outside fails the extraction, so the full download keeps the old cache (Changed 2026-12-06, per-file refresh kept) |
| Tests | One test checks that extraction stays inside its folder and skips non-regular entries |

## Sources

- [Q1] The security requirements already decided.
- [Q5] Where each piece lives: `core` for `SecretStore`, `Redactor`, `PrivateFiles`; `google` for `GoogleAuth`; `app` for the Logback setup and the launch options.
- [scope] Requirement ids from U2's `security-requirements.md`; contract ids from `contract-summary.md`; the simplification decisions of 2026-12-06 (HLD D27).

## Assumptions & Open Questions

- [assumption] The YAML limits are set through Jackson's YAML factory on the SnakeYAML loader options; the exact names are set in Code Generation.
- [assumption] The authorization refusal page and the success page are plain HTML strings with no outside resources.
- [assumption] All operators are trusted, and the standard Windows profile permissions on `%APPDATA%` are enough (Changed 2026-12-06, simplification).
- None otherwise.
