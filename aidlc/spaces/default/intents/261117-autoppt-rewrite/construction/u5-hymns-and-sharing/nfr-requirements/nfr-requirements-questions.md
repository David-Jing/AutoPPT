# NFR Requirements Questions: u5-hymns-and-sharing

Unit U5 (kind `ui`) adds hymn editing, Save, Add, Delete and Discard for a hymn, the newer-version badge, Reload all hymns, and the one-time hymn migration tool (U5 `functional-spec.md`). For a `ui` Unit this stage writes the performance and security requirements and the tech-stack decisions; scalability, reliability and observability files are for service Units only. Most of U5's non-functional rules are already settled, so Q1 lists them for you to confirm, and Q2 asks the one thing the documents leave open.

## Decided without asking (say if any should change)

- **Tests written first** for U5's pure rules in `core`: `ShareHymn` (save, add, delete and discard, Use my text on the newer version), `ReloadAllHymns`, the new hymn id rule, and the local hymn edit rules in `ServiceBuilder` (changes, the badge, clearing). Tests after the code for `HymnStore`, the `LibrarySync` additions, the screens and the migration tool. The `core` parts count toward its 80% line-coverage floor.
- **`HymnStore`'s tests** run against a fake of the shared library: one successful save, add and delete; the refused key; one server failure; and the two "someone else was first" refusals (a stale save and a hymn file that already exists), because they are the first-save-wins rule the bolt plan's Definition of Done names.
- **What a hymn action logs:** one line per save, add, delete and reload, with the action, the hymn id, how it ended and the seconds it took. Never the lyrics, the title as typed in New hymn, or the operator's name.
- **A save or delete that runs out of time** (the 30-second limit) shows "⚠ Couldn't save the hymn for everyone. Your text is kept." (or the delete's line) like any other failure, and is not retried. If it went through after all, the next save is refused with "Someone else saved this hymn first", and Check for updates then shows the operator's own text as the newer version, so Use my text on the newer version or Discard my changes settles it.
- **The migration tool's libraries:** Apache POI to read the PPTs and the SQLite JDBC driver to read `HymnDatabase.db`, both free (Apache 2.0). They sit in a developer-only part of the build that only `migrateHymns` uses, so they are not in the app zip and add nothing to its size or its licence list.
- **The migration has no time target.** It prints one line per Sunday folder while it runs.
- **Hymn files the app writes** are UTF-8 with no byte-order mark, with plain line ends (LF), the front matter in a fixed key order, and one newline at the end.

## Q1. What your documents already answer

1. **Stack.** Java 21, Swing with FlatLaf (Light and Dark), Guice 7 with constructor injection only, Jackson for the service file and the hymn front matter, and the JDK's HTTP client for the shared library, as U2's `LibrarySync` uses. The app itself adds no new library. Source: team.md Code Style; U2 and U4 `tech-stack-decisions.md`; contract C11.
2. **Tests.** JUnit Jupiter 6 and AssertJ; hand-written fakes in `testFixtures`, no mocking library; each network adapter has one successful request, its main key failure and one representative service failure; view models are tested without Swing (the successful step and one failure that keeps what was typed); the 80% line-coverage floor is on `core` only; one real PPT is checked by hand before each release. Source: team.md Testing Posture; NFR13.
3. **Speed.** No time targets. Save, add, delete, Reload all hymns and the migration never run on the Swing thread, and the screen always shows that work is going on (the action line, or Reload's progress bar). Each save, add or delete has a 30-second limit; Reload all hymns is the full download, with U2's limits (connect 10 s, each request 5 minutes) and a progress bar; the library holds up to 500 hymns. Source: NFR2, NFR3; `HymnStorePort`; contract C1; U5 functional-spec R11, W8.
4. **Secrets.** The shared-library key stays in `secrets.json` and never reaches the log or the support details. The key can write anything in AutoPPTData, but the app only ever writes, adds or deletes files under `hymns/`. Every save and delete is kept in the shared library's history, so the developer can restore a hymn. Source: NFR9; project.md Forbidden; high-level-design.md §10 (the library key); FR7.7.
5. **What is logged.** Structure and keys only, the U3 and U4 rule: never lyrics and never text a person typed. Source: U3 and U4 `nfr-requirements` (NFR9.2).
6. **Network.** U5 adds no new destination: save, add and delete go to the shared library's file service, and Reload all hymns uses the same archive download as start-up. Source: NFR10; contract C11.
7. **Keyboard and contrast.** Every U5 screen works by keyboard alone; the 4.5:1 contrast of U5's new lines (the mark, the badge, the action line, the delete hint) is checked by hand in both themes with a free contrast checker, before U5 is approved and before each release, as for U4. Source: NFR8; U4 `nfr-requirements-questions.md` Q3 A.
8. **Plain words.** No screen says "GitHub", "repo", "commit", "API", "token" or "deck". Source: FR15.7; NFR18; project.md.
9. **The migration tool** runs only on your Mac, needs no key and no connection, and never writes to the shared library; you review its files and commit them by hand. Source: FR8.1, FR8.6.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Product owner] When is the migration run, given the legacy app stays in use for 4 Sundays?

The legacy app stays usable until operators have made slides with the new app on 4 consecutive Sundays (team.md Deployment). The legacy app keeps its hymns in its own database on Google Drive, and the new app keeps them in AutoPPTData, so a hymn changed in one does not reach the other. The migration reads the archive of past PPTs once and makes the first shared library (FR8.1). Nothing says when it runs, or what happens to hymns changed in the legacy app during those 4 Sundays.

A. Run the migration once, just before operators first use the new app. From then on hymns are added and changed in the new app only; operators are told not to edit hymns in the legacy app, which is kept only to make slides if the new one fails. (Recommended: one place for hymns from the first day, and nothing to merge.)
B. As A, and run the migration again at the end of the 4 Sundays into a fresh folder. You compare its report with the shared library by hand and add any hymn that only the legacy app's PPTs have.
C. Operators may edit hymns in either app during the 4 Sundays, and you copy changes from one to the other by hand.
X. Other (please specify)

[Answer]: X. It doesn't matter what happens to the legacy app, users can't edit the hymn DB anyways, so the collection is static

## Consolidated Summary Confirmation

- Q1 (A): all nine settled points stand: the stack (Java 21, Swing with FlatLaf Light and Dark, Guice 7 constructor injection, Jackson, the JDK's HTTP client; the app adds no new library); the test tools (JUnit Jupiter 6, AssertJ, hand-written fakes, one success, key failure and service failure per network adapter, view models tested without Swing, 80% line coverage on `core` only, one real PPT checked by hand before each release); no time targets, slow work off the Swing thread with visible progress, a 30-second limit per save, add or delete, and Reload all hymns as the full download with U2's limits; the shared-library key stays in `secrets.json`, never in the log or support details, and the app writes only under `hymns/`, with every change kept in the library's history; structure and keys only in the log, never lyrics or typed text; no new network destination; keyboard use and the 4.5:1 contrast of U5's new lines checked by hand in both themes, before U5 is approved and before each release; plain words on every screen; the migration tool runs only on your Mac, with no key and no connection, and never writes to the shared library.
- Q2 (Other, in your words: "It doesn't matter what happens to the legacy app, users can't edit the hymn DB anyways, so the collection is static"): the legacy hymn collection never changes, so the migration runs once, before operators first use the new app. Operators get no instruction about the legacy app's hymns, and there is no second run. From then on hymns change only in the new app.
- The "Decided without asking" list at the top of this file stands as written: test-first for U5's pure rules in `core`; `HymnStore` tested against a fake, including both first-save-wins refusals; one log line per hymn action with no lyrics, typed title or name; a timed-out save or delete fails like any other failure, with no retry; Apache POI and the SQLite JDBC driver only in the developer-only part of the build used by `migrateHymns`, not in the app zip; no time target for the migration, with one line per Sunday folder; hymn files written as UTF-8 with no byte-order mark, LF line ends and a fixed front-matter key order.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
