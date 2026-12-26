# Security Requirements: u4-service-builder

Unit U4 (kind `ui`). The app is a single-user desktop app, every operator is trusted, and the app adds no defences against its own users (requirements.md Constraints). These requirements keep secrets and typed text out of logs and support details, keep the local files safe from loss, keep Drive clean-up to the user's own marked files, and keep the screens in plain words. They inherit the inception NFR ids.

Inputs: U4 `functional-spec.md` (R4, R5, R13, R19, R24, R26, R28, R29), `frontend-components.md` (TextEditor, Link), `requirements.md` (NFR8 to NFR13, NFR18, FR12.4, FR12.5, FR15.3, FR15.4, FR15.7), `contract-summary.md` (C1, C3, C9, C11), project.md, team.md, and `nfr-requirements-questions.md` (Q1 to Q5, all A).

## Requirements

| ID | Requirement | Source | Check |
|---|---|---|---|
| NFR8.1 | Every U4 screen is usable by keyboard alone, as R30 and the keyboard table in `frontend-components.md` say. | NFR8; AC18.4.1 | A keyboard-only walk-through of each U4 screen before U4 is approved |
| NFR8.2 | Text keeps a contrast of at least 4.5:1 in the light and the dark theme. U4 uses FlatLaf Light and FlatLaf Dark's own colours and adds as few colours of its own as it can. The developer checks each U4 screen in both themes by hand with a free contrast checker, once before U4 is approved and again before each release, and notes the result in the release check list. The check includes the muted grey setting at the right of each slide-list row, on the list's background (functional-spec R11; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8). It also includes the Make slides button's white text on the theme's accent colour, at rest, under the pointer and pressed (functional-spec R25; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). | NFR8; AC18.4.2; Q3 A | That check, recorded in the release check list |
| NFR9.1 | U4 never puts a key, token or other setup-file secret into the log, the support details, the service file or the settings file. Every log line and the support text go through U2's `Redactor`. | NFR9; project.md Forbidden; FR15.4; Q1 A | A test with known secret values runs a stopped run and a failed save and finds none in the log or the support text |
| NFR9.2 | U4 logs structure and keys only: row ids, slide-type keys, event and failure kinds, counts, file names and the run's time (NFR1.1). It never logs text a person typed in a row (titles, announcements, supplications, catechism, quotes and sources, schedule names, the speaker), hymn lyrics or passage text. The passage reference as typed may be logged under FR15.4's conditions: quoted, on one line with line breaks removed, and cut to 100 characters. | NFR9; FR15.4; U3 NFR9.2; Q1 A | A test fills every editor kind with known text, makes slides against fakes and checks that no log line holds that text; the typed reference appears only in FR15.4's form |
| NFR9.3 | The support details (R26) hold "AutoPPT [version]", the operating system and its version, the Java version, the error code, the exception class name and the affected row: its slide type's name with the row's main setting in brackets, as the slide list names it (R11), for example "Hymn (Love Incarnate)", then the passage as typed and the reference ESV returned. The main setting may be text the operator typed (a title, a sermon title or a quote's source) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). They never hold an exception message, a stack trace, passage text or any other typed row text. For a stopped run the run's part comes from `RunOutcome.support` (contract C3). | FR15.3; R26; Q1 A | A test builds the support text for a stopped run and a failed save and checks each field, and that no message or stack trace is in it |
| NFR10.1 | U4 adds no new network destination. Its only new calls are to Google Drive, through `SlidesCleaner` (find and move to the Trash); everything else goes through U2's ports. The Link button's addresses are written into the slides and are never opened by the app. | NFR10; contract C11 | U4's classes call no port other than the existing ones and `SlidesCleanerPort`; `SlidesCleaner`'s WireMock tests call only the Drive endpoints |
| NFR11.1 | `service.json` and `settings.json` are written by a temporary file and a rename through U2's `PrivateFiles`, so an interrupted write never replaces the last good copy. A failed `service.json` save (a full disk) keeps the previous good file and shows the save-failure message once, then the "Changes not saved" line (R13). A failed `settings.json` save keeps the previous good file and opens R28's error dialog ("Something went wrong. Try again. If it keeps happening, contact the developer."). | NFR11; contract C9; functional-spec R13, R28; Q1 A | A test fails the rename of each file and checks the old file is intact, the service-file message is reported once, and the settings failure opens the error dialog |
| NFR11.2 | A `service.json` that cannot be read or is corrupt is deleted when it can be, a new service starts, and the operator is told once (R5); a file that cannot be deleted is overwritten by the next save. No copy is kept. (Changed 2026-12-25, u4-service-builder code-generation, review-01.) | NFR11; functional-spec R5 | Tests with a damaged, an unreadable and an undeletable file check the new service, the deleted file, and that the next save overwrites the undeletable one |
| NFR11.3 | `service.json` and `settings.json` are private files (Changed 2026-12-25, u4-service-builder code-generation, review-01: no `service.json.bad`): on macOS 0600 in the 0700 app-data folder, on Windows with the profile's normal permissions, as U2's files are. | NFR9; NFR11; contract C9 rules; Q1 A | On macOS, the file modes after a save |
| NFR11.4 | The Link dialog accepts an address that starts with `http://` or `https://`, puts `https://` in front of one that has neither (for example `fcnabc.org/events`), and refuses one that holds a space with "This isn't a web address.", so a mistyped link does not stop a run after the copy and lose the operator's work on that run. Text pasted with its own `[words](address)` is not checked. This is about typing mistakes: operators are trusted. | NFR11; Q5 A; frontend-components.md TextEditor | A view-model test for each of the three cases and for a pasted link |
| NFR11.5 | `SlidesCleaner` only finds, and moves to the Drive Trash, the user's own files that carry the app's marker (`autoppt = slides` for last week's PPT, `autoppt = in-progress` for leftovers), never the one just made. It never deletes a file for good, so the Trash keeps a moved file for 30 days, and it never touches a file shared by someone else. A file already gone counts as moved. | NFR11; FR12.4; FR12.5; contract C11; Q1 A | `SlidesCleaner`'s success tests (NFR13.2) check the query each find method sends (owner, marker, `createdTime` order) and that `moveToTrash` sends a Trash update, never a delete |
| NFR12.1 | `service.json` and `settings.json` carry no `schemaVersion`; a rewrite keeps every key the app does not know, unchanged, so an older app never drops a field a newer one added. A row whose slide type is gone keeps its settings unchanged (R6). | NFR12; contract C9 | A test reads a file with an unknown key, saves and finds the key unchanged |
| NFR12.2 | A U4 build loads a `slide-types.yaml` without the new `name`, `numberedItems` or `editor` values; a type that lacks a setting it needs is a missing setting at Make slides and in the row warning (R9, R11, R22), never a failed load. The developer adds the new values to AutoPPTData before the first U4 build is used (functional-spec, The AutoPPTData changes). | NFR12; FR13.3a | A test loads a fixed test copy of the pre-U4 `slide-types.yaml`, without the new values and kept apart from `core/src/test/resources/autopptdata/config/slide-types.yaml` (which gains them), and gets the missing-setting warnings, as U3's NFR12.1 does for `layout.yaml` |
| NFR13.1 | Tests are written first for U4's pure rules in `core`: `ServiceBuilder` (rows, warnings, titles, Supplications numbering, hymn copies, what a row hands the run), the new `MakeSlidesRun` rules (the early Problems, the clean-up order, the Trash line, the support facts) and `ErrorModel` (messages and support text). `ServiceStore` and the `UserSettings` additions are tested after the code. All of them count toward `core`'s 80% line-coverage floor. | NFR13; team.md Testing Posture; Q2 A | Code review of the commit order; the build's coverage check |
| NFR13.2 | Network code is tested against fakes. `SlidesCleaner` has a few WireMock tests: one success test for each of its three methods (`mostRecentEarlier`, `leftoversInProgress`, `moveToTrash`), each checking the request it sends goes only to a Drive endpoint (NFR10.1, NFR11.5), plus its main sign-in failure and one service failure. View models are tested without Swing: the successful step and one failure that keeps what was typed. Every port has a hand-written fake in `testFixtures`; no mocking library. | NFR13; team.md; U2 test tools; Q1 A | The test list holds these tests; a test run with the network blocked passes |
| NFR13.3 | One real PPT made in Google Drive is checked by hand before each release (team.md). The one-time U4 demo also includes one run with a cut connection (team-allocation.md B5); later releases do not repeat it. | NFR13; team.md; team-allocation.md B5; Q1 A | The release check list; the U4 demo |
| NFR18.1 | No U4 screen or message says "GitHub", "repo", "commit", "API", "token" or "deck"; the output is "PPT" or "slides", and the setup file is "Setup file". Every U4 string is in the app's resource files. | NFR18; FR15.7; project.md; Q1 A | A text search of the app's and core's message files finds none of those words |

## Threat considerations

| Risk | Decision |
|---|---|
| A secret or typed personal text (schedule names) reaching the log or the support details, which an operator may paste into an email | Prevented by NFR9.1 to NFR9.3 and tested |
| The clean-up moving a file the operator still needs | Only the user's own files with the app's marker, never the one just made, and only to the Trash, which keeps them 30 days (NFR11.5) |
| A local user reading `service.json` | Accepted: the file holds no secret, and operators are trusted (requirements.md Constraints) |
| A typed link pointing somewhere unsafe | Accepted: the app never opens it, and operators are trusted (NFR10.1, NFR11.4) |

## Requirements that do not apply to U4's security

| ID | Why |
|---|---|
| NFR4 | Platforms: U4 adds no system-specific code; the CI runners cover it, and U7 checks each zip. |
| NFR14, NFR15, NFR16 | Covered in `tech-stack-decisions.md`. |
| NFR17 | Release safety belongs to U7. |

## Sources

- [Q1 A] The settled secrets, logging, private-file, clean-up and wording rules.
- [Q2 A] Which `core` code is test-first.
- [Q3 A] The contrast check by hand.
- [Q5 A] The Link dialog's address rule.
- [scope] Ids from requirements.md; rules from U4 functional-spec.md; contracts C1, C3, C9, C11.

## Assumptions & Open Questions

None.
