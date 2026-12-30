# Security Requirements: u5-hymns-and-sharing

Unit U5 (kind `ui`). The app is a single-user desktop app, every operator is trusted, and the app adds no defences against its own users (requirements.md Constraints). These requirements keep the shared-library key and the lyrics out of logs and support details, keep every hymn change safe from loss and from overwriting someone else's save, keep the app's writes inside `hymns/`, keep the migration away from the shared library, and keep the screens in plain words. They inherit the inception NFR ids.

Inputs: U5 `functional-spec.md` (W2 to W9, R1 to R18, M1 to M8), `frontend-components.md`, `requirements.md` (NFR8 to NFR13, NFR16, NFR18, FR7.3, FR7.4, FR7.7, FR7.9, FR8.6, FR15.4, FR15.7), `contract-summary.md` (C1, C2, C6, C9, C11), high-level-design.md §10 (the library key), project.md, team.md, and `nfr-requirements-questions.md` (Q1 A, Q2, and the "Decided without asking" list, confirmed "Looks correct").

## Requirements

| ID | Requirement | Source | Check |
|---|---|---|---|
| NFR8.1 | Every U5 screen is usable by keyboard alone: the hymn editor, the New hymn dialog, each confirmation, the "Hymn not saved" and "Hymn not deleted" dialogs, the Reload all hymns row in Settings and its dialogs, as R18 and the keyboard section of `frontend-components.md` say. | NFR8; AC18.4.1; Q1 A | A keyboard-only walk-through of each U5 screen before U5 is approved |
| NFR8.2 | Text keeps a contrast of at least 4.5:1 in the light and the dark theme. U5 uses FlatLaf's theme colours for its new lines ("● Only on this computer", "⚠ A newer shared version is available", the action line, the delete hint, the Reload result line) and adds no colours of its own beyond U4's painted icons. The developer checks each in both themes by hand with a free contrast checker, before U5 is approved and before each release, and notes the result in the release check list. | NFR8; AC18.4.2; Q1 A; U4 NFR8.2 | That check, recorded in the release check list |
| NFR9.1 | The shared-library key stays in `secrets.json` (U2) and is sent only in the request header to the shared library's file service. It never reaches the log, the support details, the service file, a hymn file or an exception message the app shows. Every log line and support text goes through U2's `Redactor`. | NFR9; project.md Forbidden; FR15.4; Q1 A | A `HymnStore` test with a known key value runs a save, a refused save and a failed delete and finds the key in no log line |
| NFR9.2 | U5 logs structure and keys only: one line per save, add, delete and Reload all hymns, with the action, the hymn id, how it ended (saved, refused because someone else was first, the failure kind) and the seconds it took. It never logs the lyrics, a title typed in New hymn, the operator's name or the shared library's response body. | NFR9; FR15.4; U4 NFR9.2; Q1 A; "Decided without asking" (logging) | A test saves, adds and deletes a hymn with known lyrics, title and name against a fake and checks no log line holds them |
| NFR9.3 | The migration tool needs no key and makes no network call. It writes its log lines to the console only; it may print a PPT's file name and slide number and a hymn's title, which are not secret, but never whole lyrics. | NFR9; FR8.1; Q1 A | A run on the sample archive with the network blocked finishes |
| NFR10.1 | U5 adds no new network destination. Save, add and delete call only the shared library's file service, for paths under `hymns/`; Reload all hymns uses U2's archive download, which follows the redirect to the archive host without the key. | NFR10; contract C11; Q1 A | `HymnStore`'s tests check every request goes to the file service under `hymns/`; the U2 full-download tests stand |
| NFR11.1 | The app writes, adds and deletes only files `hymns/<id>.md` in the shared library, where the id is made by R7's rule (lower-case ASCII letters, digits and hyphens), so a save can never name a file outside `hymns/` or under `config/`, although the key could write there (high-level-design.md §10). | NFR11; Q1 A; high-level-design.md §10; functional-spec R7 | A `HymnStore` test refuses an id with any other character before a request is sent; an id test covers a title made only of punctuation |
| NFR11.2 | The first save wins: a save or delete sends the version the row's edit was based on (`basedOnSha`), or for a delete with no edit the version on screen, and a new hymn is sent with no version, so a change based on an older copy, or a new file whose id is already taken, is refused by the shared library and never overwrites someone else's save (FR7.3, FR7.4, FR7.7). A refusal keeps the typed text in the row. | NFR11; FR7.4; FR7.7; contract C6; functional-spec R6 to R8, R10 | `HymnStore` tests against a fake shared library: one successful save, add and delete; a stale save and an already-existing new hymn, each refused as `Conflict`; the refused key (`KeyRejected`); one server failure. `ShareHymn` tests cover the bolt plan's first-save-wins cases with a fake `HymnStorePort` |
| NFR11.3 | No typed hymn text is lost: a local edit is part of the service row and is saved with `service.json` through U4's temporary-file-and-rename write (NFR11), so it survives closing the app and a crash; it is dropped only by a successful save, Discard my changes, New service or a successful Reload all hymns. A failed or timed-out save, add or delete, and a failed Reload all hymns, keep every edit (R10, R15). | NFR11; FR7.8; FR14.5; contract C9; functional-spec R1, R10, R15 | A test closes and reopens the service with an edit and a new hymn and finds both; tests of each failure find the edit unchanged |
| NFR11.4 | Every save and delete is kept in the shared library's history, so the developer can restore a hymn; the app offers no restore of its own (FR7.5, FR7.7). | NFR11; FR7.7; Q1 A | Not a code check: the shared library keeps its history |
| NFR11.5 | The migration tool never writes to the shared library: it writes only into the output folder the developer names, and stops before reading anything when that folder is not empty, so a run never mixes with an earlier one's files (W9 step 2). | NFR11; FR8.6; AC8.1.6; functional-spec W9 | A test with a non-empty output folder stops with no file written; a run on the sample archive leaves a copy of the shared library unchanged |
| NFR12.1 | A hymn file the app writes keeps every front-matter key this app does not know, unchanged and in its order, with `schemaVersion: 1`, the lowest version that holds its content, so older and newer apps keep reading it (FR7.9, AC7.2.6). It is UTF-8 with no byte-order mark, with LF line ends, the known keys in a fixed order (`schemaVersion`, `id`, `title`, `language`, `aliases`, `updated`, `updatedBy`), the unknown keys after them, and one newline at the end. | NFR12; FR7.9; contract C6; "Decided without asking" (file format) | A test saves a hymn read with an unknown key and reads the written bytes back through U2's `HymnFile` with the key unchanged and `schemaVersion: 1` |
| NFR12.2 | The service file's new `hymnEdit` key carries no `schemaVersion`; a U4 build ignores and keeps it (contract C9). | NFR12; contract C9; functional-spec "Data the Unit keeps" | A test reads a service with `hymnEdit`, saves and finds it unchanged; the U4 test that keeps unknown keys stands |
| NFR13.1 | Tests are written first for U5's pure rules in `core`: `ShareHymn` (save, add, delete, discard, Use my text on the newer version), `ReloadAllHymns`, the new hymn id rule, and the local hymn edit rules in `ServiceBuilder` (changes, the badge, clearing). `HymnStore`, the `LibrarySync` additions, the screens and the migration tool are tested after the code. The `core` parts count toward its 80% line-coverage floor. | NFR13; team.md Testing Posture; "Decided without asking" (tests) | Code review of the commit order; the build's coverage check |
| NFR13.2 | Network code is tested against fakes, as NFR11.2 lists for `HymnStore`; the `LibrarySync` additions have one success test each and the failed-download test of Reload all hymns (nothing changes). View models are tested without Swing: the successful step and one failure that keeps what was typed. The migration tool is tested on a small sample archive as the bolt plan's Definition of Done lists. No mocking library. | NFR13; team.md; bolt-plan.md B6; Q1 A | The test list holds these tests; a test run with the network blocked passes |
| NFR13.3 | One real PPT made in Google Drive is checked by hand before each release (team.md). | NFR13; team.md; Q1 A | The release check list |
| NFR18.1 | No U5 screen or message says "GitHub", "repo", "commit", "API", "token" or "deck"; the hymn actions are "Save for everyone", "Delete for everyone", "Discard my changes", "Check for updates" and "Reload all hymns". Every U5 string is in the app's resource files. The messages the shared library records ("Update hymn: …", "Add hymn: …", "Delete hymn: …") are seen only by the developer. | NFR18; FR15.7; AC15.4.1, AC15.4.2, AC18.10.1; project.md; Q1 A | A text search of the app's and core's message files finds none of those words |

## Threat considerations

| Risk | Decision |
|---|---|
| The shared-library key reaching a log or support text that an operator emails | Prevented by NFR9.1 and tested |
| Two operators overwriting each other's hymn | The first save wins (NFR11.2); the second sees the conflict and keeps its text |
| A save writing outside `hymns/`, for example over a configuration file, although the key allows it | Prevented by NFR11.1: only ids of lower-case letters, digits and hyphens are written |
| A mistaken delete | Every delete is confirmed first and kept in the library's history, and the developer can restore it (NFR11.4); a service already using the hymn keeps its lyrics |
| A trusted operator saving a bad edit for everyone | Accepted: operators are trusted, and the history keeps every earlier version (NFR11.4) |
| The migration overwriting the shared library | It cannot: it has no key and writes only into its own empty output folder (NFR9.3, NFR11.5) |
| Hymns changed in the legacy app during the 4 trial Sundays | None: the legacy hymn collection cannot be edited, so the migration runs once, before operators first use the new app (Q2) |

## Requirements that do not apply to U5's security

| ID | Why |
|---|---|
| NFR4 | Platforms: U5 adds no system-specific code; the CI runners cover it, and U7 checks each zip. The migration tool runs only on the developer's Mac. |
| NFR14, NFR15, NFR16 | Covered in `tech-stack-decisions.md`. |
| NFR17 | Release safety belongs to U7. |

## Sources

- [Q1 A] The settled secrets, logging, network, keyboard, contrast, wording and migration rules.
- [Q2] The legacy hymn collection is static; the migration runs once, before first use.
- "Decided without asking" in `nfr-requirements-questions.md`: the test split, `HymnStore`'s tests, the log line, time-outs, the written file format.
- [scope] Ids from requirements.md; rules from U5 functional-spec.md; contracts C1, C2, C6, C9, C11.

## Assumptions & Open Questions

None.
