# Security Requirements: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). This file sets how U2 protects the keys in the setup file, the Google sign-in, the files it writes, and the data it sends. It stands alone: speed and reliability targets are in `performance-requirements.md`, and the tools are in `tech-stack-decisions.md`.

Inputs: `functional-spec.md` (rules R2, R3, R10, R12, R24), `requirements.md` (NFR9, NFR10, FR2.5, FR15.1, FR15.4, FR15.7), `contract-summary.md` (C1, C8, C11), `high-level-design.md` section 10, and `nfr-requirements-questions.md` (Q1, Q4, Q5).

Each requirement carries its inception id with a sub-number.

## What there is to protect

| Asset | Where it lives | Who could misuse it |
|---|---|---|
| The ESV key, the shared-library token, the Google client ID and secret (from the setup file) | `secrets.json` | Anyone who can read the user's files, or a log or support text that leaks them |
| The Google refresh token | `secrets.json` | The same; it gives access to the user's Drive and Slides |
| The setup file itself | Wherever the user put it | The same; the app offers to delete it (FR2.5) |
| The user's Drive | Google | A forged sign-in answer, or a stolen token |

The deployment shape is a single-user local program for fewer than 10 operators, each on their own computer (`requirements.md`). Accepted risks from earlier stages stand: the keys are stored unencrypted in a user-only file (design D25), the ESV key is shared (D7), and a leaked setup file stays usable until the developer revokes its keys (RAID R-7).

## Secrets at rest (NFR9)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR9.1 | Keys and the Google refresh token are stored only in `secrets.json` in the app-data folder, with no system keychain. | A search of the app-data folder and the build for other stores |
| NFR9.2 | `secrets.json` is readable only by the user: mode 0600 on macOS, and on Windows the only access entry on it is the current user's SID, inherited from the owner-only app-data folder (NFR9.2a; restated 2026-12-05, review S-08: the folder, not the file, has its inherited entries removed). When the folder could not be limited (the R-09 WARN path), `PlatformPermissions` returns that result so the support details can show it (U4). **The temporary file is created with these permissions already in place, before any byte is written**: on macOS it is created with owner-only POSIX attributes (`rw-------`) in the same create call, and if they cannot be applied the write fails with a clear message and no file is left; on Windows it is created inside the owner-only app-data folder (NFR9.2a) and takes that folder's owner-only access. | On macOS a test observes the mode of the temporary file immediately after it is created and before any write, and again after the rename. On the Windows CI runner a test checks that the file's access list has exactly one entry, the current user's SID, and that it is inherited from the folder |
| NFR9.2a | The app-data folder `AutoPPT` is created owner-only, and so are its `library` and `logs` folders. On macOS each is created `rwx------`. On Windows, after each folder is created, the app sets an explicit owner-only ACL through `AclFileAttributeView` (one entry: the current user, full control); if that leaves any other entry, it falls back to the system `icacls` tool (`icacls <folder> /inheritance:r /grant:r <user>:(OI)(CI)F`). If both fail, the app writes a warning to the log and continues (developer's decision at review R-09). A folder that already exists with wider permissions is narrowed the same way at start. | On each system a test creates the folder and checks that only the current user has access; a test starts with a wider folder; a Windows test with the ACL call failing checks the `icacls` fallback and, when that fails too, the warning |
| NFR9.2b | The temporary file is in the same folder as the file it replaces, so the rename is atomic. Temporary files left by a crash between the write and the rename (names starting with `.autoppt-tmp-`) are deleted at the next start, before anything else reads the folder. | A test kills the write before the rename, starts again, and finds no leftover |
| NFR9.3 | `SecretStore` is the only writer of `secrets.json` (contract C8). No other code opens it for writing. | A code check and a test that no other class writes the path |
| NFR9.4 | A setup-file check uses the candidate values and saves nothing until both checks pass (functional-spec R10). A refused file leaves the old keys in use. | A test with a bad replacement file |
| NFR9.5 | Every secret `SecretStore` holds is given to the `Redactor` before it is used, and the redactor removes the authorization header values, the client secret, the refresh and access tokens, the `key`, `token`, `code` and `client_secret` values, and every value read from the setup file (FR15.4). **Redaction runs inside the logging pipeline** (a Logback converter in the one file appender's layout) and in the builder of the support text, so a caller cannot skip it. | A unit test with known secrets finds none in the log or the support text, including a log call that passes a secret directly |
| NFR9.6 | **Logging** (Q5). INFO by default: start-up steps with their timing, each port call's name, result kind and duration, the run's start and end with each row's result, and every failure with its error code, exception class name and stack frames. Never logged: request or reply bodies, passage or hymn text, file contents, and names from the schedule. DEBUG is switched on only by a JVM system property (`autoppt.log.level=DEBUG`) or an environment variable (`AUTOPPT_LOG_LEVEL=DEBUG`) for the developer, never by a control in the UI, and it still goes through the redactor and still omits bodies and text. | See NFR9.6c |
| NFR9.6a | **Exception messages are not logged.** A failure is written as its error code, its failure kind and the exception class names of the cause chain, with their stack frames. The message text of an exception (which can hold a reply body or quoted input, for example a Google response exception or a Jackson parse error) is dropped by the logging pipeline before it reaches the file. The support text follows the same rule. | A test logs an exception whose message holds a passage and a secret, and finds neither in the file |
| NFR9.6b | **Scope of DEBUG and third-party loggers.** `autoppt.log.level` applies only to the app's own packages. Every third-party logger (the Google clients, the HTTP clients, Jetty if present, Jackson, Guice) stays at WARN in every mode. `java.util.logging` is bridged into SLF4J (`jul-to-slf4j` with the level propagator), so it goes through the same redacted file appender. Nothing writes to the console. | A test turns DEBUG on and checks the level of each third-party logger; a test logs through `java.util.logging` and finds the line, redacted, in the file and nothing on the console |
| NFR9.6c | **Checks on failing calls.** The logging tests run, at INFO and at DEBUG: a full one-row run that succeeds; a WireMock 500 reply whose body holds a passage; a Google 403 reply whose body holds an account email; a bad setup file whose content is quoted by the parser; and a sign-in failure. Each search of the log and the support text finds no secret, no passage or hymn text, no body and no schedule name. | The tests themselves |
| NFR9.7 | The log is a rolling local file in `logs/`, up to 5 files of 1 MB, each name starting with `autoppt`, and it is never sent anywhere (FR15.1). The log files are protected by the owner-only `logs` folder (NFR9.2a), which no other user can enter; the files themselves keep Logback's default mode. | Inspect the folder after many runs: a test checks that only the current user has access to the `logs` folder |
| NFR9.7a | **Crash dumps.** The app's launch options turn heap dumps and core dumps off (`-XX:-HeapDumpOnOutOfMemoryError` and `-XX:-CreateCoredumpOnCrash`). They are set in the packaged java-options (U7) and in the Gradle `run` task (U2). The JVM fatal-error file (`hs_err_pid<n>.log`) is left at the JVM default location; this is an accepted risk (see Assumptions). | A check of the launch options in the build; a test reads the options of the running JVM |
| NFR9.8 | Passage text is kept in memory for the session only and never written to disk (FR5.11). | A search of the app-data folder after a run |
| NFR9.8a | **Deleting the setup file** (FR2.5) is a permanent delete of the file the user picked, not a move to the Trash or the Recycle Bin. If the delete fails, the app says so in plain words and the file stays. | A test deletes a setup file and checks the Trash; a test with a read-only file |

## Google sign-in (Q4)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR9.9 | Sign-in uses the OAuth flow for installed apps with **PKCE** (method S256, a new 32-byte random verifier for each sign-in) and a new random `state` value (32 bytes) for every sign-in. | A test of the authorization address the flow builds |
| NFR9.10 | **The loopback server is the app's own**, a small server on the JDK's built-in HTTP server in the `google` module (`GoogleAuth`). It binds only to `127.0.0.1` on a random free port, serves one path, accepts exactly one request whose `state` matches, then stops at once. A request with a wrong or missing `state`, any other path, or a second request is refused with a plain page and does not end the wait. The Google client library is used only to exchange the code for tokens and to refresh them, with the PKCE verifier, and its own local receiver is not used. | Tests send a wrong `state`, a missing `state`, another path and a second request, and check each is refused; a test checks the server's address is `127.0.0.1` |
| NFR9.11 | The page shown in the browser after sign-in says only "You can close this window and return to AutoPPT." It carries no code, token, query text or account detail, and is sent with `Cache-Control: no-store`, `Referrer-Policy: no-referrer` and `Content-Security-Policy: default-src 'none'`, with no outside resources. | A test reads the page and its headers |
| NFR9.12 | The scopes asked for are `presentations` and `drive`, and nothing more (design section 10). If spike S3 fails, the fallback `drive.file` with the Google Picker replaces `drive` (heavier than it looks: the Picker is a web widget the app would serve on the loopback). **The scopes granted are checked** from the token response's `scope`: if either is missing, nothing is saved and the result is `MISSING_ACCESS`. A Google 403 for insufficient scope is `SignInExpired`, not `AccessDenied` (added 2026-12-05, review S-02). | A test of the scope list; a GoogleAuth test with a token reply missing `drive`; an adapter test with a 403 `ACCESS_TOKEN_SCOPE_INSUFFICIENT` |
| NFR9.12a | **A way out of the sign-in wait.** While `signIn` waits, a Cancel button ends the wait at once as `CANCELLED` and stops the loopback server. At the token endpoint, `invalid_client`, `unauthorized_client` and `deleted_client` are `KeyRejected`, at sign-in and at refresh (added 2026-12-05, review S-01). | A GoogleAuth test with a fake authorization server that never redirects (Cancel ends it); adapter tests for each token-endpoint error |
| NFR9.13 | The refresh token is saved through `SecretStore` only after `SIGNED_IN`. Sign out is local, as contract C1 and functional-spec W7 say: it removes the token from `secrets.json` at once and makes no network call. The token is not revoked at Google (FR14.2; developer's decision at review R-08). | A test of sign-out with the network blocked: the token is gone from the file and no request is made |

## Network use (NFR10)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR10.1 | U2 sends data only to Google (sign-in, Slides, Drive and the connectivity probe), the shared library's file service (`api.github.com`) and its archive download host (`codeload.github.com`, reached only by following the tarball redirect, and never sent the `Authorization` header; added 2026-12-05, review S-05), the ESV service, and the update check (a fake in U2). No other host is called, the log is never sent, and there is no remote logging or analytics (functional-spec R24). | A network capture of a full start-up and one-row run |
| NFR10.2 | Every call to another host uses HTTPS, with the Java runtime's default certificate checks; no check is turned off for any host. **The one plain-HTTP exception** is the sign-in loopback redirect, which is served only on `127.0.0.1` by the app's own server (NFR9.10) and never leaves the computer. | A code check that no trust manager or host-name check is replaced, and that the only `http://` address is the loopback |
| NFR10.3 | The shared-library token and the ESV key are sent only to their own service, in the request header those services expect (contract C11), and never in a URL. | A test of the requests each adapter builds |

## Input from outside

| Id | Requirement | How it is checked |
|---|---|---|
| NFR9.14 | The setup file, the configuration files and hymn files are parsed with safe settings: Jackson with no polymorphic typing and no external entities, YAML with a safe loader and limits on size and nesting. A file over 1 MB is refused. | Tests with a deeply nested file, a very large file and a file that asks for a Java type |
| NFR9.15 | A passage field is sent to the ESV service as a query parameter, encoded, and never put into a file path or a command. | A test with a passage that holds `&`, `;` and quotes |
| NFR9.16 | **Reply size limit.** Every reply from Google, the ESV service, the shared library and the update check is read up to 10 MB, counted after decompression for Google replies. The one exception is the shared library's full-download archive, which has its own 50 MB cap because it holds the whole repository (changed 2026-12-05, verification N-3 and S-03 notes). A larger reply is stopped at the limit and ends as `Malformed` (contract C2). | WireMock tests with an 11 MB reply for each adapter, a gzipped Google reply that is small compressed and over 10 MB uncompressed, and a 51 MB archive |
| NFR9.17 | **The PPT link** is built by the app only from the Drive file id the copy returned, as `https://docs.google.com/presentation/d/<id>/edit`, after checking the id holds only letters, digits, `-` and `_`. A link from any reply is never opened or copied as is. The same link is opened in the browser and put on the clipboard by Copy link. | A test with an id holding `/`, `?` or `:` refuses it; a test checks the built link |

## Wording (FR15.7, NFR18)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR18.1 | No UI string says "GitHub", "repo", "commit", "API", "token" or "deck". Error messages name the setup file, the shared library, the scripture text and Google, in plain words. | A text search of the resource files |

## Sources

- [Q1] Secrets at rest, network use and Google sign-in from NFR9, NFR10 and design section 10.
- [Q4] PKCE, a random `state`, the loopback on `127.0.0.1` and one answer only.
- [Q5] INFO by default, what is never logged, and DEBUG by a system property or environment variable only.
- [review R-01 to R-03, R-06 of iteration 1] The owner-only folder and temporary files, the app's own loopback server, redaction inside the logging pipeline, and the extra threats, as the developer decided.
- [scope] Rules from `functional-spec.md` and contracts C1, C8 and C11.

## Assumptions & Open Questions

- [assumption] The names of the DEBUG switches (`autoppt.log.level` and `AUTOPPT_LOG_LEVEL`) are working names, set in Code Generation.
- [assumption] The 1 MB limit on an input file is a working value; the largest real file (`slide-types.yaml`) is a few kilobytes.
- [decided] On Windows the folders are made owner-only with `AclFileAttributeView` after creation, with `icacls` as the fallback; if both fail the app logs a warning and continues (review R-09). The consequence, accepted by the developer: on such a computer `secrets.json` keeps the access of its parent folder, which on a normal Windows profile is the user, SYSTEM and Administrators. The user is not told on screen; the result is kept so U4's support details can show it (added 2026-12-05, review S-08).
- [decided] The shared-library token can rewrite `AutoPPTData`'s history; this is an accepted risk (users are trusted, no backup mirror, no GitHub Pro; the developer backs the repository up locally now and then). The developer's decision, 2026-12-05, review A-04.
- [accepted risk] The JVM fatal-error file (`hs_err`) is left at the JVM default location (review R-11), usually the working directory. It is written only when the JVM itself crashes, and it holds no saved secrets, though it may hold parts of memory such as the launch options and environment.
- [decided] Sign out does not revoke the token at Google (review R-08). A signed-out token stays valid at Google until it is unused for 6 months or the user removes the app's access in their Google account.
- [assumption] The JDK's built-in HTTP server (`com.sun.net.httpserver`) is used for the loopback. It is part of the JDK 21 runtime and adds no dependency.
- [assumption] The 10 MB reply limit is a working value; the largest expected reply (the template read) is well under 1 MB.
- None otherwise.
