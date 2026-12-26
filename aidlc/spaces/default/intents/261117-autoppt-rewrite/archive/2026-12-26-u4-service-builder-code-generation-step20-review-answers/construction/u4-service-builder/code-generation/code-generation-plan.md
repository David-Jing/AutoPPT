# Code Generation Plan: u4-service-builder

## Summary

- Builds: the service builder (`ServiceBuilder`, `ServiceStore`, `ErrorModel`, the `UserSettings` additions), the completed Make slides run (early Problems, the Trash line, support facts, the time line, clean-up through the new `SlidesCleaner`), the main window with its editors, the progress, error, Settings and confirmation dialogs, and the U3 code changes the U4 functional spec lists (the Sermon Header by its editor, `name`, `numberedItems`, the two passage types); it removes the temporary slice window and `-Ps2Rows`
- Touches: `core/src/main/java/autoppt/core/` (`config/`, `layout/`, `run/`, `settings/`, new `service/` and `errors/`), `core/src/test/resources/autopptdata/config/` (the test copies) and a new fixed pre-U4 copy, `google/src/main/java/autoppt/google/SlidesCleaner.java`, `app/src/main/java/autoppt/app/` (`AppModule`, `ScreenFlow`, `work/TaskKind`, new `main/`, `editors/`, `run/`, `dialogs/`, `settings/`; `slice/` removed), `app/build.gradle.kts`, both `messages.properties`, and their tests
- Tests: about 150 new or changed JUnit tests (5 to 8 per component), test-first for `ServiceBuilder`, the new `MakeSlidesRun` rules, `ErrorModel` and the pure configuration and title checks in `core`; test-after for `ServiceStore`, `UserSettings`, `SlidesCleaner` (WireMock) and the `app` view models (headless, no window)

Unit U4 `u4-service-builder` (kind `ui`). Application code goes to the workspace root, `/Users/david/Documents/AutoPPT`. The existing `.gitignore`, `AGENTS.md` and `README.md` are the developer's and are not changed. Nothing under `/Users/david/Documents/AutoPPTData` is edited: the changes in `functional-spec.md` ("The AutoPPTData changes") are the developer's to apply, and this build changes only the test copies in `core/src/test/resources/autopptdata/config/`. No secret file is read. Gradle runs only in the scratch copy `/Users/david/Documents/AutoPPT-u3-scratch` (`unit-test-instructions.md`).

**Each step stands on its own.** Every step below leaves the project compiling, formatted and green under the full `./gradlew build` (compile, Spotless, every module's tests, the 80% line floor on `core`, the lock and font checks), so the orchestrator can check, build and commit it before the next step starts. A step's tests are written in the same step as its code. New code that nothing calls yet (the view models and views of Steps 13 to 17) is allowed; the switch from the slice window to the main window is one step (Step 18), so the app keeps starting at every step.

**Running the app between steps.** From Step 1 the app reads `name` and `numberedItems`, and from Step 2 it finds the Sermon Header by `editor: sermon-header`. Until the developer has applied "The AutoPPTData changes" to AutoPPTData, a Make slides run from the app stops with "A setting is missing from the shared library. Ask the developer." The U3 build keeps working with the changed files (functional-spec), so they can be applied before Step 1. From Step 7, a Make slides run from the temporary slice window also runs the clean-up of W7, with "Delete last week's slides when I make new ones" on, its default.

Inputs: `unit-of-work.md` (U4), `functional-spec.md` (W1 to W9, SM1 to SM4, R1 to R31, "The AutoPPTData changes") and `frontend-components.md` (Functional Design), `performance-requirements.md`, `security-requirements.md` and `tech-stack-decisions.md` (NFR Requirements), `performance-design.md` (D1 to D8), `security-design.md` (S1 to S8) and `logical-components.md` (NFR Design), `infrastructure-specification.md` and `cicd-pipeline.md` (Infrastructure Design), `contract-summary.md` (C1 to C3, C5, C7, C9, C11), `components.md`, `requirements.md`, `unit-of-work-story-map.md`, `stories.md`, and the Testing Contract below.

## Testing Contract

```json
{
  "version": 1,
  "methodology": "custom",
  "source": "team",
  "ordering": "Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: custom\n- **Methodology evidence**: the interview (Q3) chose test-first (TDD) for the paginator and other pure logic, and test-after for the rest, so no single methodology fits.\n- These test and style practices apply to the AutoPPT repository only. The AutoPPTData repository holds only hymn Markdown and YAML config, with no code.\n- \"core\" is the Gradle module named in the design document, section 9 (the modules are core, google, esv, library and app). It holds the pure layout and pagination logic.\n- **Ordering**: Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.\n- We enforce an 80% line-coverage floor on the `core` module only (layout, pagination and other pure logic), checked in the automated build before merge. There is no coverage floor on the Swing UI or on the Google, ESV and shared-library adapters.\n- Network clients (Google, GitHub, ESV) are tested against fakes. The real services are used only in the spikes and the manual check.\n- Before each release we manually check one real PPT built in Google Drive."
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "custom",
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
      "Custom ordering - Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.",
      "Implementation and tests - preserve that exact ordering; do not convert it to layer-local TDD.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:ecc79e9afa1d2c0e831efbc8c0355a85c55b36410d589d97d21b7a327b167aee",
  "contract_sha256": "sha256:743ada8f045164912af94d18137bf9edf047d04eb96b9f980cbbe33694817c73"
}
```

Applied here (U4 NFR Requirements Q2 A): test-first (a failing test, then the code, then tidying while green) for `ServiceBuilder`, the new `MakeSlidesRun` rules, `ErrorModel` and the pure checks they lean on (`SlideType`, `SettingsCheck`, `EditorKind`, `Titles`, `SimpleSlideLayout`): Steps 1 to 4 and 7 to 11. Implement then test for `UserSettings` and `ServiceStore` (Steps 5 and 12), `SlidesCleaner` (Step 6) and everything in `app` (Steps 13 to 18). The runner is already in place (JUnit Jupiter through Gradle in every module, U2); the first test-first run is the exact command in `unit-test-instructions.md`, and no runner bootstrap step is needed. Standard strategy: 5 to 8 tests per component, unit tests plus integration tests at the key boundaries (the run against the port fakes in `MakeSlidesRunTest`, `SlidesCleaner` against recorded Drive requests, and the main window's view model against the fakes). The 80% line floor on `core` stays as it is. No test opens a window (`cicd-pipeline.md`, Q2 A). The project's existing patterns are reused: records with checks in the compact constructor, enums with `Optional<...> of(String)` like `LayoutKind`, Guice constructor injection, `BackgroundWork` tasks with results posted to the Swing thread, hand-written fakes in `testFixtures`, and no registries, listeners on `ServiceBuilder`, or mocking library.

## Decisions

(Added 2026-12-25, u4-service-builder code-generation, Step 17.)

- **Link with nothing selected** (asked after Step 16): the question was whether the Link button, with nothing selected, (A) writes `[](address)` as frontend-components TextEditor says, (B) uses the address as the words, or (C) is off until words are selected. David answered "A". With nothing selected, Link writes `[](address)`; `TextMarkers.link` already does this, so no code changed.
- **An unreadable service file** (asked after review-01's Major finding R-01; added 2026-12-25, u4-service-builder code-generation, review-01): the question was what to do when `service.json` can be neither read nor moved to `service.json.bad`: (A) try the move again and else treat the next save as failed, (B) never save that session, or (C) keep the code as it was. David answered: "Yes, drop attempts to recover or save service.json, and start fresh if it cannot be read or is corrupt." Confirmed meaning: there is no `service.json.bad` and no rename. When `service.json` cannot be read or is corrupt, `ServiceStore` deletes it if it can, the app starts a new service from the default slide list and says once "Your saved service couldn't be opened, so a new one was started.", and when the file cannot be deleted the next save overwrites it. This replaces the `service.json.bad` part of Functional Design Q7 A; Q7 A's rule for a row whose slide type is gone stays.
- **A hymn or settings read failure at opening** (added 2026-12-25, u4-service-builder code-generation, review-01; the orchestrator's decision under David's delegation, accepting the conductor's recommendation): the error-dialog path saves the new service only when `service.json` itself failed to read. When the hymns or settings read throws, so `service.json` was never read, a good `service.json` is never overwritten in that session: not at opening, after an edit, or at the closing save. The window place is still saved, and no new message is shown.
- **Changes typed after a hymn or settings read failure** (asked after the follow-up above; added 2026-12-25, u4-service-builder code-generation, review-01): the question was whether the bottom bar should show the existing line "⚠ Changes not saved" after the first change in such a session, since those changes are never written. David answered: "Yes, show Changes not saved". After the operator's first change in a session where `service.json` was never read, the bottom bar shows "⚠ Changes not saved" and keeps it for the rest of that session; there is no new wording and no dialog, and `service.json` is still never written. The normal save-failure behaviour (R13) is unchanged.
- **Step 20 walk-through feedback** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback). David wrote, word for word: "- Remove the feature to trigger make slide from "Enter", there should be no hotkey to trigger slide generation. Slide generation should be an explicit action - Top left date textbox and left slide ordering window should have the box to expand to the text width, I don't want to move the window left or right to see the full content (remove left and right scrolling). - I don't see Bible Verse Memorization in the add-slide dropdown - I want to be avalaible CTRL-Z whenever possible (undoing slide delete, text insert, etc.)". The orchestrator settled the details:
  1. Make slides is no longer the main window's default button and has no keyboard shortcut or mnemonic; only a click, or Space on the focused button, starts it.
  2. The date field is as wide as its widest text ("Sunday 22 Nov 2026" with the widest day name, day and month), and the slide list is as wide as its longest row name plus its summary, with no horizontal scroll bar; a name is cut with "…" only when it is longer than the list can ever be at the smallest window size. Vertical scrolling stays.
  3. Two new slide types, config only, following the Prayer of Confession precedent: `bible-verse-memorization` ("Bible Verse Memorization", default title "BIBLE VERSE MEMORIZATION") and `bible-verse-memorization-next-week` ("Bible Verse Memorization (Next Week)", default title "BIBLE VERSE MEMORIZATION (NEXT WEEK)"), both on `autoppt:title-text 2`, laid out and edited as a passage, `titleMaxLength` 40, `titleSmallScale` 0.8; the two default-slide-list rows use them. The orchestrator applies the AutoPPTData lines.
  4. Undo with the platform's shortcut (Cmd+Z on macOS, Ctrl+Z on Windows) and redo (Cmd+Shift+Z, Ctrl+Y): in a focused text field it undoes typing in that field; anywhere else it undoes the last change to the service as a whole (add, remove, move, drag and drop, New service, choosing a hymn, the date). Up to 50 steps, cleared when the app closes; an undone change is saved like any other change.
- **Step 20 walk-through feedback 2** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2). David wrote, word for word: "Can we also left align the top-left date and move the greeting (e.g., "Hi David") to the bottom right in the tool bar, right aligned. Do add a "!" at the end. For the icons, can we use the emoji/color variants of them like ⚠️, ✅, ❌", and, after the options were explained, "Use the simpler fix. Make sure the date text is also left aligned. Let's go with A for color icon image". The orchestrator settled the details:
  1. Undoing a hymn pick, the simpler fix: choosing a hymn clears the hymn search field's own undo history, so the next Cmd+Z or Ctrl+Z undoes the pick.
  2. The date field sits at the top left, and its text is left aligned inside the field.
  3. The greeting moves from the top bar to the right end of the bottom bar, right aligned, and reads "Hi [name]!".
  4. Option A: colour icon images instead of the text symbols wherever the app's screens show a status symbol: a warning as an amber triangle, done or success as a green tick, a problem or failure as a red cross, the same on macOS and Windows and in both themes, each with an accessible description (Warning, Done, Problem). The log, the support details and any copied text keep their plain words or symbols.
- **Step 20 walk-through feedback 3** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). David said "Slide generation works", and wrote, word for word: "- Make the date text in the top-left date textbox left-aligned - Make the slide name should be independent of the title specified, ensure slide name is title case only. For example, "BIBLE VERSE MEMORIZATION" should be "Bible Verse Memorization" and should not change when I specify "BIBLE VERSE MEMORIZATION Q&A #25". Let's be consistent on the configuration formatting, we should use a right aligned text to indicate configuration instead of having mixed usage like "Hymn: Away in Manager" - Let's not use "=" but use ✅ (or similar) to indicate a slide is configured correctly for the slide list on the left. - Let's actually combine sermon header and sermon passage into one slide type. If no passage is selected, we can skip generating the sermon passage slides - Catechism slides should be generated in autoppt:title-text 2 - Call to Worship should be generated in autoppt:title-text 4 - Sermon Passage should be generated in autoppt:title-text 4 - There is a mistake in my Offering template where I set text to font 45, I have now updated it to 34". The orchestrator settled the details:
  1. The date text is left aligned on screen and stays so after a theme change (FlatLaf's `Spinner.editorAlignment` set to leading).
  2. A slide-list row shows at its left the slide type's `name` from `slide-types.yaml`, never the typed title, and at its right, right aligned, the row's main setting: a passage row its passage as typed, a hymn row the hymn's title, a text-blocks row its item count "(5)", a Catechism or header row its typed title, the Sermon row its sermon title, Chinese Monthly Scripture "✎"; nothing for static and schedule rows. "Hymn: [title]" and "Hymn: (none chosen)" go; a hymn row with no hymn shows only its warning. A row whose type is gone is named "Slide no longer available". The editor's heading is the type's name too.
  3. The slide list's `≡` mark becomes the green Done icon when the row has no warning; the amber Warning icon stays for a row with a warning; the accessible words stay. The words Warning, Done and Problem move from `StatusIcon` into `messages.properties` (`status.warning`, `status.done`, `status.problem`).
  4. One slide type `sermon` (name "Sermon", editor `sermon`: a title, a speaker and a passage) replaces `sermon-header` and `sermon-passage`. It makes the Sermon Header slide on its `tag`, `autoppt:title-text 13` (the title in capitals at the template size, the speaker, no date, as today), then the reference-titled passage slides on its new `passageTag`, `autoppt:title-text 4` (each chapter's slides titled with its reference, no reference line, as the old `sermon-passage`). An empty passage field makes no passage slides and is neither a Problem nor a warning. `passageTag` is required for the `sermon` editor only, and checked by `SettingsCheck` like `tag`. The layout kind is `sermon`. The type has `titleMaxLength: 120` for the sermon title and `titleSmallScale: 0.8`, used only by the passage slides' reference titles (the sermon title is never made smaller). The default slide list has one `sermon` row in place of the two. A service saved earlier keeps its `sermon-header` and `sermon-passage` rows as rows whose type is gone (R6), as with the earlier reference-titled-passage change; New service brings the new row.
  5. `catechism` moves to `autoppt:title-text 2` and `call-to-worship` to `autoppt:title-text 4`; the Sermon's passage slides use `autoppt:title-text 4`. The orchestrator applies the AutoPPTData lines.
  6. The Offering text size: David changed it to 34 pt in the Google Slides template. The app reads sizes from the template, so nothing changes here.
  The progress dialog's row names are left as they are until David answers whether they follow the slide list.
- **Step 20 walk-through feedback 4** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4). David wrote, word for word: "Also move "Check for updates" into Settings. Let's actually remove the "Hi <name>!" greeting altogether and move Signed in with Google onto the right side, let's add a small 🟢 (green dot, so "🟢 Signed in with Google") or something to indicate status, we can use other color dots to indicate failures/errors like". His message ends there. The orchestrator settled the rest:
  1. Check for updates becomes a button in the Settings dialog, and its results (up to date, new hymns, failures) show in Settings next to it. It leaves the bottom bar. The start-up note "Couldn't check for hymn updates" stays in the bottom bar. Technical details (the conductor's): the check still runs in the main window's view model, which matches the hymn rows again and saves as before; Settings shows its line and turns the button off while it runs; the full-download dialog opens over Settings; a check still running when Settings closes finishes in the background, and Settings shows its line when opened again.
  2. The greeting goes, from the bottom bar and from `messages.properties` (`main.greeting`). The user's name stays in Settings, where hymn saves use it later.
  3. The bottom bar's right end shows a small painted colour dot and a line: a green dot and "Signed in with Google" when signed in; an amber dot and "No internet connection" while the connection monitor reports the connection lost; a red dot and "Sign in again needed" after a run stopped because sign-in expired, until signing in again works. While the connection is lost the amber dot wins; when it returns, the red dot shows again if sign-in is still needed. Each dot has an accessible word in `messages.properties`. The bottom bar's other note stays at the left.
- **Step 20 walk-through feedback 5** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). David answered the seven open questions from feedback 3 and 4 and added one rule, word for word: "All 7 as you recommended. For announcements (and supplication if not already), each entry/item should be put on a new slide, I see that in announcements that 2 items are put into 1 slide". Option A of each question, as settled by the orchestrator:
  1. The progress dialog and the support text name rows as the slide list does: the type's name, with the row's main setting beside it where the dialog has room.
  2. A `monthly-scripture` slide type, config only, following the Bible Verse Memorization precedent: name "Monthly Scripture", default title "MONTHLY SCRIPTURE", on `autoppt:title-text 2`, laid out and edited as a passage, `titleMaxLength` 40, `titleSmallScale` 0.8. The default slide list's Monthly Scripture row uses it.
  3. The slide list's green tick keeps its meaning: nothing will stop Make slides for that row.
  4. A Spiritual Wisdom row shows the quote's source at the right of the slide list.
  5. A Check for updates in Settings that works clears the start-up note "Couldn't check for hymn updates" from the bottom bar.
  6. The empty hymn picker says "No hymns yet. Open Settings and choose Check for updates."
  7. "Hymns are up to date." stays the one success line.
  The new rule: for every type whose editor is `text-blocks` (Announcements and Supplications), each item starts its own slide, and an item never shares a slide with another item. An item too tall for one slide still splits at paragraphs, then at sentences, as now, and its later slides keep its title. Supplications' numbering still counts 1, 2, 3 across slides. This changes U3's `TextBlockLayout`. Catechism and Spiritual Wisdom are unchanged. It is the text-blocks behaviour, not a slide-type setting, unless a setting adds no complexity.
  After the build, the orchestrator kept the conductor's recommendation for Announcements: a number the operator types at the start of each item is no longer continued across items, since each item is its own slide.
- **Step 20 walk-through feedback 6** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8). David wrote, word for word: "Also, on the left slide list, never truncate the slide name (left), but truncate the input/config (right)". Settled: in the slide list the row's name is always shown in full; when a row is too narrow, only the setting at the right is cut with "…". The list's width rule from Step 20 feedback 1 stays (its widest row, from 320 to 450 pixels).
- **Step 20 walk-through feedback 7** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8). David wrote, word for word: "Let's also add in default values; keep all existing default title with title case, but translate them to all caps when put into slides. Sunday Service Header Title: "Sunday Service". Worship Header Title: "Worship". Also, for Next Week's Schedule, do not use a dropdown for the inputs, use a simple raw text input". Settled:
  1. Every `defaultTitle` in `slide-types.yaml` and every `title` in `presets/normal.yaml` is written in title case (for example "Bible Verse Memorization", "Bible Verse Memorization (Next Week)", "Monthly Scripture", "Spiritual Wisdom and Profound Sayings"); "Catechism (this week)" stays as it is, and Chinese Monthly Scripture's Chinese title is unchanged. The slides still show every title in capitals.
  2. `sunday-service-header` gets `defaultTitle: "Sunday Service"` and `worship-header` gets `defaultTitle: "Worship"`.
  3. The Next Week's Schedule editor has one plain text field per role in place of the drop-down. The name-suggestions feature (R27: the suggestions in `UserSettings`, their save after a run, the suggestions in `ScheduleRolesViewModel`) is removed, since nothing shows them any more.
- **Step 20 walk-through feedback 8** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8). David wrote, word for word: "As well, let's have some visual separation in the left slide order box, slide name keep their current format, but the right input/config values should be slightly gray (note consideration with light/dark modes)". Settled: the setting at the right of a slide-list row is drawn in a muted grey taken from the FlatLaf theme, correct in the light and dark themes, with at least 4.5:1 contrast on the list's background; on a selected row both texts use the selection's text colour. The row's name keeps its look. After the build, David answered the dark-theme question: "The current grey looks good, leave it (A)."
- **Step 20 walk-through feedback 9** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). David wrote, word for word: "- Extend max title length by another 10 character or so, I cannot enter "THE WESTMINSTER SHORTER CATECHISM Q&A #85", also truncate the entered title in the left slide ordering (right aligned text) earlier, keep only ~20 characters and then add "..." - Add an accent color to the "Make Slide" button background to make it stand out more - Catechism and Spiritual Wisdom and Profound Sayings slides should show "!" if body is empty - Sermon slide should show "!" if title and speaker is missing (as previously mentioned, if passage is empty, do not generate sermon passage slides) - Announcements should show "!" if there are 0 announcements - Next Week Schedule should show "!" if all roles are empty". The orchestrator settled the details:
  1. Every `titleMaxLength` of 40 in `slide-types.yaml` becomes 50; the Sermon stays at 120. In the slide list, the setting at the right is cut to 20 characters plus "…", as well as fitting the row's width.
  2. Make slides has the FlatLaf accent colour as its background, with a readable text colour (at least 4.5:1), correct in the light and dark themes. It is still not a default button.
  3. New row warnings, shown like the others (the amber icon in the list and a warning line in the editor), each in plain words in `messages.properties`: a Catechism with an empty body, "Type the catechism."; a Spiritual Wisdom row with an empty quote, "Type the quote."; a Sermon with an empty title or an empty speaker, "Type the sermon title and speaker." (an empty passage stays fine and makes no passage slides); Announcements and Supplications with no item that has text, "Add at least one item."; Next Week's Schedule with every role empty, "Type at least one name.". Like every other row warning, these rows are a Problem at Make slides (all or nothing), and the green tick shows only when no warning applies.
- **Step 20 walk-through feedback 10** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). David wrote, word for word: "Let's add supplication to the default list of slides, placing it right after Spiritual Wisdom. I also backtrack what I said earlier, both Announcements and Supplication can show ✅ if empty. If either is empty, do not generate the respective slides (no empty slides)". Settled: `presets/normal.yaml` gets a `supplications` row right after the `spiritual-wisdom` row. An Announcements or Supplications row with no item that has text has no warning (feedback 9's "Add at least one item." goes), shows the green tick, and makes no slides at all; the run reports such a row as Done with no slides, not a Problem and not Skipped. The other feedback 9 warnings stay.
- **Step 20 walk-through feedback 11** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). David wrote, word for word: "A bulk add feature for announcements and supplications? I imagine a button besides the Add item window, where it opens a text box window where user can paste in all the announcements at once, we split them based on "/n/n" (add a note about the splitting above this text window. - Disable Make slides button as long as there's a "!" state - If easy to implement, dark mode in startup window. Currently, it is the light mode window always". Settled:
  1. In the Announcements and Supplications editor, a button "Paste several…" beside "+ Add item" opens a small dialog titled "Paste several items", with the note "Leave a blank line between items. Each part becomes its own item." above a multi-line text box, and Add and Cancel buttons (Escape cancels). Add splits the pasted text at blank lines (one or more empty or whitespace-only lines), trims each part, drops empty parts, keeps single line breaks inside a part, and appends the parts as new items after the existing ones. The whole paste is one undo step, and nothing is added when no part has text.
  2. Make slides is off while any row shows a warning (the amber state), as well as in the existing cases. While it is off for that reason, its tooltip says "Fix the rows marked ⚠ first."
  3. The start-up screen and the first-start wizard use the saved theme: the theme is read from `settings.json` (a small local read, allowed before the first window) and applied before the first window shows; light when nothing is saved.
- **Step 20 walk-through feedback 12** (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). After feedback 10-11 the developer was asked four questions, each with a recommendation. David answered, word for word: "Let's ahead with your recommendations". Settled:
  1. Nothing to make: while the service has rows but none of them has anything to make (for example only empty Announcements or Supplications rows), Make slides is off, and its tooltip says "Add something to make first." If a run still starts with nothing to make, it makes no PPT: it copies no template, moves nothing to the Trash (no clean-up of last week's PPT), opens nothing, and the progress dialog says "Nothing to make: every row is empty."
  2. Try again stays as it is: when a row warns after a stopped run, Try again starts no run, and the row's ⚠ and Make slides' tooltip say why.
  3. Numbered items: a Supplications item with no text is skipped when the items are numbered, so the numbers always start at 1 and have no gaps. The editor keeps the empty box as it is.
  4. The Paste several items dialog: Add with an empty box just closes the dialog and adds nothing; Tab in the box moves to the buttons (Shift+Tab back), so a tab is never typed; the dialog is 480 by 360; when the dialog closes, by Add, Cancel or Escape, the focus goes back to the "Paste several…" button.
- **Step 20 review fixes** (added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). David asked for a code review of every Step 20 feedback change (fb7098a to effe16c). Four reviewers found no merge blockers. The orchestrator checked their findings and, under David's delegation, asked for all of them to be fixed now, since each is technical or follows one of his decisions. Each fix has a test that fails before it, written first where it can run headless:
  1. Undo: a typing run in `UndoHistory` ends when the selected row changes or another field gets the focus, so typing on two visits is never one undo step.
  2. Undo: passage check results stay tied to their row and its text, so New service and a passage change no longer throw them away, and undoing New service brings a row's warning back.
  3. Undo: a schedule name typed and then deleted removes its key, so no undo step is left that changes nothing visible.
  4. Undo: the date field's text, the link address field and the wizard's name field get field undo; a date changed with the arrows is still undone by the window.
  5. The hymn picker keeps its search field's listeners and undo after a theme switch, and its list is filled again after Check for updates, so "No hymns yet" goes when hymns arrive.
  6. After a theme switch in Settings, the connection cover, the cached editors and the library download dialog take the new theme before they show.
  7. Make slides shows a clear focus ring in the light and dark themes.
  8. The bottom-bar note stays on one line, is cut with "…" when it does not fit, and has its full text in its tooltip.
  9. In the progress dialog, the text of Waiting and In progress rows lines up with the text of Done and Problem rows.
  10. The connection cover can be used while Settings is open, for example during Check for updates.
  11. Paste several: a line of only spaces, including no-break and other Unicode spaces, counts as blank when splitting, and those spaces are stripped.
  12. Paste several: Tab from the box goes to Add first.
  13. A numbered item that starts with a list, a quote or a heading keeps its number, written before the item's first block.
  14. An item with no visible text (for example only `---` or only markup) counts as empty everywhere: no slide, no number, not counted.
  15. The schedule's every-name-empty warning looks at the template's current roles, not at names saved for roles that are gone.
  16. The slide list's item count counts only items with text.
  17. to 19. Tests made able to fail, and new tests: the sermon editor's `passageTag` need, the zero indexes the real Slides API leaves out, and the main window's and slide list's setup, built in static methods so they can be checked headless.
  20. Closing while a save finishes: the final save always waits for the running save and runs once.
  21. Unused code is removed.
  22. The `.class` files left by a type check inside the source folders are deleted.

## Steps

### Step 1: Slide-type `name` and `numberedItems`, and the test copies, test-first (Q9 A, Q10 A, Q11 A, Q13; FR9.3, FR13.3; C5, C7; R11, R15; S4; NFR12.2; US4.1, US9.1; AC4.1.1)

- [x] Before any change, copy today's `core/src/test/resources/autopptdata/config/slide-types.yaml` unchanged to `core/src/test/resources/autopptdata-pre-u4/config/slide-types.yaml`, the fixed pre-U4 copy that is never updated (NFR12.2).
- [x] Tests first: `SlideType` gains `Optional<String> name` and `Optional<Boolean> numberedItems` (both optional when read, C5); `Configuration` reads them; `SettingsCheck` reports a missing `name` for every type in the service, a missing `numberedItems` for a type whose `editor` is `text-blocks` and nowhere else, and never fails the load (FR13.3a, S4). New `autoppt.core.config.PreU4ConfigurationTest`: the pre-U4 copy loads, every type has no `name`, and the check reports the missing names. Changed `ConfigurationTest`, `SettingsCheckTest` and `AutoPptDataFilesTest`.
- [x] Then the code, and the test copies of `slide-types.yaml` and `presets/normal.yaml` take changes 1 to 8 of "The AutoPPTData changes", word for word, so each is byte-identical to AutoPPTData once the developer applies them. Tests that named `reference-titled-passage` (`AutoPptDataFilesTest`, `MakeSlidesRunTest`, the `ConfigFiles` fixture) use `call-to-worship` or `sermon-passage`. About 8 new tests.

### Step 2: `EditorKind` and the Sermon Header by its editor, test-first (Q12 A, Q13; FR4.3, FR9.4; R10; US4.2, US9.4; AC4.2.3)

- [x] Tests first: new `autoppt.core.config.EditorKind` enum, like `LayoutKind`: `PASSAGE`, `REFERENCE_PASSAGE`, `HYMN`, `TEXT_BLOCKS`, `CATECHISM`, `QUOTE`, `SCHEDULE`, `HEADER`, `SERMON_HEADER`, `TITLE_ONLY`, `STATIC`, with `Optional<EditorKind> of(String)` from the `editor` string (`sermon-header`, `catechism` and the rest). New `EditorKindTest`.
- [x] Tests first: `Titles`, `SettingsCheck` and `SimpleSlideLayout` know the Sermon Header by `editor: sermon-header` instead of the tag `autoppt:title-text 13`; both `SERMON_HEADER_TAG` constants go. The title is still never written small, and the speaker is written with no date, as today. Changed `TitlesTest`, `SettingsCheckTest` and `SimpleSlideLayoutTest`, plus one `MakeSlidesRunTest` case of a Sermon Header row. About 8 new or changed tests.

### Step 3: `MakeSlidesRun`: rows that can't be made are found first, test-first (R22, R6, R11; FR12.3, AC13.2.3; Q7 A; US12.2; AC12.2.2)

- [x] Tests first in `MakeSlidesRunTest`: after the template read and before the settings check, each row whose type is not in `slide-types.yaml` ("This slide type is no longer available. Remove this row."), whose type has no `name` ("A setting is missing from the shared library. Ask the developer.", logged with the file, the type and the key), whose hymn is not chosen ("Choose a hymn") or whose passage field is empty ("Choose a passage") gets `rowProblem`; the settings check covers the other rows only; when it passes, those rows are fetched and laid out, and every Problem shows at once; when it finds a missing setting, the run stops with "A setting is missing from the shared library. Ask the developer." before any passage is fetched, the marked rows keep Problem and the rest are Skipped. A hymn row with no hymn no longer reaches `orElseThrow`. U3's rule that an unknown type stops the whole run goes.
- [x] Then the code and the new `core` `messages.properties` keys. About 8 new tests.

### Step 4: `MakeSlidesRun`: the Trash line, support facts, the time line and one run at a time, test-first (R19, R21, R23, R26; D6; C3; FR15.3, NFR1.1, FR3.9; US12.4, US15.1; AC12.4.2, AC15.1.x)

- [x] Tests first: after a stop after the copy other than a lost connection, when `trashCopy` worked, the notices gain "The unfinished PPT was moved to the Trash."; after a lost connection, or when the Trash failed, nothing more (R19). The stop's message stays the first notice (R21).
- [x] Tests first: new record `autoppt.core.run.SupportFacts(errorCode, exceptionClass, Optional<RowId> row, Optional<String> canonicalReference)` and `RunOutcome.support` (`Optional<SupportFacts>`, present only on a STOPPED run; C3): `PortFailure.code()` and the class name for a port failure, `UNEXPECTED` and the class name for any other exception, the row being checked or written, and the reference ESV returned when the row's passage was fetched. No exception message.
- [x] Tests first: `MakeSlidesRun` takes U2's `MonotonicClock` through its constructor, and its `run end` INFO line gains `rows=<n> slides=<n> seconds=<n>` (D6). A second `run` while one goes is refused (R23).
- [x] Then the code; `RunFactory` and `AppModule` pass the clock; the existing `RunOutcome` callers (`SliceViewModel`, the tests) take the new field. About 8 new tests.

### Step 5: `UserSettings` additions, test-after (R25, R27, W5 step 4, W9; C9; S3; US14.1, US10.2; AC14.1.x, AC10.2.3)

- [x] `UserSettings` reads and writes, keeping every other key as today (C9): `theme` (`light` or `dark`, light when absent), `deleteLastWeeks` (on when absent), `windowBounds` (x, y, width, height; empty when absent) and `nameSuggestions` (newest first, at most 30; `addSuggestions(names)` puts each name at the front, compared without case and surrounding spaces, and drops empty names; R27). Every write goes through `PrivateFiles.writeAtomically`.
- [x] Tests after in `UserSettingsTest`: each value's default, a round trip of each, unknown keys kept, the 30 limit, a name moved to the front, empty names dropped. About 8 new tests.

### Step 6: `SlidesCleaner` in `google`, test-after (W7; S6; C2, C11; NFR10.1, NFR11.5; US12.3, US12.4; AC12.3.x, AC12.4.x)

- [x] `autoppt.google.SlidesCleaner implements SlidesCleanerPort` with U2's Drive client: `mostRecentEarlier` and `leftoversInProgress` as `files.list` with `'me' in owners and trashed = false` and the `autoppt` app property (`slides` or `in-progress`), `orderBy=createdTime desc`, skipping `justMade`; `moveToTrash` as `files.update` with `trashed=true`, a 404 counting as success; never `files.delete`. Failures map to the C2 kinds as C11 says. `AppModule` binds the port to it; nothing calls it yet.
- [x] Tests after in new `SlidesCleanerTest`, against U2's WireMock `FakeGoogleServer`: one success per method that checks the request, a sign-in failure, a service failure, the 404 case (S6). About 6 tests.

### Step 7: `MakeSlidesRun`: clean-up after a finished run, test-first (W7, R24; D7; C11; FR12.4, FR12.5; US12.3, US12.4; AC12.3.1 to AC12.3.3, AC12.4.1 to AC12.4.3)

- [x] Tests first with U2's `FakeSlidesCleaner` (extended only if a test needs more): `RunRequest` gains `deleteLastWeeks`; `MakeSlidesRun` gets `SlidesCleanerPort` through its constructor. Only a run that finished with a PPT, after `markFinished` and before `runEnded`: when `deleteLastWeeks` is on, `mostRecentEarlier` then `moveToTrash` with "Last week's slides ('[name]') were moved to the Trash. You can restore them from there for 30 days.", nothing when none is found, "Last week's slides couldn't be moved to the Trash." on a failure; then always `leftoversInProgress` and `moveToTrash` for each, with "An unfinished PPT from an earlier run couldn't be moved to the Trash. It will be tried again next time." once on a failure. The lines go into `RunOutcome.notices`; a failure never changes the outcome; nothing is retried. A stopped run, or one that made no PPT, calls none of it.
- [x] Then the code; `RunFactory` passes the cleaner; the slice window passes `UserSettings.deleteLastWeeks()` until Step 18. About 8 new tests.

### Step 8: `ErrorModel`, test-first (R26, R28, R13; S1, S2; FR15.2, FR15.3, NFR9.3; US15.1; AC15.1.1 to AC15.1.3)

- [x] Tests first in new `autoppt.core.errors.ErrorModelTest`: `supportText(...)` from fixed fields only, through `Redactor`: "AutoPPT [version]", `os.name` and `os.version`, `java.version`, the error code, the exception class name, and the affected row's name in the list, its passage field and the reference ESV returned; no exception message and no stack trace. For a stopped run the facts come from `SupportFacts`; for a failure outside a run (a failed save) there is no row. Its own codes `SERVICE_SAVE_FAILED`, `SERVICE_READ_FAILED` and `UNEXPECTED`. The plain summaries of R13 and R28 ("Your changes couldn't be saved on this computer…", "Something went wrong…") and what to try.
- [x] Then `autoppt.core.errors.ErrorModel` and its `core` message keys. About 8 tests.

### Step 9: `ServiceBuilder`, the service and its rows, test-first (W2, W3, R1 to R3, R10, R11; D2; US3.1, US3.2, US4.1; AC3.1.1 to AC3.1.3, AC3.2.1 to AC3.2.3, AC4.1.1 to AC4.1.3)

- [x] Tests first in new `autoppt.core.service.ServiceBuilderTest`: new records `ServiceSnapshot(ServiceDate serviceDate, List<RowSnapshot> rows)` and `RowSnapshot` (id, type key, settings by editor: `title`, `passage`, `hymnId` and `hymnCopy`, `items`, `text`, `source`, `names`, `speaker`, and the keys this app does not know, kept for C9). `ServiceBuilder` (Swing thread only, no locks, no listeners; D2, D5): a new service from `presets/normal.yaml` in order, a preset row with an unknown key skipped and logged, each row with a new `RowId` and empty settings except the title (the preset row's, else `defaultTitle`, else empty), the coming Sunday from `ServiceDates`; add after the selected row (or at the end), remove, move up and down; the title cut at `titleMaxLength` code points; `snapshot()`; the "+ Add slide" list (types that have a `name`, in file order, the static ones apart; R11); each row's name and summary for the list (frontend-components SlideList).
- [x] Then the code. About 8 tests.

### Step 10: `ServiceBuilder`, warnings, hymn rows, check results and the date, test-first (R6 to R9, R12; W4, W8 step 4; US3.3, US3.4, US5.5, US7.1; AC3.3.1, AC3.3.2, AC3.4.1, AC5.5.1, AC5.5.2, AC7.1.1)

- [x] Tests first in `ServiceBuilderTest`: the row warnings in R9's order (a type that is gone, a missing `name`, `titleMaxLength` or `numberedItems`, no hymn, an empty passage field, the last check's `NotFound` or `TooLarge`); a gone type's row kept with its settings and named by its saved title, else "Slide no longer available" (R6); a check result kept with the text it was made for, dropped when the text changes, a late result for older text ignored (R8); hymn rows matched by id with the library's hymns, the copy refreshed when found and used when gone (R12); the past-date line when the date is before today in the computer's time zone (R7).
- [x] Then the code. About 8 tests.

### Step 11: `ServiceBuilder.toRunRequest`, test-first (R14, R15; FR9.3, FR9.6; US9.1, US9.3, US12.1; AC9.1.1, AC9.3.1, AC12.1.1)

- [x] Tests first in `ServiceBuilderTest`: `toRunRequest(ServiceSnapshot, String templateId, boolean deleteLastWeeks)` builds one `RunRequest.Row` per row in list order (id, type key, title, empty for types with none and for a reference-titled passage, the passage as typed, the hymn shared or its copy, the text, the source, the names by placeholder key, the speaker). Text items joined with one blank line between them; for `numberedItems: true`, each item as one item of one numbered list "1. ", "2. ", every later line of an item indented by its marker's width ("1. " 3 spaces, "10. " 4), an empty line between paragraphs left empty (R15). A Catechism row's body handed as it is. A gone type's row handed as it is, so the run makes it a Problem (Step 3).
- [x] Then the code. About 8 tests.

### Step 12: `ServiceStore`, test-after (R4, R5, W5; S3; C9; NFR11.1 to NFR11.3; US3.4, US18.6; AC3.4.1, AC3.4.2, AC18.6.1, AC18.6.2)

- [x] `autoppt.core.service.ServiceStore`: `load()` returns the `ServiceSnapshot`, empty for no file, or "recovered" after deleting, when it can, a file that cannot be read or is corrupt (not JSON, not an object, `rows` not a list); a file that cannot be deleted is overwritten by the next save (Changed 2026-12-25, u4-service-builder code-generation, review-01; see Decisions); a row with no `id` or `type` is dropped and logged by its index. `save(ServiceSnapshot)` through `PrivateFiles.writeAtomically`, keeping unknown keys at the file and row level (C9). Logs file names only (S1).
- [x] Tests after in new `ServiceStoreTest`: a round trip, no file, each corrupt case deleted, a file that cannot be read deleted, a file that cannot be deleted overwritten by the next save (Changed 2026-12-25, u4-service-builder code-generation, review-01), a row dropped, unknown keys kept, a failed write keeps the previous good file. An in-memory `FakeServiceStore` goes in `core`'s `testFixtures` for the `app` tests. About 8 tests.

### Step 13: The main window's view model: open, edit, save, check, update, test-after (W1, W3 to W5, W8; D1, D3 to D5; R4, R5, R7, R8, R12, R13, R16; NFR2.1, NFR3.2; US3.2, US3.4, US5.5, US7.6, US18.6; AC3.2.x, AC3.4.x, AC5.5.x, AC7.6.1, AC7.6.3)

- [x] `TaskKind` gains `SERVICE_SAVE`, `SETTINGS_SAVE`, `SERVICE_LOAD`, `PASSAGE_CHECK`, `CHECK_FOR_UPDATES` and `SCHEDULE_ROLES` (D1).
- [x] New `autoppt.app.main.MainWindowViewModel`, the only caller of `ServiceBuilder` (D5): loads the service on `SERVICE_LOAD` (no file, as left, or recovered with the one message; R5); every change refreshes the list, the editor, the past-date line and Make slides' state, and saves by D3's rule (one save, `changedSinceSaveStarted` queues one more); a failed save opens the error dialog the first time and then shows "⚠ Changes not saved" until a save works (R13); passage checks one at a time with the latest text per row (D4, R8); Check for updates (W8: the button off while it runs, the full download when needed, each result line, the hymn rows matched again); New service after the confirmation (R3). Not yet opened by anything.
- [x] Tests after in new `MainWindowViewModelTest` with `CallingThreadBackgroundWork`, `TestUiThread` and the fakes: each load case, a change saved, a change during a save giving exactly one more save, the failed-save sequence, the check queue and a late result ignored, each Check for updates result, Make slides off with no rows. About 8 tests.

### Step 14: Make slides from the main window and the progress view model, test-after (W6, R16 to R21, R27; D8; C3; NFR1.2; US12.1, US12.2, US12.5, US12.7, US15.3, US18.1; AC12.1.1, AC12.1.2, AC12.2.1 to AC12.2.5, AC15.3.x, AC18.1.1)

- [x] Move `SliceViewModel.ToUi` to `autoppt.app.run.ToUi` and `RunFactory` to `autoppt.app.run`, unchanged in what they do; the slice window uses them from there until Step 18.
- [x] `MainWindowViewModel.makeSlides()`: a snapshot, `toRunRequest` with the configuration's template id and `UserSettings.deleteLastWeeks()`, one `RUN` task (R16); after a finished run with a PPT, the schedule names join the suggestions (R27) and the link opens in the browser.
- [x] New `autoppt.app.run.ProgressViewModel implements RunListener` (Swing thread only): each row's state and word (R17), the count, the first line of R18 and R19, the summary lines from the notices with the stop's message only in the first line (R21), and which buttons are on (Open in browser, Copy link, Copy details for support, Open log folder, Try again, Sign in again, Close; R20). It holds no run rules.
- [x] Tests after in new `ProgressViewModelTest` and in `MainWindowViewModelTest`: a finished run, a no-slides run, each stop kind's buttons, the Trash and clean-up lines, suggestions added only after a finished run. About 8 tests.

### Step 15: Settings, error, link, text, schedule view models, test-after (W9, R25, R27, R28, R15; S5; FR9.2, FR9.6, FR10.2, NFR11.4; US14.1, US14.2, US2.3, US9.1, US10.1, US10.2; AC14.1.x, AC14.2.1, AC2.3.3, AC9.1.2, AC10.1.1, AC10.2.3)

- [x] New view models in `app`, each with no Swing type: `SettingsViewModel` (the option saved when it changes, the name saved on close and an empty name keeping the saved one, the theme saved, Replace setup file through U2's `SetupService` on `SETUP_CHECK`, Sign out on `SIGN_OUT`, the version line; `SETTINGS_SAVE` by D3's rule); `ErrorViewModel` (from `ErrorModel`; R28); `LinkAddress` (S5: trim, refuse a space with "This isn't a web address.", keep `http://` or `https://`, else add `https://`); `TextMarkers` (the Bold, Italic, Bullet list and Numbered list markers of the TextEditor table, renumbering lines that already start with a number); `TextWarning` (the FR9.2 warning while a box holds a heading, a block quote, code, HTML, a horizontal line, an image or a `|` line); `ScheduleRolesViewModel` (the roles read once per session on `SCHEDULE_ROLES`, the waiting line, Try again on a failure, the suggestions).
- [x] Tests after, one class each. About 5 to 8 tests per class.

### Step 16: The main window and the editors (Swing views), test-after (M2, M3a to M3k; frontend-components MainWindow to StaticNote; R10, R11, R25, R29, R30; S7, S8; NFR8.1; US3.2, US4.1, US4.2, US5.1, US5.2, US5.7, US7.1, US9.1, US9.3, US9.4, US10.1, US11.1, US18.4; AC3.2.2, AC5.2.2, AC11.1.1, AC18.4.1)

- [x] New thin Swing classes over the view models: `MainWindow` (top bar with the `JSpinner` date picker and the past-date line, `SlideList` with its `RowRenderer`, "+ Add slide" as a `JPopupMenu` with "Static slide ▸", Remove, Move up and Move down, drag and drop by a `TransferHandler`, the keys Alt+Up, Alt+Down, Delete and Enter, the empty-service text, the bottom bar), and one editor panel per `EditorKind`: `PassageEditor` (with the `?` pop-up), `HymnPicker` (read-only), `TextEditor`, `CatechismEditor`, `QuoteEditor`, `ScheduleEditor`, `HeaderEditor`, `TitleOnlyEditor`, `StaticNote` and `GoneTypeNote`. FlatLaf Light or Dark from the saved theme, FlatLaf's own colours (S7). Every interactive component gets a stable `setName(...)`, Swing's equivalent of a `data-testid`. All text in `app` `messages.properties` (S8); U2's `WordingTest` covers the new keys. Not yet opened by anything.
- [x] Tests after: none open a window. The rules these screens use are tested in their view models (Steps 13 to 15); the `?` text, the menu order and the row names are checked through the view models.

### Step 17: The dialogs (Swing views), test-after (M4 to M8c, frontend-components ProgressDialog to LibraryDownloadDialog; R3, R18 to R20, R28, R31; S7; US12.1, US12.2, US14.1, US15.1, US18.4; AC12.2.x, AC18.4.1)

- [x] New thin Swing dialogs: `ProgressDialog` (over `ProgressViewModel`; Escape does nothing during a run; "Link copied"), `ErrorDialog`, `SettingsDialog`, `ConfirmDialog` (New service, Cancel the default), `QuitDuringRunDialog` ("Slides are being made. Quit anyway?", Keep making slides the default and on Escape, Quit anyway; R31), `ReplaceSetupResultDialog`, `LibraryDownloadDialog`, and the Link address dialog. Each sets its default button with `JRootPane.setDefaultButton` and Escape with `OrderedFocus.onEscape` (S7); every button gets a `setName(...)`.
- [x] Tests after: none open a window; the dialogs' rules are in their view models (Steps 14 and 15).

### Step 18: Switch to the main window and remove the slice, test-after (W1, W5 step 4, W9 step 6, R31; D3 closing, D8; S1; NFR2.1, NFR9.2; functional-spec Scope; cicd-pipeline "Rewritten, not removed"; US3.4, US15.3, US18.4)

- [x] `ScreenFlow` opens `MainWindow` after start-up, after the wizard's Finish and after the sign-in-again step; the window opens at its saved bounds, or 1100 by 700 centred, minimum 900 by 600, moved onto the main screen when off every screen. Closing follows D3: during a `RUN` the QuitDuringRunDialog first (Keep making slides changes nothing); then the final service save, then the settings save with the window bounds, then quit as today; edits ignored while closing.
- [x] Remove `SliceWindow`, `SliceViewModel`, `S2Rows`, the `slice` package, their tests and the `-Ps2Rows` option in `app/build.gradle.kts`. In the same step, rewrite `PortCallsOffUiThreadTest` against `MainWindowViewModel` (Make slides, sign-in again, the saves and checks; NFR2.1) and the slice case of `StartupViewModelTest` against the main window. `AppModule` wires the new view models.
- [x] Tests after: new `autoppt.app.main.CloseOrderTest` (the close order with and without a running `RUN`, Keep making slides and Quit anyway), the rewritten guard tests, `AppModuleTest` for the new bindings, and a `LoggingTest` case that fills every editor kind with known text, runs a save and a run against the fakes, and finds none of that text in the log (S1, NFR9.2). About 8 tests.

### Step 19: Code summary and traceability

- [x] Write `code-summary.md` (what was built, by module, how to run U4's tests, the AutoPPTData changes still the developer's to apply) and `traceability.json`; write `source-manifest.json` listing every source path this Unit created, changed or deleted.
- [x] Check that no new or changed file has a line that is only a backslash followed by the digit one.

### Step 20: The walk-through and the U4 demo (the developer runs these himself; NFR8.2, NFR13.3; team.md Testing Posture)

- [ ] Before the demo, the developer applies "The AutoPPTData changes" of `functional-spec.md` to AutoPPTData and commits the test set of about 5 hymns (unit-of-work.md U4).
- [ ] Walk-through: open the app (the service as left; a new one on the first run), New service and its confirmation, edit one row of each editor kind, add, remove and move rows, the past-date line, the warnings, Check for updates, Settings (option, name, theme light and dark, Replace setup file, Sign out and sign in again), and closing and reopening the app with the service as it was left.
- [ ] Demo: Make slides for a full service with hymn rows; the PPT opens in Google Drive; check it by hand as the release check does (one real PPT built in Google Drive); the next run moves last week's PPT to the Trash. One Make slides with the connection cut (NFR13.3). Quit during a run and choose Keep making slides, then Quit anyway. Contrast checked by hand in both themes (NFR8.2).

## Story-to-step traceability

| Story | Steps |
|---|---|
| US2.3 | 15, 17 |
| US3.1 | 9 |
| US3.2 | 9, 13, 16 |
| US3.3 | 10 |
| US3.4 | 10, 12, 13, 18 |
| US3.5 | 4, 13 |
| US4.1 | 1, 9, 16 |
| US4.2 | 2, 16 |
| US5.1, US5.2, US5.7 | 16 |
| US5.5 | 10, 13 |
| US7.1 | 10, 16 |
| US7.6 | 13 |
| US9.1, US9.3, US9.4 | 1, 2, 11, 15, 16 |
| US10.1, US10.2 | 5, 15, 16 |
| US11.1 | 16 |
| US12.1 to US12.5, US12.7 | 3, 4, 6, 7, 14, 17 |
| US14.1, US14.2 | 5, 15, 17 |
| US15.1, US15.3, US15.4 | 4, 8, 14, 15 |
| US18.1, US18.3, US18.4, US18.6, US18.10 | 12, 14, 16, 17, 18 |
