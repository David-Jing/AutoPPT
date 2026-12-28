# Security Requirements: u6-template-check

Unit U6 (kind `library`) is the developer-only Check template command, a Gradle task in the project (`./gradlew :app:checkTemplate -PtemplateId=<id>`; U6 `functional-spec.md` W1). Only the developer runs it, on a computer where AutoPPT is set up and signed in to Google. These requirements keep the saved sign-in and the setup file's keys out of the report, the log and any crash dump, keep the check from changing the app's files, and keep its network use to the two Google reads it needs. This file also holds U6's few requirements that are not about security, since a library Unit writes no other requirements file. They inherit the inception NFR ids.

Inputs: U6 `functional-spec.md` (W1, W2, the report's lines), `rules.md` (BR5.1 to BR5.6), `requirements.md` (NFR1 to NFR18, FR13.4, FR13.5, FR3.10), `contract-summary.md` (C1 timeouts, C11 Drive "Viewers may copy (U6)"), project.md, team.md, and `nfr-requirements-questions.md` (Q1 A, Q2 A).

## Requirements

| ID | Requirement | Source | Check |
|---|---|---|---|
| NFR9.1 | The check never prints or logs a key, token or other setup-file secret. It loads `secrets.json` through U2's `FileSecretStore`, which registers every value with U2's `Redactor` before any Google call, and every log line goes through the `Redactor`. | NFR9; project.md Forbidden; BR5.5 | A test with known secret values runs a check that fails to read the template and one that finds problems, and finds none of the values in the printed report or the log |
| NFR9.2 | The report and the log name only slide numbers, tags, placeholder names, font names, file names, slide type keys and setting keys. They never hold text from a slide, an exception message or a stack trace; an unexpected error logs only the exception class (U6 functional-spec, Error handling). | NFR9; BR5.5 | The same test checks that no slide text from the fake template appears in the report or the log |
| NFR9.3 | The `checkTemplate` task runs the JVM with `-XX:-HeapDumpOnOutOfMemoryError` and `-XX:-CreateCoredumpOnCrash`, as `:app:run` does, so a crash of the check writes no dump holding the saved sign-in. | NFR9; security-design S7; U6 functional-spec (Settled in the design) | `app/build.gradle.kts` sets both options on the task |
| NFR9.4 | The check only reads the app's files. Of the app's start-up steps (`Main`), it sets up the `Redactor`, loads `secrets.json` through `FileSecretStore` and builds the Guice injector; it never takes the single-copy lock, never creates `autoppt.lock`, and never runs `PrivateFiles.cleanStaleTemporaryFiles`, which is safe only while holding that lock and could delete the temporary file of a save or a library sync AutoPPT is making at that moment. It never writes, moves or deletes `secrets.json`, the setup file, `settings.json`, `service.json`, the library cache, a `.autoppt-tmp-` file or `autoppt.lock`. A refreshed access token is kept in memory only (U2's `GoogleAuth` saves the refresh token only at sign-in). (Changed 2026-12-26, u6-template-check nfr-requirements, review-01: the start-up steps and the temporary and lock files named.) | NFR9; NFR11; Q1 A | A test makes a temporary app-data folder holding real `secrets.json`, `settings.json` and `service.json` files, a library cache, one `.autoppt-tmp-` file and an `autoppt.lock`, runs a check with the real file stores (Google stays fake), and finds every file still there and unchanged, byte for byte |
| NFR9.5 | The check's log lines go to their own file, `check-template.log`, in the app's usual logs folder, never into the app's own `autoppt.log`. U2's `AutoPptLogConfigurator` gains a file-name system property, set only on the `checkTemplate` task, that names both the active file and its rolled files (`check-template.log`, `check-template.%i.log`), so the check's rollover never renames the app's log files. (Added 2026-12-26, u6-template-check nfr-requirements, review-01.) | NFR9; NFR11 | A test configures a logging context with that property and checks the active and rolled file names; without it, the names stay `autoppt.log` and `autoppt.%i.log` |
| NFR10.1 | The check's only network calls are to Google: the access-token refresh when one is needed, one Slides `presentations.get` of the template and one Drive `files.get` of its copy setting (contract C11, "Viewers may copy (U6)"). It never calls `TemplateReaderPort.checkAccess`, which would turn a template viewers cannot copy into "can't be opened" before BR4.2 could report it. It downloads nothing from the shared library and calls no other service. (Changed 2026-12-26, u6-template-check nfr-requirements, review-01: the token refresh and checkAccess named.) | NFR10; BR4.2; BR5.2; contract C11 | The check's code calls only `TemplateReaderPort.read` and `viewersMayCopy`; the reader's WireMock test for `viewersMayCopy` sends only the Drive request |
| NFR11.1 | The check may run while AutoPPT is open: it takes no single-copy lock (FR3.10), since it writes, moves and deletes none of the app's files, and skips the start-up steps that need the lock (NFR9.4). This is a preference, not a hard requirement: if Code Generation finds a technical problem with running beside the app, the check instead refuses to run while AutoPPT is open, printing "Close AutoPPT first, then run the check again." and ending the task with a failure, and the plan records why. | Q1 A (David: "Yes, but not a hard requirements. If there's technical challenges go with the latter") | The manual run with AutoPPT open; or, after the fall-back, a test that the check refuses while the lock is held |
| NFR1.1 | A check has no time target. Each Google read keeps the app's timeouts (connect 10 s, read 30 s, no retry; contract C1), and a read that times out ends the check with "Couldn't read the template. Try again." (BR5.3). The manual run on a real template copy shows how long it takes. | NFR1; Q2 A (David: "No"); contract C1 | The reader's existing timeout settings; the manual run |
| NFR13.1 | `TemplateChecker` is written test-first in `core` and counts toward `core`'s 80% line-coverage floor. The three reader additions and the program are tested after the code, against the existing fakes and WireMock, with no real Google call. One manual run on a real template copy, before each template swap, is the developer's check. | NFR13; team.md Testing Posture | The build's coverage check; the test list |
| NFR18.1 | The report says "PPT" or "slides", never "deck". Its lines are in the app's resource files. Technical words such as "tag" and "placeholder" may appear, since only the developer reads the report. | NFR18; project.md; FR13.6 | A text search of the report's message keys for "deck" |

## Threat considerations

| Risk | Decision |
|---|---|
| A secret reaching the terminal, the log or a crash dump, which the developer might paste into a message | Prevented by NFR9.1 to NFR9.3 and tested |
| The check changing or deleting the app's files while AutoPPT runs, a save's temporary file among them | Prevented: the check only reads them and skips the lock-only start-up steps (NFR9.4), so running beside the app is safe (NFR11.1) |
| The check's log mixing with or renaming the app's log | Prevented: its own log file name and rolled names (NFR9.5) |
| A template id that points at someone else's file | Accepted: the check only reads it with the developer's own sign-in, and Google refuses a file not shared with them (BR5.3) |

## Requirements that do not apply to U6

| ID | Why |
|---|---|
| NFR2 | No start-up: the check is a Gradle task, not the app. |
| NFR3 | Size targets are for PPTs and the hymn library; the check reads one template. |
| NFR4 | Platforms: the check runs where the developer builds, from the project; it adds no system-specific code. |
| NFR5, NFR6, NFR7 | Operator ease of use, slide quality and retiring the legacy app: the check has no operator and makes no slides. |
| NFR8 | No screen: the check prints to the terminal. |
| NFR12 | The check reads the configuration through U2's `Configuration`, which already refuses newer files; the check adds no file format. |
| NFR14, NFR15, NFR16 | Covered in `tech-stack-decisions.md`. |
| NFR17 | Release safety belongs to U7; the check is not shipped to operators. |

## Sources

- [Q1 A] Running beside AutoPPT, as a preference with a fall-back.
- [Q2 A] No time target.
- [scope] Ids from requirements.md; rules from U6 functional-spec.md and rules.md; contracts C1 and C11; U2's `GoogleAuth` (the refresh token saved only at sign-in), `Redactor`, `FileSecretStore`, `SingleInstanceGuard`, `PrivateFiles.cleanStaleTemporaryFiles`, `AutoPptLogConfigurator` and the start-up order in `Main`; `app/build.gradle.kts` (the run task's JVM options).

## Assumptions & Open Questions

- [assumption] U2's `GoogleAuth` keeps saving the refresh token only at sign-in, never on a token refresh. If that changes, NFR9.4 and NFR11.1 must be looked at again, since the check would then write `secrets.json` beside a running app.
