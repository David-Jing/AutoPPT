# Code Summary: u4-service-builder

U4 builds the service builder and the main window. In `core`: `ServiceBuilder`, `ServiceStore`, `ErrorModel`, the `UserSettings` additions, and the completed `MakeSlidesRun` (early Problems, one run at a time, the Trash line, support facts, the time line and the clean-up after a finished run). In `google`: `SlidesCleaner` behind `SlidesCleanerPort`. In `app`: the main window with its slide list and one editor per slide-type editor, the progress, error, Settings, New service, quit, Replace setup file, library download and Link dialogs, and their view models; U2's temporary slice window and U3's developer-only `-Ps2Rows` option are removed. Plan Steps 1 to 18 are built and committed (Step 18 as 0b34950); Step 19 writes this summary, `traceability.json` and `source-manifest.json`. Step 20 (the walk-through and the demo) is the developer's.

## Files created, changed and deleted

The 128 application-source paths are listed in `source-manifest.json` (Changed 2026-12-25, u4-service-builder code-generation, review-01: `FakeLibrarySync` added; Step 20 demo fix: five `google` paths added). By module:

| Module | Created | Changed | Deleted |
|---|---|---|---|
| `core` main | `config/EditorKind`, `errors/ErrorModel`, `model/DriveFile`, `run/SupportFacts`, `service/AddSlideMenu`, `service/HymnCopy`, `service/PassageProblem`, `service/RowSnapshot`, `service/ServiceBuilder`, `service/ServiceLoad`, `service/ServiceSnapshot`, `service/ServiceStore` | `config/Configuration`, `config/SettingsCheck`, `config/SlideType`, `files/AppDataLocation`, `layout/SimpleSlideLayout`, `layout/Titles`, `ports/SlidesCleanerPort`, `run/MakeSlidesRun`, `run/RunOutcome`, `run/RunRequest`, `settings/UserSettings`, `messages.properties` | none |
| `core` tests and fixtures | `EditorKindTest`, `PreU4ConfigurationTest`, `ErrorModelTest`, `ServiceBuilderTest`, `ServiceStoreTest`, the fixed pre-U4 `slide-types.yaml`, `FakeServiceStore`, `FailingPrivateFiles` | `AutoPptDataFilesTest`, `ConfigurationTest`, `SettingsCheckTest`, `SimpleSlideLayoutTest`, `TitlesTest`, `MakeSlidesRunTest`, `UserSettingsTest`, the test copies `slide-types.yaml` and `presets/normal.yaml`, `FakeSlidesCleaner`, `ConfigFiles`, `FakeLibrarySync` (review-01) | none |
| `google` | `SlidesCleaner`, `SlidesCleanerTest` | `PresentationReading`, `SlideWriter`, `SlideWriterTest`, `SlidesFixtures`, `TemplateReaderTest` (Step 20 demo fix) | none |
| `app` main | `dialogs/` (9 classes), `editor/` (22 classes), `error/ErrorViewModel`, `main/MainWindow`, `main/MainWindowViewModel`, `main/RowRenderer`, `main/SlideList`, `main/WindowPlace`, `run/ProgressLines`, `run/ProgressViewModel`, `run/RunFactory`, `run/ToUi`, `settings/SettingsViewModel`, `ui/Dates`, `ui/Desktops`, `ui/Themes` | `AppModule`, `ScreenFlow`, `startup/StartupViewModel`, `wizard/WizardViewModel` (comments), `work/TaskKind`, `messages.properties`, `build.gradle.kts` (commonmark; `-Ps2Rows` removed), `gradle.lockfile` | `slice/SliceWindow`, `slice/SliceViewModel`, `slice/S2Rows`, `slice/RunFactory` (moved to `run/`) |
| `app` tests | `HymnSearchTest`, `ItemsTest`, `LinkAddressTest`, `ScheduleRolesViewModelTest`, `TextMarkersTest`, `TextWarningTest`, `ErrorViewModelTest`, `CloseOrderTest`, `MainWindowViewModelTest`, `WindowPlaceTest`, `ProgressLinesTest`, `ProgressViewModelTest`, `SettingsViewModelTest`, `DatesTest` | `AppModuleTest`, `LoggingTest`, `StartupViewModelTest`, `PortCallsOffUiThreadTest` (rewritten for the main window), `UiThreadGuard` | `slice/SliceViewModelTest` |

## Decisions

David's answers, as recorded in the stage files:

- **Functional Design** (`functional-design/functional-design-questions.md`):
  - Q1 A: the text box shows the Markdown markers as typed, and the buttons write them.
  - Q2 B: the passage field shows no passage text, only the error line ("it only blots the UI, we sometimes pull very long passages").
  - Q3 A: New service asks first, with Cancel the default; Remove acts at once.
  - Q4 A: a saved date that has passed is kept, with the past-date line under it.
  - Q5 A: a run that made no PPT says "⚠ No slides were made. Fix the rows marked Problem, then choose Make slides again." in the stopped-run layout.
  - Q6 A: a hymn row keeps the hymn's id and a copy of its title and lyrics; the copy is used when the hymn has left the library.
  - Q7 A: an unreadable `service.json` starts a new service, and the app says so once; a row whose type is gone stays with its warning. (Changed 2026-12-25, u4-service-builder code-generation, review-01: Q7 A's `service.json.bad` part is replaced by David's review-01 answer below; the file is deleted, not kept.)
  - Q8 A: the first failed save opens the error dialog once, then "⚠ Changes not saved" shows until a save works.
  - Q9 A: a required `numberedItems` on every text-blocks type; the app numbers Supplications' items.
  - Q10 A: a required `name` on every slide type in `slide-types.yaml`; a type without one is a missing setting.
  - Q11 A: Call to Worship and Sermon Passage are two `reference-passage` types, each its own "+ Add slide" entry.
  - Q12 A: the Sermon Header has its own editor value, `sermon-header` (a title and a speaker, no date).
  - Q13 X: Catechism has its own editor value, `catechism`, with one Body box ("There's only 1 catechism per Catechism slide instance, never more than 1"); the preset keeps its this-week and next-week rows.
- **NFR Requirements**: Q1 A (the settled answers are correct); Q2 A (test-first for the pure `core` rules, test-after for files and `app`); Q3 A (contrast checked by hand in both themes, once before U4 is approved and before each release); Q4 A (one log line per run with outcome, rows, slides and seconds); Q5 A (the Link address rule: keep `http://` or `https://`, add `https://` otherwise, refuse spaces with "This isn't a web address.").
- **NFR Design**: Q1 A; Q2 A (the service lives on the Swing thread; saves and runs get a snapshot); Q3 A (one save at a time, then one more); Q4 A (one passage check at a time, the latest text per row waiting); Q5 A (only the main window's view model calls `ServiceBuilder`); Q6 B ("A but let's also have the prompt asking confirmation as mention in B": quitting during a run asks "Slides are being made. Quit anyway?" with Keep making slides the default).
- **Infrastructure Design**: Q1 A and Q2 A (no test opens a window), answered by the orchestrator under David's standing delegation.
- **Code Generation**: the plan was approved ("A. Approve Plan"). After Step 16, David answered the Link question "A": with nothing selected, Link writes `[](address)` as frontend-components says. Recorded in the plan's Decisions section; the code already did this.
- **Code Generation, review-01** (Added 2026-12-25, u4-service-builder code-generation, review-01): David answered the Major finding R-01 with "Yes, drop attempts to recover or save service.json, and start fresh if it cannot be read or is corrupt." `ServiceStore.load()` now deletes a `service.json` that cannot be read or is corrupt when it can, and returns `ServiceLoad.startedFresh()`; the main window starts a new service, says once "Your saved service couldn't be opened, so a new one was started." and saves it, so a file that could not be deleted is overwritten. `service.json.bad` and `AppDataLocation.badServiceFile()` are gone. An unexpected failure while reading `service.json` still opens the `SERVICE_READ_FAILED` error dialog, and the new service is saved there too. When the hymns or settings read throws first, so `service.json` was never read, the window opens a new service with the same error dialog but never writes `service.json` in that session: not at opening, not after an edit, not at the closing save (the window place is still saved); the orchestrator's follow-up decision under David's delegation. David then answered "Yes, show Changes not saved": in such a session the operator's first change brings up the existing bottom-bar line "⚠ Changes not saved", which stays for the session, with no dialog (functional-spec R13). A Check for updates there refreshes the hymn rows without bringing up the line, since it is not the operator's change. Recorded in the plan's Decisions section.

## Key implementation decisions

Technical choices made under David's standing delegation, each recorded step by step in `memory.md`:

- **`SlidesCleanerPort`'s two finds return `DriveFile`** (Step 6), a new `core` record of the file id and its name, not `SlidesFile`. W7's summary line names last week's file, and a `SlidesFile` has no name. The port is U4's own and nothing used it before; `FakeSlidesCleaner` changed with it.
- **One run at a time** (R23) is a static guard in `MakeSlidesRun`, since a run object is made for each run (Step 4).
- **`RunRequest.deleteLastWeeks`** is a required field; the option is read off the Swing thread inside the `RUN` task (Steps 7 and 14).
- **service.json's shape** and the `ServiceLoad` result are as Step 12 records; unknown keys are kept at the top level and in each row.
- **The view models hold every rule; the Swing classes are thin.** The editors read an `EditorView` the main window's view model works out (Step 16). Closing (D3, R31) is `MainWindowViewModel.close(bounds, Closing)`, so it is tested without a window (Step 18).
- **Sign in again after a sign-in stop signs out first** (`MainWindowViewModel.signOutThenSignInAgain`, Step 18), as U2's slice window did.
- **A failed settings save opens the R28 error dialog** (NFR11.1), from Settings and from the name-suggestions save after a finished run (Step 15 fix).
- **The text box warning uses the same CommonMark parser as the layout** (Step 15).
- **Every quit while the main window is open saves first**: the close button, Cmd+Q, Quit on the cover and closing the sign-in-again step (Step 18).
- **A styled placeholder in a table cell is styled in that cell** (Added 2026-12-25, u4-service-builder code-generation, Step 20 demo fix). In David's demo, Make slides stopped on Next Week's Schedule with `SLIDES_WRITE_PLACEHOLDER_NOT_FOUND`: on the real template, `{Date}` sits in a table cell, and `SlideWriter` looked for a styled placeholder (here the date's raised ordinal ending) in shapes only. `PresentationReading` now keeps each table cell's table id, row, column and text (text runs and auto text, counted as for shapes); `SlideWriter` looks in the shapes first, then the table cells, and sends `updateTextStyle`, `updateParagraphStyle` and `createParagraphBullets` on the new table's id with `cellLocation`, the range taken from the cell's text after the replacements. The test template now has `{Date}` in a table cell, as the real one does; the old fixture had it in a shape, which is why the tests passed. The `{Title}` size and the `{Text}` box shift stay shape-only. Only `{Text}` and `{Date}` are styled by the layouts, and only `{Date}` is in a table.

## Test coverage

- Full `./gradlew build --no-daemon --rerun-tasks` in the scratch copy, 2026-12-25, after a sync on its own: passed, every task executed (49 of 49). Spotless, compile, every module's tests, the `core` 80% line floor and the bundled-font check. `./gradlew --stop` ran afterwards.
- Tests: 844, no failures: `core` 553, `app` 163, `google` 71, `library` 31, `esv` 26. After the review's fixes, the full `./gradlew build --no-daemon` passed again with 846: `core` 554 (the two-thread `UserSettings` save), `app` 164 (closing while Settings' own save runs); `LoggingTest`'s typed-text case now runs to FINISHED. `core` line coverage unchanged at 95.5%. After the R-01 fix (Changed 2026-12-25, u4-service-builder code-generation, review-01), the full `./gradlew build --no-daemon` passed with 847: `core` 555 (`ServiceStoreTest`: the corrupt-file case now checks the file is deleted, the older-`.bad` test is removed, and a file that cannot be read and a file that cannot be deleted are added), `app` 164, `google` 71, `library` 31, `esv` 26; `core` lines 2980 of 3120, 95.5%. After the follow-up that leaves a never-read `service.json` untouched, the full build passed with 849: `app` 166 (`MainWindowViewModelTest`: a hymn read failure and a settings read failure each leave the saved service unwritten through opening, an edit and closing), the other modules unchanged; `core` still 95.5%. After David's "Yes, show Changes not saved", the full build passed with 850: `app` 167 (the two read-failure tests now also check that the first edit shows "⚠ Changes not saved" and nothing is written, plus a Check for updates case that does not show it), the other modules unchanged; `core` still 95.5%. After the Step 20 demo fix (a styled placeholder in a table cell), the full build passed with 853: `google` 74 (`SlideWriterTest`: the date's raised ending styled in its table cell, a bullet and its indents in a cell, and a styled placeholder in neither a shape nor a cell failing before anything is sent), the other modules unchanged; `core` still 95.5%.
- `core` line coverage (JaCoCo): 2980 of 3120 lines, 95.5% (floor 80%) (Changed 2026-12-25, u4-service-builder code-generation, review-01: was 2976 of 3116).
- Test-first for `ServiceBuilder`, the new `MakeSlidesRun` rules, `ErrorModel` and the configuration and title checks (Steps 1 to 4 and 7 to 11); test-after for `UserSettings`, `ServiceStore`, `SlidesCleaner` and every `app` class (Steps 5, 6, 12 to 18), as the Testing Contract says. No test opens a window.

## How to run U4's tests

`unit-test-instructions.md` gives the commands. Sync the scratch copy, then from `/Users/david/Documents/AutoPPT-u3-scratch` run `./gradlew build --no-daemon` for the whole build, or one module's tests with `--tests` and the class names. Its class names match the built packages (`ErrorViewModelTest` in `autoppt.app.error`; `LinkAddressTest`, `TextMarkersTest`, `TextWarningTest` and `ScheduleRolesViewModelTest` in `autoppt.app.editor`; corrected after Step 19).

## Tests written but not executed in this stage

- **The screens have not yet been seen in a running window.** No test opens one (Infrastructure Q2 A), and Steps 16 to 18 were built without running the app. Layout, focus, the hymn drop-down's filtering, the theme switch, the dialogs and Cmd+Q on macOS are for the developer's walk-through (Step 20).
- **The contrast check** in the light and dark themes (NFR8.2, Q3 A), by hand.
- **The other two CI platforms:** `.github/workflows/build.yml` builds on Windows and macOS Intel; this stage ran the build on this Mac only.
- **Real services:** the Google, ESV and library clients are tested against fakes and WireMock (team.md). A real PPT is checked by hand before each release.

## Deviations from the plan

- Step 1: AutoPPTData change 2 replaced three comment lines, not two; comment text of changes 5 and 8 was wrapped to the files' line length.
- Step 6: the port's return type changed to `DriveFile` (above).
- Step 13: `FakeServiceStore` gained `loadFails` because the fake is final.
- Step 14: the Sign in again sign-out was left to Step 18 and done there.
- Step 15: the settings-save failure first showed nothing; corrected to open the R28 error dialog after the orchestrator pointed to NFR11.1. `app` now declares commonmark.
- Step 16: `ServiceBuilder.hasTitleField(RowSnapshot)` became public. The lyrics hint "Leave a blank line between parts." is left out while lyrics are read-only.
- Step 17: the quit and download dialogs, which have no title in the design, are titled "AutoPPT".
- Step 18: the log test leaves the passage field out of its check, because NFR9.2 and FR15.4 allow the passage as typed in the log, quoted and cut. The slice's message keys were removed with it.

## AutoPPTData

Nothing under `/Users/david/Documents/AutoPPTData` was edited by this stage. The developer applied "The AutoPPTData changes" of `functional-design/functional-spec.md` in AutoPPTData's commit cd9c777 (before Step 3). Still the developer's before the demo (plan Step 20): the test set of about 5 hymns, if not yet committed (unit-of-work.md U4).
