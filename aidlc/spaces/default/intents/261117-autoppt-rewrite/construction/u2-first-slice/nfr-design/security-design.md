# Security Design: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). This file designs how U2 meets `security-requirements.md`: secrets at rest, logging, Google sign-in, network use and safe input. It stands alone: speed and reliability are in `performance-design.md`, and module placement is in `logical-components.md`.

Inputs: U2's `security-requirements.md`, `performance-requirements.md` and `tech-stack-decisions.md`, `functional-spec.md` (R2, R3, R10, R12, R23, R24), `contract-summary.md` (C1, C8, C11), `components.md` (ADR-001), and `nfr-design-questions.md` (Q1, Q5). Sketches are short and illustrative.

## S1. Owner-only files and folders (NFR9.1 to NFR9.3, NFR9.2a, NFR9.2b, NFR9.7)

One helper, `PrivateFiles` in `core`, owns every file and folder U2 writes in the app-data folder (Q5).

| Operation | macOS (POSIX) | Windows |
|---|---|---|
| Create a folder (`AutoPPT`, `library`, `logs`) | `Files.createDirectories` with the attribute `rwx------` | Create, then set an explicit owner-only ACL through `AclFileAttributeView` (one entry: the current user, full control, inherited by files and folders). If any other entry is left, use the `icacls` fallback below. If both fail, write a WARN line and continue |
| Narrow an existing folder | Set `rwx------` | The same ACL steps |
| Create a temporary file | `Files.createFile` with the attribute `rw-------`, named `.autoppt-tmp-<random>`, in the same folder as the target. If the attribute cannot be applied, the write fails and nothing is left | Create in the owner-only folder; the file takes the folder's owner-only access |
| Write a file | Write the temporary file, force it to disk (`FileChannel.force(true)`), then `Files.move` with `ATOMIC_MOVE` (which replaces the target; on Windows this is `MoveFileEx` with replace). If the file system refuses an atomic move, the write fails with a clear message rather than falling back to a copy | The same |
| Clean up | At start, **after the single-copy lock is taken** (so a second launch never deletes the first copy's live temporary file) and before anything reads the folder, delete every `.autoppt-tmp-*` file in the app-data folder and its sub-folders. The lock file itself is created owner-only like any other file | The same |

**The `icacls` fallback (Windows).** The user is named by their **SID**, never by `user.name`. The SID comes from the process identity: the SID column of `whoami /user /fo csv /nh`, run once at start with the same process rules as below. If that fails, the SID of the principal the ACL view resolves for the current user is used, and the owner of the newly created folder (`Files.getOwner`) only as a last resort. It is passed as `*<SID>`. The tool runs as a process with its arguments as a list, never through a shell, with a 10 s limit, in two steps:

1. `icacls <folder> /grant:r *<SID>:(OI)(CI)F` (grant first, while inheritance still applies);
2. `icacls <folder> /inheritance:r` (then remove inherited entries).

After the two steps the ACL is read again and checked against the same SID that was granted. If that SID has no entry, inheritance is restored (`icacls <folder> /inheritance:e`) so the app can still write its own folder, and then the WARN line is written. A Windows test makes the grant fail and checks that the folder is still writable and the WARN is written. `PlatformPermissions` reports whether the folders were limited (an `OwnerOnlyResult`: limited, or left with inherited access), so U4's support details can show it; the WARN stays (added 2026-12-05, review S-08). The rule for `secrets.json` on Windows is: **its only access entry is the current user's SID, inherited from the owner-only folder**, and the CI test asserts exactly that (NFR9.2).

The system-specific parts sit behind one interface (`PlatformPermissions`) with a POSIX and a Windows implementation, chosen at start from `FileSystems.getDefault().supportedFileAttributeViews()`. Tests on each CI runner check that only the current user has access to each folder and file.

`SecretStore` is the only writer of `secrets.json` (NFR9.3). It writes through `PrivateFiles`, and no other class opens the path for writing; a test checks that.

## S2. The setup file (NFR9.4, NFR9.8a, functional-spec R10)

| Step | Design |
|---|---|
| Read | Parsed with the safe settings of S6, from the file the user picked; the content is held in memory only |
| Check | `BibleSource.checkKey(candidate)` and `LibrarySyncPort.checkToken(candidate, repository)` with the candidate values; nothing is saved before both pass |
| Save | `SecretStore` writes all keys at once through `PrivateFiles` |
| Delete the setup file | `Files.delete` on the path the user picked: a permanent delete, never `Desktop.moveToTrash`. A failure shows a plain message and leaves the file |

## S3. Logging and the redactor (NFR9.5 to NFR9.7, NFR9.6a to NFR9.6c)

```
app code --SLF4J--> Logback root
JUL (java.util.logging) --jul-to-slf4j bridge--> Logback root
Logback root --> one RollingFileAppender (logs/autoppt.log, 5 x 1 MB)
                    layout = pattern with RedactingMessageConverter + SafeThrowableConverter
no ConsoleAppender
```

| Part | Design |
|---|---|
| Redactor | `Redactor` in `core` holds a thread-safe set of secret values plus fixed patterns (authorization header values, `key=`, `token=`, `code=`, `client_secret=` query or form values, bearer tokens). It replaces each match with `[removed]` |
| When secrets reach it | **On load and on save**: `SecretStore` registers every value it reads from `secrets.json` as the very first thing it does, before it returns any key, and every value it saves. `secrets.json` is loaded at the start of start-up step 1 (right after the single-copy lock), before any call that uses a key, so the refresh in "Checking for updates…" already runs with every saved secret registered. **Google access tokens**: `GoogleAuth` registers each access token as soon as it receives it from the token exchange and each time the client library refreshes it (through the credential's refresh listener), before the token is used in any call. **Setup-file candidates**: `SetupService` registers every value it reads from a setup file as soon as the file is parsed, before the checks run and before any parser error can be logged |
| One instance | A static `RedactorHolder` in `core` holds the single `Redactor`. `Main` sets it before anything logs, and the holder answers with a patterns-only `Redactor` until then, so the converters always find one. This is the one static holder in the app, used only because Logback creates converters by reflection |
| Configuration before the first logger | Logback is configured by `AutoPptLogConfigurator`, a `ch.qos.logback.classic.spi.Configurator` registered in `app/src/main/resources/META-INF/services/ch.qos.logback.classic.spi.Configurator`. Logback runs it when the first logger is created, so no logger ever falls back to Logback's default console configuration. There is no `logback.xml` (changed 2026-12-05, review S-06). `configure()` returns `ExecutionStatus.DO_NOT_INVOKE_NEXT_IF_ANY`: any other status lets Logback go on to its own configurators, the XML one and then `BasicConfigurator`, which logs to the console without redaction (changed 2026-12-05, verification of S-06) |
| Shared logic in `core` | The redaction and the safe exception text (`SafeThrowableFormatter`: error code, failure kind, class name of each exception in the cause chain and its suppressed exceptions, with their stack frames, and no exception message) live in `core`, under the 80% floor. The Logback converters in `app` are thin wrappers that call them, and `ErrorModel`'s support text uses the same `core` code |
| In the pipeline | A Logback `RedactingMessageConverter` calls the `Redactor` on every formatted message, and a `SafeThrowableConverter` calls `SafeThrowableFormatter` for every exception, so no caller can skip either. **`SafeThrowableConverter` extends `ThrowableHandlingConverter`**: without it, `PatternLayout` appends its default `%throwable`, which writes exception messages after the safe text. A test logs an exception whose message holds a secret and checks the file holds neither the secret nor the message (added 2026-12-05, review S-06) |
| Levels | The app's own packages (`autoppt.*`) at INFO, or DEBUG when the system property `autoppt.log.level=DEBUG` or the variable `AUTOPPT_LOG_LEVEL=DEBUG` is set. Every other logger is fixed at WARN in every mode |
| JUL | `SLF4JBridgeHandler.removeHandlersForRootLogger()` then `install()` at start, with Logback's `LevelChangePropagator`, so `java.util.logging` output is redacted and written to the same file |
| Nothing on the console | A default uncaught-exception handler (`Thread.setDefaultUncaughtExceptionHandler`, which also covers virtual threads and the Swing thread) logs through the safe formatter instead of printing to stderr; Logback's own status output is silenced (a no-op status listener); no console appender exists. A test throws on the Swing thread and on a virtual thread and checks the console stays empty |
| What is logged | Step names and timings, port call names, result kinds and durations, run start and end with row results, failures (as above). Never bodies, passage or hymn text, file contents or schedule names; adapters log only the call name, kind and duration. **Typed references and a validated canonical reference** (Changed 2026-12-05): the passage reference the user typed and a validated canonical reference may be logged; the passage text may not. They are the one exception to both rules. `LogRef` in `core` writes a typed reference as `ref="..."`: control characters and the line and paragraph separators removed, trimmed, passed through the `Redactor`, cut to 100 characters ending in `...`, and `"` and `\` escaped. `LogRef.canonical` writes the reference ESV returned as `canonical="..."`, cleaned the same way, only when it is at most 100 characters and the whole value matches an anchored pattern for an ESV canonical reference: one or more references joined by `; `, each an optional book number 1 to 3 and a space, a book name of letters (any script) and single spaces, a space and a chapter, optionally `:verse`, optionally a range with `-` or the en dash to a verse or `chapter:verse`, and any `, verse` items. Any other value, empty, passage text such as `Jesus wept.` and a whole book included, is written `canonical=invalid` (Changed 2026-12-05, RB-05: a check of allowed characters alone let passage text through). `MakeSlidesRun` puts `row="..."` (the row id through the same cleaning and quoting, Changed 2026-12-05) and `ref=` on every row line, and `kind=`, `code=` and `reason="<plain reason>"` on a Problem line; `EsvClient`'s call line holds `ref=` for the query and, on success, `canonical=` for the reference ESV returned; the key check, which has none, has no `canonical` field. The passage text is never logged |
| Files | Protected by the owner-only `logs` folder (S1); the files keep Logback's default mode |

A start-up test puts a known token only in `secrets.json`, makes the library fake fail with that token inside a message of no fixed shape, and checks the log holds `[removed]` and not the token. The tests of NFR9.6c run each failing case of the requirement (a 500 reply with a passage in its body, a 403 with an email, a bad setup file quoted by the parser, a sign-in failure) at INFO and DEBUG, and search the log and the support text.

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
| Token exchange | The Google OAuth client library exchanges the code with the PKCE verifier and later refreshes the access token. Its own local receiver is not used. A token-endpoint error `invalid_client`, `unauthorized_client` or `deleted_client` is `KeyRejected`, at the exchange and at a refresh; `invalid_grant` at a refresh is `SignInExpired` (changed 2026-12-05, S-01) |
| Granted scopes | The token response's `scope` is read after the exchange. If `presentations` or `drive` is missing, no token is saved and `signIn` returns `MISSING_ACCESS`. Any Drive or Slides 403 for insufficient scope maps to `SignInExpired` before the `AccessDenied` mapping (added 2026-12-05, review S-02). The `scope` value is split on spaces and each required full URL (`https://www.googleapis.com/auth/presentations`, `https://www.googleapis.com/auth/drive`) must be a member, compared case-sensitively, never as a substring. The 403 reason is matched exactly (`ACCESS_TOKEN_SCOPE_INSUFFICIENT` or `insufficientPermissions`); Drive's `insufficientFilePermissions` stays `AccessDenied` (changed 2026-12-05, verification of S-02) |
| Saving | The refresh token is given to `SecretStore` only on `SIGNED_IN` |
| Sign out | Local only: `SecretStore` removes the refresh token; no network call (contract C1, functional-spec W7) |
| Plain HTTP | The loopback redirect is the only `http://` address in the app, and it is served only on `127.0.0.1` |

## S5. Network use (NFR10.1 to NFR10.3, NFR9.16, NFR9.17)

| Part | Design |
|---|---|
| Hosts | Each adapter has its fixed base address (Google, the shared library service, the ESV service, the update check, the connectivity endpoint). No address comes from user input except the passage and file id, which are only parameters. Redirects are not followed automatically by any client. The one followed redirect is the library tarball's 302, followed by hand only to `codeload.github.com` and **without the `Authorization` header** (the link is temporary and carries its own access); a redirect to any other host is refused (added 2026-12-05, review S-05) |
| HTTPS | `java.net.http.HttpClient` with its default `SSLContext`; no custom trust manager or host-name check anywhere, which a code search checks |
| Keys | The ESV key goes in the `Authorization: Token` header, the library token in the `Authorization` header, and Google tokens in their client library's header; never in an address |
| Reply size | Every reply is read up to 10 MB, and a larger one fails the call as `Malformed`. For `java.net.http` (ESV, the library, the update check, the probe) a `BodyHandler` stops at the limit. For the Google API clients, the transport is the app's own `JdkHttpTransport` in `google`: a small `HttpTransport` subclass whose `LowLevelHttpRequest` sends through `java.net.http.HttpClient` with the same limiting `BodyHandler` and `sendAsync` deadline cancel. `NetHttpTransport` is `final` and its `buildRequest` is `protected`, so it cannot be wrapped (changed 2026-12-05, review S-03). Rules for `JdkHttpTransport` (changed 2026-12-05, verification of S-03): it sends `Content-Type` and `Content-Encoding` from the request's content type and encoding fields, which the client library sets through its own setters and not as headers; it decompresses a gzipped reply itself with the 10 MB limit counted after decompression, and reports no content encoding to the library; `supportsMethod` also allows `PATCH`; and it reads the whole body through the limiting `BodyHandler` (never `ofInputStream`), so the `sendAsync` future completes only after the body has arrived and cancelling it at the deadline stops a slow body. The library's full-download archive has its own 50 MB cap (N-3). An adapter test sends an 11 MB reply to each adapter, Google included |
| The PPT link | `SlideWriter.link` builds `https://docs.google.com/presentation/d/<id>/edit` from the Drive file id after checking the id holds only `A-Z a-z 0-9 - _`; a bad id is `Malformed`. The same built link is opened with `Desktop.browse` and put on the clipboard by Copy link |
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

## Sources

- [Q1] The security requirements already decided.
- [Q5] Where each piece lives: `core` for `SecretStore`, `Redactor`, `PrivateFiles`; `google` for `GoogleAuth`; `app` for the Logback setup and the launch options.
- [scope] Requirement ids from U2's `security-requirements.md`; contract ids from `contract-summary.md`.

## Assumptions & Open Questions

- [assumption] The YAML limits are set through Jackson's YAML factory on the SnakeYAML loader options; the exact names are set in Code Generation.
- [assumption] The authorization refusal page and the success page are plain HTML strings with no outside resources.
- None otherwise.
