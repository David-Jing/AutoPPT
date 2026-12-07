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

The deployment shape is a single-user local program for fewer than 10 trusted operators, each on their own computer, with no hostile local users (`requirements.md`; HLD D27). Accepted risks from earlier stages stand: the keys are stored unencrypted in a file in the user's app-data folder (design D25), the ESV key is shared (D7), and a leaked setup file stays usable until the developer revokes its keys (RAID R-7). On Windows the app-data files keep the profile's inherited permissions (NFR9.2) (Changed 2026-12-06, simplification).

## Secrets at rest (NFR9)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR9.1 | Keys and the Google refresh token are stored only in `secrets.json` in the app-data folder, with no system keychain. | A search of the app-data folder and the build for other stores |
| NFR9.2 | On macOS `secrets.json` is mode `0600`: its temporary file is created with owner-only POSIX attributes (`rw-------`) in the same create call, before any byte is written; if they cannot be applied the write fails with a clear message and no file is left. On Windows the file is made normally under `%APPDATA%\AutoPPT` and keeps the profile's inherited permissions. Accepted risk: Windows administrators and SYSTEM keep their normal access (Changed 2026-12-06, simplification). As built (Changed 2026-12-06, S10): one class, `PlatformPermissions`, applies the POSIX attributes when the file system has the `posix` view and makes the file normally otherwise; there is no Windows class and no result to report. | On macOS a test checks the mode of the temporary file and of the renamed file; a test on every system checks that writes work |
| NFR9.2a | The app-data folder `AutoPPT` and its `library` and `logs` folders are created `0700` on macOS. On Windows they are created normally under `%APPDATA%\AutoPPT` and keep the profile's inherited permissions (accepted risk, NFR9.2). The app does not rewrite Windows permissions, and nothing reports whether a folder is limited (Changed 2026-12-06, simplification; (Changed 2026-12-06, S10)). | On macOS a test creates the folders and checks their mode |
| NFR9.2b | The temporary file is in the same folder as the file it replaces, so the rename is atomic. Temporary files left by a crash between the write and the rename (names starting with `.autoppt-tmp-`) are deleted at the next start, before anything else reads the folder. Every path the app writes is checked to stay inside the app-data folder (Changed 2026-12-06, simplification). | A test stops the write before the rename, starts again, and finds no leftover |
| NFR9.3 | `SecretStore` is the only writer of `secrets.json` (contract C8). No other code opens it for writing (Changed 2026-12-06, simplification: a rule checked by code review, with no test). | Code review |
| NFR9.4 | A setup-file check uses the candidate values and saves nothing until both checks pass (functional-spec R10). A refused file leaves the old keys in use. | A test with a bad replacement file |
| NFR9.5 | **Known-secret removal.** A converter in the one file appender replaces every known secret value with `[removed]`: the values loaded from the setup file and from `secrets.json`, and each token as it is obtained (FR15.4). It runs inside the logging pipeline, so a caller cannot skip it. There is no pattern-based redaction: a string that only looks like a secret and was never registered is not changed (Changed 2026-12-06, simplification and S9). | See NFR9.6c |
| NFR9.6 | **Logging** (Q5). INFO by default: the start-up steps, each port call's name and result kind, the run's start and end with each row's result, and every failure (NFR9.6a). Never logged: request or reply bodies, passage or hymn text, file contents, and names from the schedule. The passage reference the user typed and the canonical reference the ESV service returned may be logged, each quoted, on one line with line breaks removed so one value cannot start another log line and cut to 100 characters; the row id is written the same way. There is no reference grammar and no check of the canonical value (Changed 2026-12-06, S9). DEBUG is switched on only by a JVM system property (`autoppt.log.level=DEBUG`) or an environment variable (`AUTOPPT_LOG_LEVEL=DEBUG`) for the developer, never by a control in the UI, and it still removes known secrets and still omits bodies and text (Changed 2026-12-06, simplification). | Code review of the log calls; see NFR9.6c |
| NFR9.6a | **Exceptions.** A failure is logged as its failure code, its failure kind and the exception class names of the cause chain, with its stack frames: never an exception message (Changed 2026-12-06, S9, the developer's decision). "Copy details for support" holds only the version, the operating system, the Java version, the error code, the exception class and the affected row (Changed 2026-12-06, simplification). | Code review of the failure logging and the support text |
| NFR9.6b | **Scope of DEBUG and third-party loggers.** `autoppt.log.level` applies only to the app's own packages. Every third-party logger (the Google clients, the HTTP clients, Jackson, Guice) stays at WARN in every mode. `java.util.logging` is bridged into SLF4J (`jul-to-slf4j` with the level propagator), so it goes through the same file appender. Nothing writes to the console (Changed 2026-12-06, simplification). | Code review of the Logback configuration |
| NFR9.6c | **One end-to-end check.** One test runs the app's flow with fakes that hand out known secret values, logs a failure as well as a success, and finds none of the secret values in the log file (Changed 2026-12-06, simplification). | The test itself |
| NFR9.7 | The log is a rolling local file in `logs/`, up to 5 files of 1 MB, each name starting with `autoppt`, and it is never sent anywhere (FR15.1). On macOS the `logs` folder is `0700` (NFR9.2a); on Windows it keeps the profile's inherited permissions. The files keep Logback's default mode (Changed 2026-12-06, simplification). | Inspect the folder after many runs |
| NFR9.7a | **Crash dumps.** The app's launch options turn heap dumps and core dumps off (`-XX:-HeapDumpOnOutOfMemoryError` and `-XX:-CreateCoredumpOnCrash`). They are set in the packaged java-options (U7) and in the Gradle `run` task (U2). The JVM fatal-error file (`hs_err_pid<n>.log`) is left at the JVM default location; this is an accepted risk (see Assumptions). | A check of the launch options in the build; a test reads the options of the running JVM |
| NFR9.8 | Passage text is kept in memory for the session only and never written to disk (FR5.11). | A search of the app-data folder after a run |
| NFR9.8a | **Deleting the setup file** (FR2.5) is a permanent delete of the file the user picked, not a move to the Trash or the Recycle Bin. If the delete fails, the app says so in plain words and the file stays. | A test deletes a setup file and checks the Trash; a test with a read-only file |

## Google sign-in (Q4)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR9.9 | Sign-in uses the OAuth flow for installed apps with **PKCE** (method S256, a new 32-byte random verifier for each sign-in) and a new random `state` value (32 bytes) for every sign-in. | A test of the authorization address the flow builds |
| NFR9.10 | **The loopback server is the app's own**, a small server on the JDK's built-in HTTP server in the `google` module (`GoogleAuth`). It binds only to `127.0.0.1` on a random free port, serves one path, accepts exactly one request whose `state` matches, then stops at once. A request with a wrong or missing `state`, any other path, or a second request is refused with a plain page and does not end the wait. The Google client library is used only to exchange the code for tokens and to refresh them, with the PKCE verifier, and its own local receiver is not used. | A compact test of the callback: a wrong `state` is refused, the matching one is accepted; a test checks the server's address is `127.0.0.1` (Changed 2026-12-06, simplification) |
| NFR9.11 | The page shown in the browser after sign-in says only "You can close this window and return to AutoPPT." It carries no code, token, query text or account detail, and is sent with `Cache-Control: no-store`, `Referrer-Policy: no-referrer` and `Content-Security-Policy: default-src 'none'`, with no outside resources. | A test reads the page and its headers |
| NFR9.12 | The scopes asked for are `presentations` and `drive`, and nothing more (design section 10). If spike S3 fails, the fallback `drive.file` with the Google Picker replaces `drive` (heavier than it looks: the Picker is a web widget the app would serve on the loopback). **The scopes granted are checked** from the token response's `scope`: if either is missing, nothing is saved and the result is `MISSING_ACCESS`. A Google 403 for insufficient scope is `SignInExpired`, which asks the user to sign in again (Changed 2026-12-06, S8 dropped). | A test of the scope list; a GoogleAuth test with a token reply missing `drive` |
| NFR9.12a | **A way out of the sign-in wait.** While `signIn` waits, a Cancel button ends the wait at once as `CANCELLED` and stops the loopback server. At the token endpoint, `invalid_client`, `unauthorized_client` and `deleted_client` (and any 401) are `KeyRejected`, at sign-in and at refresh (Changed 2026-12-06, S8 dropped). | A GoogleAuth test with a fake authorization server that never redirects (Cancel ends it); the Google adapter's credentials-failure test |
| NFR9.13 | The refresh token is saved through `SecretStore` only after `SIGNED_IN`. Sign out is local, as contract C1 and functional-spec W7 say: it removes the token from `secrets.json` at once and makes no network call. The token is not revoked at Google (FR14.2; developer's decision at review R-08). | A test of sign-out with the network blocked: the token is gone from the file and no request is made |

## Network use (NFR10)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR10.1 | U2 sends data only to Google (sign-in, Slides, Drive and the connectivity probe), the shared library's file service (`api.github.com`) and its archive download host (`codeload.github.com`, reached only by following the tarball redirect by hand, and never sent the `Authorization` header; added 2026-12-05, review S-05), the ESV service, and the update check (a fake in U2). No other host is called, the log is never sent, and there is no remote logging or analytics (functional-spec R24). | A network capture of a full start-up and one-row run |
| NFR10.2 | Every call to another host uses HTTPS, with the Java runtime's default certificate checks; no check is turned off for any host. Automatic redirects are off; the one archive redirect is followed by hand only to the expected host (Changed 2026-12-06, simplification). **The one plain-HTTP exception** is the sign-in loopback redirect, which is served only on `127.0.0.1` by the app's own server (NFR9.10) and never leaves the computer. | A code check that no trust manager or host-name check is replaced, and that the only `http://` address is the loopback |
| NFR10.3 | The shared-library token and the ESV key are sent only to their own service, in the request header those services expect (contract C11), and never in a URL. | A test of the requests each adapter builds |

## Input from outside

| Id | Requirement | How it is checked |
|---|---|---|
| NFR9.14 | The setup file, the configuration files and hymn files are parsed with safe settings: Jackson with no polymorphic typing and no external entities, YAML with a safe loader and limits on size and nesting. A file over 1 MB is refused. | Tests with a deeply nested file, a very large file and a file that asks for a Java type |
| NFR9.15 | A passage field is sent to the ESV service as a query parameter, encoded, and never put into a file path or a command. | A test with a passage that holds `&`, `;` and quotes |
| **NFR9.16** Removed (Changed 2026-12-06, simplification): there are no reply-size caps; the services are fixed, trusted hosts, and each call has only an ordinary timeout (performance NFR2.4). | | |
| NFR9.17 | **The PPT link** is built by the app only from the Drive file id the copy returned, as `https://docs.google.com/presentation/d/<id>/edit`, after checking the id holds only letters, digits, `-` and `_`. A link from any reply is never opened or copied as is. The same link is opened in the browser and put on the clipboard by Copy link. | A test with an id holding `/`, `?` or `:` refuses it; a test checks the built link |
| NFR9.18 | **Archive extraction stays in its folder.** The library archive of the full download (performance NFR3.2) is read with Apache Commons Compress. The single top-level folder is stripped, and an archive with a second top-level folder fails. Only regular files whose remaining path starts with `config/` or `hymns/` are kept, and every other entry (links, folders, other files) is skipped. Each destination is resolved and must stay inside the staging folder `library/.staging/` (Changed 2026-12-06, per-file refresh kept). | A test with an archive holding a link, a `../` path and a file outside `config/` and `hymns/`: each is skipped or refused and nothing is written outside the staging folder |

## Wording (FR15.7, NFR18)

| Id | Requirement | How it is checked |
|---|---|---|
| NFR18.1 | No UI string says "GitHub", "repo", "commit", "API", "token" or "deck". Error messages name the setup file, the shared library, the scripture text and Google, in plain words. | A text search of the resource files |

## Sources

- [Q1] Secrets at rest, network use and Google sign-in from NFR9, NFR10 and design section 10.
- [Q4] PKCE, a random `state`, the loopback on `127.0.0.1` and one answer only.
- [Q5] INFO by default, what is never logged, and DEBUG by a system property or environment variable only.
- [review R-01 to R-03, R-06 of iteration 1] The temporary files, the app's own loopback server, secret removal inside the logging pipeline, and the extra threats, as the developer decided. The Windows owner-only folders from R-01 and R-09 were removed on 2026-12-06 (simplification).
- [simplification 2026-12-06] The developer's approved simplification (HLD D27): inherited Windows permissions, known-secret removal, exceptions logged as code, kind and class only, no reply-size caps, archive extraction confinement. The per-file library refresh was kept (item 12 of `simplification-overrides.md`), so the extraction applies to the full download only (Changed 2026-12-06, per-file refresh kept).
- [scope] Rules from `functional-spec.md` and contracts C1, C8 and C11.

## Assumptions & Open Questions

- [assumption] The names of the DEBUG switches (`autoppt.log.level` and `AUTOPPT_LOG_LEVEL`) are working names, set in Code Generation.
- [assumption] The 1 MB limit on an input file is a working value; the largest real file (`slide-types.yaml`) is a few kilobytes.
- [accepted risk] On Windows the app-data folder and `secrets.json` keep the profile's inherited permissions, which on a normal Windows profile are the user, SYSTEM and Administrators. The users are trusted (HLD D27). The developer's decision, 2026-12-06 (Changed 2026-12-06, simplification).
- [decided] The shared-library token can rewrite `AutoPPTData`'s history; this is an accepted risk (users are trusted, no backup mirror, no GitHub Pro; the developer backs the repository up locally now and then). The developer's decision, 2026-12-05, review A-04.
- [accepted risk] The JVM fatal-error file (`hs_err`) is left at the JVM default location (review R-11), usually the working directory. It is written only when the JVM itself crashes, and it holds no saved secrets, though it may hold parts of memory such as the launch options and environment.
- [decided] Sign out does not revoke the token at Google (review R-08). A signed-out token stays valid at Google until it is unused for 6 months or the user removes the app's access in their Google account.
- [assumption] The JDK's built-in HTTP server (`com.sun.net.httpserver`) is used for the loopback. It is part of the JDK 21 runtime and adds no dependency.
- None otherwise.
