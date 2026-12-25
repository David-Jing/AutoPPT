# NFR Requirements Questions: u4-service-builder

Unit U4 (kind `ui`) builds the service, its editors, the main window and dialogs, Settings, the full Make slides run with its clean-up, `SlidesCleaner` and `ErrorModel` (U4 `functional-spec.md`). For a `ui` Unit this stage writes the performance and security requirements and the tech-stack decisions; scalability, reliability and observability files are for service Units only. Most of U4's non-functional rules are already settled, so Q1 lists them for you to confirm, and Q2 to Q5 ask only what the documents leave open.

## Q1. What your documents already answer

1. **Stack.** Java 21, Swing with FlatLaf (FlatLaf Light and FlatLaf Dark for the two themes), Guice 7 with constructor injection only, Jackson for `service.json` and `settings.json`, and commonmark-java (already in `core`) for the text editor's warning. U4 adds no new library. Source: team.md Code Style; U2 `tech-stack-decisions.md`; U3 `tech-stack-decisions.md`.
2. **Tests.** JUnit Jupiter 6 and AssertJ; hand-written fakes for every port, shared through `testFixtures`, and no mocking library; `SlidesCleaner` gets a few WireMock tests (one success, its main sign-in failure and one service failure); view models are tested without Swing (the successful step and one failure that keeps what was typed); the 80% line-coverage floor is on `core` only; one real PPT is checked by hand before each release. Source: team.md Testing Posture; NFR13; U2 `tech-stack-decisions.md` (test tools).
3. **Speed.** There are no time targets: about 2 minutes for 60 slides and 3.5 minutes for 100 are reference values only. Slow work (saving, passage checks, Make slides, Check for updates, Replace setup file, reading the schedule roles) never runs on the Swing thread, and the screen always shows that work is going on. The service is saved on every change, one save at a time, with no delay timer. Google calls, the clean-up ones included, have a 30-second read timeout. Source: NFR1, NFR2, NFR3; contract C1 (timeouts); U4 functional-spec W5.
4. **Secrets and privacy.** No key, token or other secret reaches the log or the support details; the support details hold the version, operating system, Java version, error code, exception class name and the affected row, never an exception message, a stack trace or passage text; passage text is never stored or logged. `service.json`, `settings.json` and `service.json.bad` are private files (0600 in a 0700 folder on macOS, the profile's normal permissions on Windows) written by a temporary file and a rename. All operators are trusted. Source: project.md Forbidden; FR15.3, FR15.4, FR5.11; NFR9, NFR11; contract C9; requirements.md Constraints.
5. **What U4 logs.** Structure and keys only, the same rule as U3 (U3 NFR Q4 A): row ids, slide-type keys, event and failure kinds, counts and file names, and the passage reference as typed (FR15.4). Never the text a person typed in a row (titles, announcements, catechism, quotes, schedule names) and never hymn lyrics. Source: U3 `nfr-requirements` Q4 A; FR15.4.
6. **Drive clean-up.** `SlidesCleaner` only ever finds, and moves to the Trash, the user's own files that carry the app's marker; it never deletes a file for good and never touches a file shared by someone else. Source: FR12.4, FR12.5; contract C11 (Google Drive).
7. **Plain words.** No screen says "GitHub", "repo", "commit", "API" or "token", and the output is "PPT" or "slides", never "deck". Source: project.md; FR15.7; NFR18.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Developer] Which of U4's `core` code is written test-first?

team.md says tests come first for "the paginator and other pure logic in the `core` module", and after the code for every other layer. U4 adds several things to `core`, and the line between pure logic and the rest is not drawn for them.

A. Test-first for the pure rules: `ServiceBuilder` (rows, warnings, titles, numbering of Supplications items, hymn copies, what a row hands the run), the new run rules in `MakeSlidesRun` (the early Problems, the clean-up order, the Trash line, the support facts) and `ErrorModel` (messages and support text). Test-after for `ServiceStore` and the `UserSettings` additions, which mostly read and write files. (Recommended: these are the rules most likely to break and easiest to test without files or windows.)
B. Test-first for every U4 class in `core`, files included.
C. Test-after for all of U4; test-first stays only for the paginator and layouts (U3).
X. Other (please specify)

[Answer]: A

## Q3. [Designer] How is the 4.5:1 text contrast checked in the dark theme?

Text must keep a contrast of at least 4.5:1 in both themes (NFR8, AC18.4.2). U2 shipped and checked the light theme only and left the dark theme to U4. U4 also adds new colours: the warning symbol, the accent of the selected row and the greyed text of a locked list.

A. By hand, once before U4 is approved and again before each release: you open each U4 screen in both themes and check the text colours with a free contrast checker, and the result is noted in the release check list. U4 uses FlatLaf's own theme colours and adds as few colours of its own as it can. (Recommended: little code, and the FlatLaf themes already meet 4.5:1 for normal text.)
B. A small automated test that reads the colours U4's screens use from each FlatLaf theme and fails the build when any text and background pair is below 4.5:1.
X. Other (please specify)

[Answer]: A

## Q4. [Developer] How is the time to make slides recorded?

The time to make slides is "recorded against the reference values of about 2 minutes for 60 slides and 3.5 minutes for 100 slides; these are not pass/fail" (AC18.1.1, NFR1, NFR3). No document says where it is recorded.

A. Each run writes one line to the local log when it ends: how it ended, the number of rows and slides, and the seconds it took. You read it from the log when you want to compare. Nothing is shown to the operator. (Recommended: one log line, no screen and no file of its own.)
B. As A, and the time also shows in the progress dialog after the run ("Made in 1 min 52 s").
C. Not recorded by the app; you time a run by hand when you want to.
X. Other (please specify)

[Answer]: A

## Q5. [Developer] Which web addresses does the Link button accept?

The text editor's Link button asks for a web address and writes `[words](address)` (functional-spec, Q1 A). Google Slides refuses a link it cannot read, and a refused link fails that row's write after the copy, which stops the whole run with "Couldn't make the slides. Try again." The operators are trusted, so this is about typing mistakes, not attacks.

A. The Link dialog accepts an address that starts with `http://` or `https://`, adds `https://` in front of one that has neither (for example `fcnabc.org/events`), and refuses one with spaces with "This isn't a web address." Text pasted with its own `[words](address)` is not checked. (Recommended: catches the usual typing mistake in one small rule, and pasting stays as it is.)
B. No check: whatever is typed is written, and a bad address stops the run as any failed write does.
C. As A, and the run also checks every link in every row before the copy, so a bad pasted link is a row Problem instead of a stopped run.
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Q1 A: all seven settled points stand: the stack (Java 21, Swing with FlatLaf Light and Dark, Guice 7, Jackson, commonmark-java; no new library); the test tools (JUnit Jupiter 6, AssertJ, hand-written fakes, a few WireMock tests for `SlidesCleaner`, view models tested without Swing, 80% line coverage on `core` only, one real PPT checked by hand before each release); no time targets, slow work off the Swing thread, one save at a time, 30-second Google read timeout; no secrets, exception messages, stack traces or passage text in the log or support details, and private files written by a temporary file and a rename; U4 logs structure and keys only, never typed row text or lyrics; `SlidesCleaner` only trashes the user's own marked files and never deletes for good; plain words on every screen.
- Q2 A: test-first for the pure rules in `core` (`ServiceBuilder`, the new `MakeSlidesRun` rules, `ErrorModel`); test-after for `ServiceStore` and the `UserSettings` additions.
- Q3 A: the 4.5:1 contrast is checked by hand in both themes with a free contrast checker, once before U4 is approved and again before each release, noted in the release check list; U4 uses FlatLaf's theme colours and adds as few of its own as it can.
- Q4 A: each run writes one log line when it ends (how it ended, rows, slides, seconds taken); nothing is shown to the operator.
- Q5 A: the Link dialog accepts an address starting with `http://` or `https://`, adds `https://` in front of one with neither, and refuses one with spaces with "This isn't a web address."; pasted `[words](address)` text is not checked.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
