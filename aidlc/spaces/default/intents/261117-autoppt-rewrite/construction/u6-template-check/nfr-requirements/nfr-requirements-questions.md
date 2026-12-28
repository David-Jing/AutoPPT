# NFR Requirements Questions: u6-template-check

Unit U6 (kind `library`) is the developer-only Check template command, a Gradle task in the project (`./gradlew :app:checkTemplate -PtemplateId=<id>`) that reads the slide template and the shared library's configuration and prints a report (`functional-design/functional-spec.md`, W1 and W2). It has no screen and no operator ever runs it. So its non-functional needs are few: the two questions below are the only ones with an effect on what you, the developer, do or see.

## Carried forward (not asked)

These are settled in `requirements.md`, the U6 Functional Design (BR5.1 to BR5.6), contract C1 and C11, team.md and project.md, and the requirements follow them:

- No key, token or other setup-file secret, and no text from a slide, is printed or logged; the report names only slide numbers, tags, placeholders, fonts, files, slide type keys and setting keys (NFR9, BR5.5, project.md Forbidden).
- The check calls only Google: one Slides `presentations.get` and one Drive `files.get` of the template (NFR10, contract C11). Nothing is sent anywhere else, and nothing is downloaded from the shared library (BR5.2).
- Every Google read keeps the app's usual timeouts: connect 10 s, read 30 s, no retry (contract C1).
- The `checkTemplate` task sets the same two JVM options as `:app:run`, no heap dump and no core dump on a crash, since the program holds the saved sign-in in memory (Functional Design, review-01).
- `TemplateChecker` is pure `core` code, written test-first, inside the 80% `core` coverage floor; the Google reads are tested against fakes; one manual run on a real template copy is the developer's check (NFR13, team.md).
- Java 21, Guice constructor injection, Spotless; no new library and no new font (NFR14, NFR15, NFR16).

## Settled in the requirements (low-level, not asked)

Decided under David's delegation; each with a one-line reason:

- The check writes its log lines to its own file, `check-template.log`, in the app's usual logs folder, never into the app's own log. Reason: two programs writing one log file can interleave lines.
- The check never writes `secrets.json`, `settings.json`, `service.json` or the library cache: it only reads them. Reason: a refreshed access token is kept in memory only (U2's `GoogleAuth` saves the refresh token only at sign-in), so nothing needs saving.
- "Could not run" and "found problems" both end the task with a non-zero exit, and the printed last line says which. Reason: the task is run by hand, and the line already tells them apart.

## Q1. [Developer] Can Check template run while AutoPPT is open?

AutoPPT lets only one copy of itself run: a second one shows "AutoPPT is already open" and exits (FR3.10). The check is a separate program that uses the same setup file and saved Google sign-in, but writes none of the app's files (see above).

A. Yes: the check takes no single-copy lock and runs whether AutoPPT is open or not. (Recommended: it only reads the app's files, so it cannot disturb a running app, and you can check a template copy without closing AutoPPT.)
B. No: while AutoPPT is open the check does not run and says "Close AutoPPT first, then run the check again."
X. Other (please specify)

[Answer]: A, as a preference rather than a hard requirement: if Code Generation finds a technical problem with running beside the app, it falls back to B and records why. David's words: "Yes, but not a hard requirements. If there's technical challenges go with the latter"

## Q2. [Developer] Should one check have a time target?

A check is one read of the template and one of its sharing setting, usually a few seconds; each read already stops after 30 seconds without a reply (contract C1).

A. No time target beyond those timeouts; the manual run on a real template copy shows how long it takes. (Recommended: a developer tool run by hand needs no measured target, and a slow read already ends with a plain line.)
B. A target: a check of the real template finishes within 30 seconds on a normal home internet connection, checked in the manual run before each template swap.
X. Other (please specify)

[Answer]: A. David's words: "No"

## Consolidated Summary Confirmation

- Q1: Check template may run while AutoPPT is open: it takes no single-copy lock and only reads the app's files. This is a preference, not a hard requirement: if Code Generation finds a technical problem with running beside the app, the check instead refuses to run while AutoPPT is open, saying "Close AutoPPT first, then run the check again.", and the reason is recorded.
- Q2: A check has no time target beyond the existing timeouts (each Google read stops after 30 seconds without a reply); the manual run on a real template copy shows how long it takes.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
