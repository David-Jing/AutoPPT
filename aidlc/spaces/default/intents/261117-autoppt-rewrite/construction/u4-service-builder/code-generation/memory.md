<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations

- 2026-12-25 (Step 1): AutoPPTData change 2 says to replace the reference-titled-passage entry "with its two comment lines above it"; the test copy has three comment lines about that entry, and all three were replaced. The comment text of changes 5 and 8 was wrapped to fit the files' line length, so the test copies, not the spec's wording, are the byte-for-byte reference.
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs

- 2026-12-25 (Step 7): The clean-up runs after the rows are reported Done and before `runEnded`, so the progress dialog shows the rows Done while it runs. An unexpected exception from the cleaner is caught and treated like a failure of that part (one line), so a finished PPT is never reported otherwise. `RunRequest` gained `deleteLastWeeks` as a required fourth field (no 3-argument shortcut, so no caller can forget it). Until Step 18 the slice window builds its request with false on the Swing thread and replaces it with `UserSettings.deleteLastWeeks()` inside the RUN task, off the Swing thread; the UI-thread guard now covers that call. Log lines: `run clean last-week trashed|none|failed`, `run clean leftovers=<n> trashed=<n>`, `run clean leftover(s) failed`; no file name. Chosen under David's standing delegation (technical).

- 2026-12-25 (Step 6): `SlidesCleanerPort`'s two finds now return a new `core` record `DriveFile(fileId, name)` instead of `SlidesFile`, because W7's summary line names last week's file and a `SlidesFile` has no name (and no state or link is known for a listed file). The port is U4-owned (contract-summary ownership rules: U4 adds it), and nothing used it yet; `FakeSlidesCleaner` changed to `withFile(id, name, state)`. Each list reads one page of 100 files, newest first; a file with no name gets an empty name. The Drive file name is never logged (the client logs call, kind and time only). Chosen under David's standing delegation (technical).

- 2026-12-25 (Step 5): `UserSettings` gained `Theme` (LIGHT, DARK) and `WindowBounds` (x, y, width, height, a size above 0) as nested types, and one private `update` that reads, changes and writes the file, also used by `saveName`. A value the app does not understand reads as its default (light, on, no bounds, no suggestions) and is replaced at the next save of that setting. `addSuggestions` puts one run's names at the front in the order given, each stored as typed after trimming; a name already there is moved with the spelling just used. A run with only empty names writes nothing. Chosen under David's standing delegation (technical).

- 2026-12-25 (Step 4): One run at a time (R23) is a static guard in `MakeSlidesRun`, since `RunFactory` makes a new run object for each run. A refused run sends only `runEnded` STOPPED with the existing "Something went wrong. Try Make slides again." and support code `RUN_ALREADY_GOING`; the app cannot reach it (Make slides is off and the dialog blocks while a run goes). A stop by the run's own rule (a missing setting) has support code `SETTING_MISSING` and an empty class name. The exception class is the caught exception's full class name (`autoppt.core.ports.PortFailure` for a port failure). The canonical reference of a row with several pieces is ESV's references joined with "; ", and is set only once every piece is fetched. `RunOutcome` keeps its 4- and 5-argument constructors (no support facts), so the slice window's two outcomes are unchanged. The end line's `seconds` is whole seconds, rounded down; `slides` is 0 unless a PPT was finished. Chosen under David's standing delegation (technical).

- 2026-12-25 (Step 3): A row found before the settings check gets `rowProblem` with no `rowStarted` before it, because no work on it begins; it ends as Problem in the progress dialog either way. Its log line is the usual `run problem` line with `kind=Row` and a code (TYPE_GONE, NAME_MISSING, HYMN_NOT_CHOSEN, PASSAGE_EMPTY). A passage field holding only semicolons and spaces counts as empty, since it has no piece to fetch. Chosen under David's standing delegation (technical).

- 2026-12-25 (Step 2): The Sermon Header is passed to `SimpleSlideLayout` as the row type's `Optional<EditorKind>`, and `Titles` gained `unmeasured(...)` instead of reading the tag; `SlideType` gained `editorKind()` and `isSermonHeader()`. With a pre-U4 slide-types.yaml (editor: header), the Sermon Header is now an ordinary header whose measured title needs titleSmallScale, so the settings check reports one more missing setting; the operator sees the same "A setting is missing" stop the missing names already cause. Chosen under David's standing delegation (technical; no new operator-visible behaviour).

- 2026-12-25: The plan builds the main window's view models and views beside the slice window (Steps 13 to 17) and switches over in one step (Step 18), so every step keeps a full ./gradlew build green and the app starting; the cost is a few steps of code nothing calls yet. Chosen under David's standing delegation (purely technical).
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
