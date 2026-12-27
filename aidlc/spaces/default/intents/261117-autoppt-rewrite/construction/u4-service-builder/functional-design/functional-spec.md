# Functional Spec: u4-service-builder

Unit U4 `u4-service-builder` (kind `ui`, size XL). This file is the source of truth for U4's workflows, state machines and rules. It stands alone: a `ui` Unit has no `entities.md` or `rules.md`, so the data shapes are in "Data the Unit keeps" and the rules in "Rules" (R1 to R30). The screens and their parts are in `frontend-components.md`.

Inputs: `inception/units-generation/unit-of-work.md` (U4), `inception/units-generation/unit-of-work-story-map.md`, `inception/user-stories/stories.md`, `inception/requirements-analysis/requirements.md`, `inception/domain-design/components.md` (`ServiceBuilder`, `ServiceStore`, `UserSettings`, `ErrorModel`, `MakeSlidesRun`, `SlidesCleaner`, `ScreenViews`, `SlideEditors`), `inception/contract-design/contract-summary.md` (C1 to C3, C5, C7, C9, C11), the Refined Mockups (`mockups.md` M2 to M8, `interaction-spec.md`, `design-system-mapping.md`), U2's and U3's functional designs, the U3 Code Generation plan's Decisions (Q1 to Q22), and `functional-design-questions.md` (Q1 to Q8, confirmed 2026-12-24).

Stories this Unit implements (per `unit-of-work-story-map.md`): US2.3 (AC2.3.3), US3.1, US3.2, US3.3, US3.4, US3.5 (AC3.5.1), US4.1, US4.2 (the editor), US5.1, US5.2, US5.5, US5.7 (the editors), US7.1 (the read-only picker, AC7.1.1), US7.6 (Check for updates), US9.1, US9.3, US9.4 (the editors), US10.1 (the editor; US10.2 is no longer in this list, because its one U4 criterion, AC10.2.3, the name suggestions, is removed, R27; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8), US11.1, US12.1 to US12.5, US12.7, US14.1, US14.2, US15.1, US15.3, US15.4, US18.1, US18.3, US18.4, US18.6 (the service file) and US18.10. The criteria each is traced to are in `traceability.json`, with the rules that cover them in the table at the end.

## Scope of U4

U4 builds, in `core`: `ServiceBuilder`, `ServiceStore` and `ErrorModel`, and it completes `MakeSlidesRun` (clean-up of last week's PPT and of leftovers, one run at a time) and `UserSettings` (theme, the delete-last-week option, and the window size and position; there are no schedule name suggestions, R27; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8). In `google` it builds `SlidesCleaner` behind `SlidesCleanerPort`. In `app` it builds the main window with the connection cover over it, the editors of `SlideEditors` (with a read-only hymn picker), the progress dialog, the error dialog, Settings, the New service confirmation and the result of Replace setup file, and it removes U2's temporary slice window and U3's developer-only `-Ps2Rows` option (`S2Rows`), whose job the main window now does.

It does **not** build hymn editing, saving, adding, deleting or discarding, local hymn edits, the "Only on this computer" mark, the newer-version badge or Reload all hymns (U5), the update check (U7) or Check template (U6). The developer commits a test set of about 5 hymns, hand-picked from the archive of past services, to `AutoPPTData` before U4's demo (unit-of-work.md U4; this is the developer's step, not code).

## What changes in the approved documents

The answers in `functional-design-questions.md` (Q1 to Q12), and the first review, change seven approved documents. Each was copied first to `archive/2026-12-24-u4-service-builder-functional-design/`, and each change is marked "(Changed 2026-12-24, u4-service-builder functional-design)":

- `knowledge/documents/high-level-design.md`, F1: the passage field shows no passage text (Q2 B), New service asks first (Q3 A), Call to Worship and Sermon Passage are two slide types (Q11 A), and the Sermon Header is known by its editor (Q12 A).
- `inception/requirements-analysis/requirements.md`: FR4.1 and FR5.2 (two reference-titled passage types, Q11 A), FR4.3 (the Sermon Header known by its editor, Q12 A), FR9.3 (`numberedItems`, Q9 A), FR9.4 (the Catechism's own editor, Q13) and FR13.3 (the required slide-type `name`, Q10 A).
- `inception/contract-design/contract-summary.md`: C3 (`RunOutcome.notices` and the new `support`, R21, R26), C5 (`SlideType` fields) and C7 (`name`, `numberedItems`, the `sermon-header` and `catechism` editors, the `call-to-worship` example and the preset example).
- `inception/domain-design/components.md`: `SimpleSlideLayout` (the Sermon Header by its editor), `SlideEditors` (ten editor kinds, with Sermon Header and Catechism) and the `SlideType` entity (identified by `key`; `name`, `numberedItems`).
- `inception/units-generation/unit-of-work-story-map.md`: US10.2 names U4 as well as U3, because U4's schedule editor suggested the names used before (AC10.2.3, R27). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: the name suggestions are removed, so AC10.2.3 no longer applies. The story map was not changed for this.)
- `inception/refined-mockups/mockups.md`: M2 (the past-date line, Q4 A; the bottom bar's notes, Q8 A; and "Signed in with Google", U2's existing wording), M2a and M2b (the rule from before "all or nothing" and the order choice removed), M3c (no passage text, Q2 B; two reference-titled types, Q11 A), M3e (no New hymn entry in U4), M3f (Supplications numbered by the app, Q9 A; the markers, Q1 A), M4a and M4b (the Q5 A line, and a Problem row no longer goes on to a PPT), M4c (Copy details for support, and no line about a copy left in Drive, AC12.4.2), M4e (added, Q5 A), M5 (no stack trace in the support details, FR15.3), and M7 (the New service confirmation, Q3 A).
- `inception/refined-mockups/interaction-spec.md`: the default-button table (the New service confirmation), the progress row (a run FINISHES with a PPT only when every row is Done), and the text block editor (the markers it writes, Q1 A).

U4 also changes U3's code, which is not a document:

- a row whose slide type is no longer in `slide-types.yaml` was a stop of the whole run with "A setting is missing from the shared library. Ask the developer."; it is now a Problem of that row only (Q7 A; R22);
- `SimpleSlideLayout` writes the speaker and no date on the Sermon Header slide for the editor `sermon` instead of the tag `autoppt:title-text 13`, and `Titles` and `SettingsCheck`, which also pick the Sermon Header by that tag (its title is never written small), use the editor too, so all three find the Sermon Header the same way and no rule depends on the tag (Q12 A; decided by David at the summary confirmation, 2026-12-24, "Accept it". He confirmed that `autoppt:title-text 13` is used only by the Sermon Header, and the Sermon Header only by that tag, so the change keeps today's behaviour);
- one slide type `sermon` (layout kind `sermon`, editor `sermon`) replaces `sermon-header` and `sermon-passage`: its row makes the Sermon Header slide on its `tag`, then the reference-titled passage slides on its new `passageTag`, which `SlideType` and `Configuration` read and `SettingsCheck` checks like `tag` (R34) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3);
- `TextBlockLayout` starts each item of an Announcements or Supplications row on its own slide, so two items never share a slide (R15; U3 BR5.7) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5);
- an Announcements or Supplications row with no item that has text makes no slides, where `TextBlockLayout` made one empty slide, and the run marks the row Done (R15, R17) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11);
- an Announcements or Supplications item with no text never reaches the layout, numbered or not, so Supplications' numbers start at 1 with no gaps (R14, R15; U3 BR5.7) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12);
- `TextBlockLayout.hasVisibleText` is the one rule for whether an item has text: an item whose Markdown shows nothing on a slide has none. `ServiceBuilder` (the slide list's "(n)", what a row hands the run) and `RunRequest` (a row with nothing to make) use the same rule, and `ServiceBuilder` hands a text-blocks row's items one by one and no longer also joins them into the row's text (R11, R14, R15; U3 BR5.7) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes);
- `TextBlockLayout` writes a numbered item's number before whatever the item starts with: on the same line as its first text before a quote, a heading or code, and on a line of its own, kept on the same slide, before a list (R15; U3 BR5.2) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes);
- `MakeSlidesRun` counts a schedule's names for "Type at least one name." only under the template's roles, which it has already read (R9, R22) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes);
- `MakeSlidesRun` ends a run in which every row checked out but no row has anything to make before the copy, with every row Done and no PPT (R37) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12);
- `SlideType`, `Configuration` and `SettingsCheck` read and check `name` and `numberedItems` (Q9 A, Q10 A); `numberedItems` is required on a type whose `editor` is `text-blocks`, so the Catechism (editor `catechism`) needs none (Q13);
- `MakeSlidesRun` makes the early Problems of R22 (no hymn chosen, an empty passage field, a type that is gone or has no `name`, and a row that still needs something typed: a Catechism body, a quote, a sermon title or speaker, a schedule name) before the settings check (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: an Announcements or Supplications row with no item is not among them); today a hymn row with no hymn reaches `row.hymn().orElseThrow()` and ends the run as an unexpected stop;
- `MakeSlidesRun` adds "The unfinished PPT was moved to the Trash." to the notices when `trashCopy` worked after a stop (R19); today it adds nothing either way;
- `MakeSlidesRun` gets `SlidesCleanerPort` and runs the clean-up of W7 (R24), and `RunRequest` gains `deleteLastWeeks`;
- `RunOutcome` gains `support`, the facts of a stopped run's support details (R26), and contract C3 says so;
- the test copies of `slide-types.yaml` and `presets/normal.yaml` in `core/src/test/resources/autopptdata/config/` take the same changes as AutoPPTData below.

## The AutoPPTData changes

David applies these to `/Users/david/Documents/AutoPPTData` himself (nothing here edits it). After them, each file is byte-identical to this project's test copy once U4's Code Generation has updated it. The current U3 build keeps working with the changed files: it ignores `name` and `numberedItems` and never reads `editor`, so `editor: catechism` changes nothing there; it reads `call-to-worship` and `sermon-passage` as `reference-passage` types, and still picks the Sermon Header by its tag, which does not change.

**`config/slide-types.yaml`**

1. Add a `name:` line under the `key:` line of every type (Q10 A):

   | key | name |
   |---|---|
   | `opening-passage` | `"Opening Passage"` |
   | `bible-passage` | `"Bible Passage"` |
   | `call-to-worship` (new, step 2) | `"Call to Worship"` |
   | `sermon-passage` (new, step 2) | `"Sermon Passage"` |
   | `prayer-of-confession` | `"Prayer of Confession"` |
   | `offering` | `"Offering"` |
   | `sunday-service-header` | `"Sunday Service Header"` |
   | `worship-header` | `"Worship Header"` |
   | `sermon-header` | `"Sermon Header"` |
   | `announcements` | `"Announcements"` |
   | `supplications` | `"Supplications"` |
   | `catechism` | `"Catechism"` |
   | `spiritual-wisdom` | `"Spiritual Wisdom"` |
   | `chinese-monthly-scripture` | `"Chinese Monthly Scripture"` |
   | `hymn` | `"Hymn"` |
   | `next-week-schedule` | `"Next Week's Schedule"` |
   | `lords-prayer` | `"Lord's Prayer"` |
   | `holy-communion` | `"Holy Communion"` |
   | `apostles-creed` | `"Apostles' Creed"` |
   | `doxology` | `"Doxology"` |
   | `benediction` | `"Benediction"` |

2. Replace the whole `reference-titled-passage` entry, with its two comment lines above it, by these two types (Q11 A):

   ```yaml
     # Changed 2026-12-24 (u4-service-builder functional-design, Q11 A): Call to Worship and
     # Sermon Passage are two types. Each chapter's slides are titled with its reference and
     # have no reference line.
     - key: call-to-worship
       name: "Call to Worship"
       tag: "autoppt:title-text 2"
       layoutKind: reference-passage
       editor: reference-passage
       defaultTitle: null
       titleMaxLength: 40
       titleSmallScale: 0.8
     - key: sermon-passage
       name: "Sermon Passage"
       tag: "autoppt:title-text 2"
       layoutKind: reference-passage
       editor: reference-passage
       defaultTitle: null
       titleMaxLength: 40
       titleSmallScale: 0.8
   ```

3. In `sermon-header`, change `editor: header # with speaker` to `editor: sermon-header # a title and a speaker, no date (Changed 2026-12-24, Q12 A)` (Q12 A).
4. Add a `numberedItems:` line after `titleSmallScale` in the two types whose editor is `text-blocks` (Q9 A): `announcements` `numberedItems: false`, `supplications` `numberedItems: true # the app numbers the items 1, 2, 3 (Changed 2026-12-24, Q9 A)`. The Catechism gets none (Q13).
4a. In `catechism`, change `editor: text-blocks` to `editor: catechism # one title and one body, no items (Changed 2026-12-24, Q13)`. Keep `layoutKind: text-blocks`: the slides are laid out as before (Q13).
5. In the header comment, after the `titleSmallScale` lines, add:

   ```yaml
   # Every type has a name: what the app shows in the slide list and in "+ Add slide".
   # Every type whose editor is text-blocks has numberedItems: true when the app numbers its
   # items 1, 2, 3 (Supplications), false otherwise. The Catechism has its own editor, catechism:
   # one title and one body. (Changed 2026-12-24, u4-service-builder functional-design)
   ```

**`config/presets/normal.yaml`**

6. Row 12: replace

   ```yaml
     - type: reference-titled-passage
       title: "Call to Worship"
   ```

   with `  - type: call-to-worship`.
7. Row 19: replace

   ```yaml
     - type: reference-titled-passage
       title: "Sermon Passage"
   ```

   with `  - type: sermon-passage`.
8. In the header comment, replace "a reference-titled passage row's title is its label in the slide list only (its slides are titled with the passage reference)" with "a reference-titled passage row (call-to-worship, sermon-passage) has no title: its slides are titled with the passage reference (Changed 2026-12-24, u4-service-builder functional-design)".

A service saved before these changes keeps its two reference-titled rows as rows whose slide type is gone (R6) until the operator removes them; New service brings the new rows.

**Step 20 feedback additions** (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback: David's "I don't see Bible Verse Memorization in the add-slide dropdown"). The orchestrator applies these to AutoPPTData; after them both files are again byte-identical to the test copies.

9. In `config/slide-types.yaml`, right after the `bible-passage` entry, add:

   ```yaml
     # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback): Bible Verse
     # Memorization this week and next week are their own types, so "+ Add slide" lists them.
     - key: bible-verse-memorization
       name: "Bible Verse Memorization"
       tag: "autoppt:title-text 2"
       layoutKind: passage
       editor: passage
       defaultTitle: "BIBLE VERSE MEMORIZATION"
       titleMaxLength: 40
       titleSmallScale: 0.8
     - key: bible-verse-memorization-next-week
       name: "Bible Verse Memorization (Next Week)"
       tag: "autoppt:title-text 2"
       layoutKind: passage
       editor: passage
       defaultTitle: "BIBLE VERSE MEMORIZATION (NEXT WEEK)"
       titleMaxLength: 40
       titleSmallScale: 0.8
   ```

10. In `config/presets/normal.yaml`, row 6 `  - type: bible-passage` (with `title: "BIBLE VERSE MEMORIZATION"`) becomes `  - type: bible-verse-memorization # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback): was bible-passage`, and row 8 `  - type: bible-passage` (with `title: "BIBLE VERSE MEMORIZATION (NEXT WEEK)"`) becomes `  - type: bible-verse-memorization-next-week` with the same comment. Each keeps its `title:` line.

A service saved before change 10 keeps its two Bible Verse Memorization rows as Bible Passage rows with their titles; they still make the same slides. New service brings the new rows.

**Step 20 feedback 3 additions** (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: David's "Let's actually combine sermon header and sermon passage into one slide type", "Catechism slides should be generated in autoppt:title-text 2", "Call to Worship should be generated in autoppt:title-text 4" and "Sermon Passage should be generated in autoppt:title-text 4"). The orchestrator applies these to AutoPPTData; after them both files are again byte-identical to the test copies. The new app and these files go together: the new app stops Make slides with "A setting is missing from the shared library. Ask the developer." on the old files, and an older app does the same on the new ones.

11. In `config/slide-types.yaml`, in the header comment, replace the lines from "Every type with a {Title} has titleMaxLength" to "rounded down to a whole point (0.8 turns 72 pt into 57, 45 into 36 and 40 into 32)." with:

   ```yaml
   # Every type with a {Title} has titleMaxLength: the most characters its title may have (the
   # hymn counter not counted). Every one of them also has titleSmallScale: a
   # title too long for one line is written on 2 lines at its {Title} box's size times this,
   # rounded down to a whole point (0.8 turns 72 pt into 57, 45 into 36 and 40 into 32). The
   # sermon's own title is never made smaller; its titleSmallScale is for its passage slides'
   # titles. passageTag, the tag of those slides, is required for the sermon editor only.
   # (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
   ```

   and replace "# The titleMaxLength values other than sermon-header's 120 are working values for now." with:

   ```yaml
   # The titleMaxLength values other than sermon's 120 are working values for now. (Changed
   # 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
   ```
12. Replace the comment above `call-to-worship` and delete the whole `sermon-passage` entry, so the comment reads:

   ```yaml
     # Changed 2026-12-24 (u4-service-builder functional-design, Q11 A): Call to Worship is its own
     # type. Each chapter's slides are titled with its reference and have no reference line.
     # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 3): the Sermon
     # Passage is now part of the Sermon type below.
   ```

   and change `call-to-worship`'s tag line to `    tag: "autoppt:title-text 4" # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 3): was title-text 2`.
13. Replace the whole `sermon-header` entry (after `worship-header`) by:

   ```yaml
     # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 3): Sermon Header and
     # Sermon Passage are one type. Its first slide is the Sermon Header on tag (the title at the
     # template size, the speaker, no date); then, when the passage field is not empty, the passage
     # slides on passageTag, each chapter's slides titled with its reference and no reference line.
     # titleSmallScale is for those reference titles only.
     - key: sermon
       name: "Sermon"
       tag: "autoppt:title-text 13"
       passageTag: "autoppt:title-text 4"
       layoutKind: sermon
       editor: sermon
       defaultTitle: null
       titleMaxLength: 120
       titleSmallScale: 0.8
   ```
14. In `catechism`, change the tag line to `    tag: "autoppt:title-text 2" # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 3): was title-text 4`.
15. In `config/presets/normal.yaml`, replace the two rows `  - type: sermon-header` and `  - type: sermon-passage` by `  - type: sermon # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 3): was sermon-header and sermon-passage`, and in the header comment replace "a reference-titled passage row (call-to-worship, sermon-passage) has no title: its slides are titled with the passage reference (Changed 2026-12-24, u4-service-builder functional-design)." with:

   ```yaml
   # reference-titled passage row (call-to-worship) has no title: its slides are
   # titled with the passage reference (Changed 2026-12-24, u4-service-builder functional-design).
   # The sermon row has no title either; the operator types it (Changed 2026-12-25,
   # u4-service-builder code-generation, Step 20 feedback 3).
   ```

(The test copies under `core/src/test/resources/autopptdata/config/` are the byte-for-byte reference for 11 to 15.)

**Step 20 feedback 5 additions** (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: David's "All 7 as you recommended", which gives Monthly Scripture its own type). The orchestrator applies these to AutoPPTData; after them both files are again byte-identical to the test copies.

16. In `config/slide-types.yaml`, right after the `bible-passage` entry and before the Bible Verse Memorization comment, add:

   ```yaml
     # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 5): Monthly Scripture
     # is its own type, so the slide list names it.
     - key: monthly-scripture
       name: "Monthly Scripture"
       tag: "autoppt:title-text 2"
       layoutKind: passage
       editor: passage
       defaultTitle: "MONTHLY SCRIPTURE"
       titleMaxLength: 40
       titleSmallScale: 0.8
   ```
17. In `config/presets/normal.yaml`, row 3 `  - type: bible-passage` (with `title: "Monthly Scripture"`) becomes `  - type: monthly-scripture # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 5): was bible-passage`, and keeps its `title:` line.

A service saved before change 17 keeps its Monthly Scripture row as a Bible Passage row with its title; it still makes the same slides. New service brings the new row. The one-item-per-slide rule for Announcements and Supplications (R15) needs no change to these files.

**Step 20 feedback 6-8 additions** (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: David's "keep all existing default title with title case, but translate them to all caps when put into slides. Sunday Service Header Title: "Sunday Service". Worship Header Title: "Worship""). The orchestrator applies these to AutoPPTData; after them both files are again byte-identical to the test copies. They replace the capital default titles that items 9 and 16 above added. The slides still show every title in capitals (R10).

18. In `config/slide-types.yaml`, change these `defaultTitle` lines, each with the comment shown:

   ```yaml
       defaultTitle: "Monthly Scripture" # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 6-8): was "MONTHLY SCRIPTURE"
       defaultTitle: "Bible Verse Memorization" # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 6-8): was "BIBLE VERSE MEMORIZATION"
       defaultTitle: "Bible Verse Memorization (Next Week)" # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 6-8): was "BIBLE VERSE MEMORIZATION (NEXT WEEK)"
       defaultTitle: "Sunday Service" # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 6-8): was null
       defaultTitle: "Worship" # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 6-8): was null
       defaultTitle: "Spiritual Wisdom and Profound Sayings" # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 6-8): was "SPIRITUAL WISDOM AND PROFOUND SAYINGS"
   ```

   in `monthly-scripture`, `bible-verse-memorization`, `bible-verse-memorization-next-week`, `sunday-service-header`, `worship-header` and `spiritual-wisdom`, in that order. Every other `defaultTitle` is unchanged ("Prayer of Confession", "Offering", "Announcements", "Supplications", "本月金句" and the `null` ones).
19. In `config/presets/normal.yaml`, change the two Bible Verse Memorization rows' `title:` lines to:

   ```yaml
       title: "Bible Verse Memorization" # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 6-8): was "BIBLE VERSE MEMORIZATION"
       title: "Bible Verse Memorization (Next Week)" # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 6-8): was "BIBLE VERSE MEMORIZATION (NEXT WEEK)"
   ```

A service saved earlier keeps its rows' titles as they were saved; New service brings the new titles. The plain schedule name fields and the removed name suggestions (R27) need no change to these files.

**Step 20 feedback 9 additions** (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9: David's "Extend max title length by another 10 character or so, I cannot enter "THE WESTMINSTER SHORTER CATECHISM Q&A #85""). The orchestrator applies this to AutoPPTData; after it the file is again byte-identical to the test copy. The app reads the limit from this file, so a longer title can be typed only once AutoPPTData has it.

20. In `config/slide-types.yaml`, replace every `    titleMaxLength: 40` line with:

   ```yaml
       titleMaxLength: 50 # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 9): was 40
   ```

   That is 15 types: `bible-passage`, `monthly-scripture`, `bible-verse-memorization`, `bible-verse-memorization-next-week`, `call-to-worship`, `prayer-of-confession`, `offering`, `sunday-service-header`, `worship-header`, `announcements`, `supplications`, `catechism`, `spiritual-wisdom`, `chinese-monthly-scripture` and `hymn`. The `sermon` type keeps `titleMaxLength: 120`. `presets/normal.yaml` is unchanged. The new row warnings (R9 item 5) and the accent Make slides button need no change to these files. The Offering's text size is set in the template, not in these files: David changed it to 34 pt in Google Slides, and the app reads it from there.

**Step 20 feedback 10-11 additions** (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: David's "Let's add supplication to the default list of slides, placing it right after Spiritual Wisdom."). The orchestrator applies this to AutoPPTData; after it the file is again byte-identical to the test copy. New service brings the new row only once AutoPPTData has it; a service saved earlier keeps its rows as they were saved.

21. In `config/presets/normal.yaml`, add this line right after the `  - type: spiritual-wisdom` line:

   ```yaml
     - type: supplications # Changed 2026-12-25 (u4-service-builder code-generation, Step 20 feedback 10-11): added after Spiritual Wisdom
   ```

   The row has no `title:` line, so it takes the type's `defaultTitle` "Supplications". `config/slide-types.yaml` is unchanged. The empty Announcements and Supplications rows (R9, R15), the Paste several dialog (R36), Make slides being off while a row warns (R16) and the start-up theme (R25) need no change to these files.

**Step 20 feedback 13-14 additions** (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 13-14: David's ""Bible Verse Memorization (Next Week)" is effectively "Bible Verse Memorization" with a title change, let's remove the redundant slide type and leverage a single type for both, similar to catechism"). The orchestrator applies these to AutoPPTData; after them both files are again byte-identical to the test copies. One `bible-verse-memorization` type serves this week and next week, and the two preset rows differ only by title, like the two Catechism rows. A service saved earlier with a `bible-verse-memorization-next-week` row shows that row as "⚠ This slide type is no longer available. Remove this row."; New service brings the new row. The notes under fields that may be left empty (feedback 13) come from `messages.properties` and need no change to these files.

22. In `config/slide-types.yaml`, delete the whole `bible-verse-memorization-next-week` entry (its eight lines, from `  - key: bible-verse-memorization-next-week` to its `titleSmallScale: 0.8`), and replace the two comment lines above `  - key: bible-verse-memorization` with:

   ```yaml
     # Changed 2026-12-26 (u4-service-builder code-generation, Step 20 feedback 13-14): one Bible
     # Verse Memorization type serves this week and next week; the preset's rows differ by title, like
     # the Catechism rows.
   ```

   After this the file has 15 types with a `titleMaxLength`, not 16.

23. In `config/presets/normal.yaml`, the row `  - type: bible-verse-memorization-next-week` becomes:

   ```yaml
     - type: bible-verse-memorization # Changed 2026-12-26 (u4-service-builder code-generation, Step 20 feedback 13-14): was bible-verse-memorization-next-week
   ```

   It keeps its `title: "Bible Verse Memorization (Next Week)"` line.

**Step 20 feedback 15-20 additions** (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: David's "I also changed the normal.yaml default title for the catechisms (doesn't seem to render though, please take a look)"). David changed the test copy, not AutoPPTData, and a saved service keeps its rows' titles until New service, so the new titles did not show. The orchestrator applies this to AutoPPTData; after it the file is again byte-identical to the test copy. New service brings the new titles; a service saved earlier keeps the titles it was saved with.

24. In `config/presets/normal.yaml`, the two Catechism rows' `title:` lines become:

   ```yaml
       title: "The Westminster Shorter Catechism Q&A" # Changed 2026-12-26 (u4-service-builder code-generation, Step 20 feedback 15-20): was "Catechism (this week)"
       title: "The Westminster Shorter Catechism Q&A (Next Week)" # Changed 2026-12-26 (u4-service-builder code-generation, Step 20 feedback 15-20): was "Catechism (next week)"
   ```

   the first in the row after the first `bible-verse-memorization` row, the second in the row after the second. `config/slide-types.yaml` is unchanged. The Catechism preview, Edit all, the wheel scrolling, the Settings line and the slide list's width (R11, R36, W8) need no change to these files.

**Step 20 feedback 26-27 additions** (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: David's "Use "Sunday Worship {date}" from app.yaml"). The orchestrator applies this to AutoPPTData; after it the file is again byte-identical to the test copy. The new app needs it: without `pptName` every Make slides stops before the copy with "A setting is missing from the shared library. Ask the developer." (FR12.9), so it goes to AutoPPTData before or with the new app.

25. At the end of `config/app.yaml`, add:

   ```yaml
   # The name of each PPT made. {date} is the service date written as 2026-12-27 (yyyy-MM-dd, so the
   # PPTs sort by date in Drive).
   # Added 2026-12-26 (u4-service-builder code-generation, Step 20 feedback 26-27)
   pptName: "Sunday Worship {date}"
   ```

   Every `{date}` in it becomes the service date, the date at the top of the main window, as yyyy-MM-dd; a pattern with no `{date}` gives the same name every week. `config/slide-types.yaml` and `config/presets/normal.yaml` are unchanged, and so is the Chinese Monthly Scripture reminder in its slide's speaker notes. The test copy's `config/README.md` still describes `app.yaml` as the template list only.

**Passage layout feedback 32-33 additions** (Added 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33: David's "Let's add 2 space gap across that verse instance if all the verse number there is 1-2 digits, 1 space gap across all if any verse number is 3 digits"). The orchestrator applies this to AutoPPTData; after it the file is again byte-identical to the test copy. The new app needs it: without the two keys every Make slides with a passage, Call to Worship or Sermon row stops before the copy with "A setting is missing from the shared library. Ask the developer." (FR13.3a), so it goes to AutoPPTData before or with the new app.

26. In `config/layout.yaml`, the `verseGap` comment becomes "# Space between two verses, and above the reference line, or a blank line there, when it fits. Passages only."; the second line of the `verseTextStart` comment becomes "# The app uses this or the widest raised verse number plus the spaces of verseNumberGap or wideVerseNumberGap, whichever is larger."; and after `verseNumberScale: 0.65` add:

   ```yaml

   # Spaces between a verse number and the verse's first word, measured at the body size, when
   # every verse number in the row has 1 or 2 digits. Passages only.
   # Added 2026-12-26 (u4-service-builder code-generation, passage layout feedback 32-33)
   verseNumberGap: 2

   # The same when any verse number in the row has 3 digits (for example Psalm 119:100).
   # Added 2026-12-26 (u4-service-builder code-generation, passage layout feedback 32-33)
   wideVerseNumberGap: 1
   ```

   Both keys are required for every slide type laid out as a passage, with no fallback. No other file changes.

27. In `config/layout.yaml`, the second line of the `paragraphGap` comment becomes "# and quotes, and above the Spiritual Wisdom source line, or a blank line before a quote's source, when it fits." No setting changes; the app does not need this change to run (Added 2026-12-26, u4-service-builder code-generation, passage layout feedback 34: David's "Apply spacing logic for the reference line for the SPIRITUAL WISDOM AND PROFOUND SAYINGS slides as well").

## Data the Unit keeps

Shapes only. The files are in contract C9; both are written by a temporary file and a rename (NFR11), carry no `schemaVersion`, and keep every key they do not know (contract C9 rules).

```mermaid
erDiagram
  SERVICE ||--o{ ROW : "rows, in list order"
  ROW ||--o| HYMN_COPY : "a hymn row keeps one"
  ROW }o--|| SLIDE_TYPE : "names by key (Configuration)"
  HYMN_COPY }o--o| HYMN : "copy of (LibrarySync), by hymnId"
```

<!-- Text fallback: a Service has rows in list order. Each Row names one slide type by its key. A hymn row keeps one hymn copy, a copy of one shared Hymn found by its id. -->

(Diagram changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: the settings file keeps no name suggestions, R27.)

| Data | Where | Owner | Fields |
|---|---|---|---|
| Service | `service.json` in the app-data folder | `ServiceStore` (file), `ServiceBuilder` (content) | `serviceDate` (a date, no time), `rows` (in list order) |
| Row | inside the service | `ServiceBuilder` | `id` (a random id, stable for the row's life, the `RowId`), `type` (a slide-type key, contract C7), `settings` (below) |
| Row settings | inside the row | `ServiceBuilder` | by the type's editor: `title` (types with a Title field, R10), `passage` (passage, reference-passage and sermon), `hymnId` and `hymnCopy` (hymn), `items` (text-blocks: a list of Markdown texts, one per item), `text` (catechism: one Markdown body, Q13), `text` and `source` (quote), `names` (schedule: a name per role placeholder key; a name left empty is not kept, Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes), `speaker` (sermon), nothing for static (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: the Sermon keeps a title, a speaker and a passage) |
| Hymn copy | inside a hymn row | `ServiceBuilder` | `title` and `blocks` (each its lines) of the hymn as last seen (Q6 A) |
| Settings file | `settings.json` | `UserSettings` | `userName` (U2), `theme` (`light` or `dark`, light at first), `deleteLastWeeks` (on at first), `windowBounds` (x, y, width, height). There is no `nameSuggestions` (R27); a `nameSuggestions` key an earlier build wrote is kept as a key this app does not know, and is not used (contract C9 rules) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8) |

No copy of an unreadable service file is kept (R5). (Changed 2026-12-25, u4-service-builder code-generation, review-01: the `service.json.bad` row is removed.)

Passage text is never saved: the service keeps the passage field as typed, and the text fetched for a check stays in memory for the session only (FR5.11).

## Workflows

### W1. Opening the main window

1. After start-up (U2), the app reads `service.json` (R4).
   - No file: a new service from the default slide list (W2 steps 2 to 4), with no question.
   - A file that reads: the service as it was left, with its date (AC3.4.1). A date before today shows the past-date line (R7).
   - A file that cannot be read or is corrupt: it is deleted when it can be (otherwise the next save overwrites it), a new service starts from the default slide list, and the app says once "Your saved service couldn't be opened, so a new one was started." (Q7 A; R5). (Changed 2026-12-25, u4-service-builder code-generation, review-01.) It says it in a small dialog over the main window when the window opens, never in the bottom bar (R5) (Changed 2026-12-26, u4-service-builder code-generation, review-02 answers).
2. Each row's warning is worked out (R9). A row whose type is no longer in `slide-types.yaml` stays in the list with its warning (R6).
3. Each hymn row is matched with the shared library (R12). The schedule's roles start being read from the slide template in the background, once for the session, so a Next Week's Schedule row opened later shows its fields at once; a row opened while the read runs waits for it. A failed read here shows nothing, and the next schedule row shown reads again (`frontend-components.md` ScheduleEditor) (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 22: David's "Can we also preload the Next Week Schedule as well. Everytime I open it on the first time, I need to wait for things to load before making any edits").
4. The main window opens at its saved size and position, or at 1100 by 700, centred, the first time; the minimum is 900 by 600 (interaction-spec.md, Window size). A saved position that is off every screen is moved onto the main screen.
5. Nothing in the app scrolls sideways: the editor panel, its text boxes, the slide list and the dialogs scroll only up and down, and the editor panel is always as wide as the window leaves it, so it narrows with the window and its text wraps again (`frontend-components.md` MainWindow, Scrolling) (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 21: David's "shrinking the window width does not shrink the right edit UI (it continues outside to the right)"). The main window uses the saved theme, already applied before the start-up screen showed (R25) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). The right end of the bottom bar shows the sign-in status, a green dot and "Signed in with Google" (R35). There is no greeting (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4).
6. A start-up note from U2 ("Couldn't check for hymn updates", "Ask the developer for a new setup file." or "A newer version of AutoPPT is needed…") shows at the left of the bottom bar, after Settings (FR1.4). It stays in the bottom bar; only the results of Check for updates show in Settings (W8) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4). A Check for updates that works clears "Couldn't check for hymn updates" from the bottom bar; the other start-up notes stay (W8 step 6) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). A saved service that could not be opened does not replace the start-up note: its line shows in its own dialog (step 1, R5) (Changed 2026-12-26, u4-service-builder code-generation, review-02 answers).

### W2. New service

1. The user chooses New service. The app asks "Start a new service? Everything typed in this service will be cleared." with Cancel as the default button and Escape cancelling (Q3 A; R3). Cancel changes nothing.
2. On confirm, the rows come from `presets/normal.yaml` in order. A preset row whose key is not in `slide-types.yaml` is skipped and logged (contract C7), and the rest load.
3. Each row gets a new id and empty settings, except its title: the preset row's title, else the type's `defaultTitle`, else empty (R10).
4. The date is the coming Sunday: today if today is a Sunday, else the next Sunday, in the computer's time zone (`ServiceDates`, AC3.1.1).
5. Nothing is copied from the earlier service or any PPT (AC3.1.3), and the service is saved (W5).
6. The rows that warn until they are filled (R9) keep Make slides off until every warning is gone (R16) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11).

### W3. Editing the service

- **Select a row:** its editor shows on the right (`frontend-components.md`). Selecting by keyboard moves focus to the editor's first field; selecting with the pointer keeps focus in the list.
- **Add:** "+ Add slide" lists the slide types (R11). The new row goes after the selected row (at the end when none is selected) and is selected. Any type can be added more than once (AC3.2.3).
- **Remove:** takes the selected row out of this service at once, with no question (Q3 A); the next row is selected.
- **Move:** dragging the row, Move up and Move down, or Alt+Up and Alt+Down (AC3.2.2). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: the row has no drag handle)
- **Type in an editor:** the row's settings and summary change at once, and the service is saved (W5).
- **Change the date:** the date picker sets `serviceDate`; the past-date line goes away when the date is today or later (R7).

Every change is saved (W5), and can be undone (R32). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback)

### W4. Checking a passage field

1. When a passage field loses focus with text in it, the app splits it on `;` and fetches each piece through `BibleSource.passage`, off the Swing thread (interaction-spec.md, Passage field). The field and its row show no passage text (Q2 B).
2. A piece that is `NotFound` gives the row the warning "We couldn't find '[piece]'"; `TooLarge` gives "This passage is too long for one request. Choose a shorter passage." (R9).
3. A lost connection shows the connection cover; any other failure leaves the row with no warning, because Make slides checks every row again (FR12.3).
4. When the field changes again, its earlier check result no longer counts; only the result for the field as it is now is shown (R8). The earlier result is kept for its row and its text, so when undo puts that text back, its warning shows again with no new check (R8, R32) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

### W5. Saving the service

1. Every change saves the whole service through `ServiceStore`, off the Swing thread: a temporary file, then a rename (NFR11).
2. One save runs at a time. Changes made while a save runs are written by one more save right after it, with the service as it is then, so the file always ends up holding the latest state.
3. A save that fails (a full disk, a folder that can't be written) keeps the previous good file. The first failure opens the error dialog once with "Your changes couldn't be saved on this computer. Check that the disk has free space. What you typed stays in the window." After that, the bottom bar says "⚠ Changes not saved", each change tries again, and the line goes away at the next save that works (Q8 A; R13).
4. Closing the main window waits for a save in progress and makes a last save, then saves the window size and position in `settings.json`. A save counts as in progress until its end has reached the window, so when the window closes while a save runs, the last save waits for it and runs exactly once, and the app quits only after the last save has written (or failed, R13) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

### W6. Making slides

1. The user clicks Make slides, or presses Space while it has the focus. It has no keyboard shortcut and is not the main window's default button, so Enter never starts it. It is off while a run goes, when the service has no rows, while any row shows a warning, and while no row has anything to make (R16; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: off with nothing to make). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: off while a row shows a warning) It stands out: it is filled with the theme's accent colour, with white text (R25), and while off it looks like any other button that is off (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9).
2. `ServiceBuilder` builds the `RunRequest`: the template id from the configuration, the service date, and each row in list order (R14). The progress dialog opens over the main window and blocks it (M4).
3. `MakeSlidesRun` (U3) runs: the template read, the row checks of R22, the settings check, then each row fetched and laid out. Every row that can't be made is a Problem, the rows that checked out fine are Skipped, and no PPT is made (FR12.3, U3 Q11).
4. When every row checked out: copy, clear the notes, write each row, finish and mark finished (U3). The copy is named from `app.yaml`'s `pptName`, each `{date}` being the service date as yyyy-MM-dd, for example "Sunday Worship 2026-12-27"; a missing or blank `pptName` is a missing setting found by step 3's settings check, so the run stops before the copy (FR12.9, change 25) (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: David's "Use "Sunday Worship {date}" from app.yaml"; Drive named it "Copy of" the template's name). When every row checked out but no row has anything to make, the run ends before the copy with nothing to make, and makes, moves and opens nothing (R37) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).
5. After a run that finished with a PPT, the clean-up runs inside the run, before `runEnded` (W7, R24). When the run has ended, the PPT opens in the default browser, and the dialog offers Open in browser and Copy link (AC12.1.1).
6. The progress dialog shows each event as it comes (R17 to R19, R37; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). When the run ends, Close is on and the default button; a stopped run may also offer Try again or Sign in again (R20).

(Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: a finished run no longer saves the schedule names as suggestions; step 7 is removed with the name suggestions, R27.)

### W7. Clean-up after a finished run (SlidesCleaner)

Only a run that FINISHED with a PPT (every row Done, the Chinese Monthly Scripture row included; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27) runs this, inside `MakeSlidesRun`, after `markFinished` and before `runEnded`; each line it says goes into `RunOutcome.notices` (FR12.4, FR12.5, R24). An unexpected error after `markFinished` still runs it, once, and the run still ends Finished with its link and these lines (Changed 2026-12-26, u4-service-builder code-generation, review-02 answers: David's "Yes to both recommendations"; such a run ended Finished with no clean-up):

1. When "Delete last week's slides when I make new ones" is on: `mostRecentEarlier(justMade)` finds the user's newest earlier file marked `autoppt = slides` by `createdTime`, owned by the user and not the one just made; `moveToTrash` moves it. The summary says "Last week's slides ('[name]') were moved to the Trash. You can restore them from there for 30 days." When none is found, nothing is said. A failure says "Last week's slides couldn't be moved to the Trash." and changes nothing else (contract C11).
2. Always: `leftoversInProgress(justMade)` finds the user's own files still marked `autoppt = in-progress`, and each is moved to the Trash by id. A file already gone counts as moved. A failure says "An unfinished PPT from an earlier run couldn't be moved to the Trash. It will be tried again next time." once, and changes nothing else (contract C2, "End of every FINISHED run").
3. A file shared by someone else is never found or moved (AC12.3.3). A stopped run, or a run that made no PPT (a run with nothing to make included, R37; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12), runs none of this, so last week's PPT is never lost without a new one (AC12.3.2).

### W8. Check for updates

(Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4: Check for updates is a button in Settings, and its results show there.)

1. The user chooses Check for updates in Settings (W9). While it runs, the button is off and the line next to it says "Checking for updates…" (AC7.6.1).
2. `LibrarySyncPort.refresh()` downloads only the changed files. When it returns `fullDownloadNeeded`, `firstDownload` runs with a blocking progress dialog, "Downloading the shared library…", like U2's step 4: over Settings while Settings is open, otherwise over the main window.
3. When it ends, the line next to the button says "Hymns are up to date." for a success, whether or not new or changed hymns came with it; it is the one success line (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5); "A newer version of AutoPPT is needed…" when `tooNew` is not empty, "Ask the developer for a new setup file." for `KeyRejected`, "The internet connection was lost" with the cover for `ConnectionLost` (the download dialog, when it was open, closes, and the cover shows over Settings while Settings is open and can be used there; Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes), and "Couldn't check for hymn updates" for every other failure; the cached copy stays in use on every failure (FR7.8). The button is on again.
4. After a success, the configuration is read again when files under `config/` changed, every hymn row is matched again (R12), and every row's warning is worked out again (R9). The hymn picker's list is filled again from the library, so "No hymns yet. Open Settings and choose Check for updates." goes away when hymns arrive (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
5. The check runs in the main window's view model, not in Settings, so closing Settings does not stop it. A check still running when Settings closes finishes in the background and does steps 3 and 4 as usual. Each time Settings opens, its result line starts empty, or says "Checking for updates…" while a check still runs (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up: David's "Yes, show Checking for updates..."): a check's result shows only if the check ends while that Settings window is open, so a result never comes back in a later opening (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: David's "I don't want to see the message again when I reopen the settings window"; its line showed the next time Settings opened).
6. None of these lines shows in the bottom bar. A check that works clears the start-up note "Couldn't check for hymn updates" from the bottom bar (W1 step 6), whether its line is "Hymns are up to date." or "A newer version of AutoPPT is needed…", because the library was reached either way. A check that fails leaves that note. The other start-up notes, "Ask the developer for a new setup file." and "A newer version of AutoPPT is needed…", stay after any check. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: David chose that a check that works clears the note.)

### W9. Settings

1. Settings opens as a modal dialog from the Settings button at the left of the bottom bar (M6). Close is the default button and Escape closes it. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4)
2. "Delete last week's slides when I make new ones" is saved when it is ticked or unticked.
3. The name is saved when Settings closes, and hymn saves use it later (AC14.1.2). A name left empty keeps the saved name. Nothing on the main window shows the name. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4)
4. The theme applies at once and is saved (R25).
5. Replace setup file opens a file chooser. The chosen file goes through U2's step 1 checks (`SetupService`, FR2.9) off the Swing thread, and the result shows in its own dialog: "✔ Setup file replaced." or the plain reason from the checks, with the old file still in use (M8c, AC2.3.3).
6. Sign out of Google removes the saved sign-in (`GoogleAuthPort.signOut`), closes Settings and opens the sign-in-again step (M8b). A successful sign-in returns to the main window with the service as it was.
7. The version shows at the bottom: "AutoPPT 1.0.0", the same as on the start-up screen and in the support details (AC14.2.1).
8. Reload all hymns is not in U4's Settings; U5 adds its button (FR14.5).
9. Check for updates is a button in Settings, with its result line next to it (W8). (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4)

## State machines

### SM1. The service file when the app opens

```mermaid
stateDiagram-v2
  [*] --> Reading
  Reading --> Loaded: the file reads
  Reading --> Fresh: no file
  Reading --> Recovered: the file cannot be read or is corrupt
  Recovered --> Fresh: deleted when possible, message shown once
  Loaded --> Open
  Fresh --> Open: default slide list, coming Sunday
  Open --> Open: a change is saved (SM2)
  Open --> Fresh: New service confirmed
```

<!-- Text fallback: Reading leads to Loaded when the file reads, to Fresh when there is no file, and to Recovered when it cannot be read or is corrupt. Recovered deletes the file when it can, says so once, and goes to Fresh; a file that could not be deleted is overwritten by the first save. Loaded and Fresh go to Open. In Open each change is saved; a confirmed New service goes back to Fresh. -->

(SM1 changed 2026-12-25, u4-service-builder code-generation, review-01: an unreadable file is deleted, not kept as `service.json.bad`.)

### SM2. Saving

```mermaid
stateDiagram-v2
  [*] --> Saved
  Saved --> Saving: a change
  Saving --> Saved: written, no change waiting
  Saving --> Saving: written, a change waiting
  Saving --> Failing: the write fails (error dialog the first time only)
  Failing --> Saving: a change
  Failing --> Saved: a later save works (the line goes away)
```

<!-- Text fallback: Saved goes to Saving on a change. Saving goes back to Saved when the write works and nothing is waiting, or saves again when a change came in. A failed write goes to Failing; only the first failure opens the error dialog, and the bottom bar says Changes not saved. From Failing a change tries again, and a save that works returns to Saved and removes the line. -->

### SM3. A hymn row

```mermaid
stateDiagram-v2
  [*] --> NoHymn
  NoHymn --> Shared: a hymn is chosen
  Shared --> Shared: the library changes; the copy is refreshed
  Shared --> CopyOnly: the hymn is no longer in the library
  CopyOnly --> Shared: the hymn is back, or another is chosen
```

<!-- Text fallback: a new hymn row has no hymn and warns Choose a hymn. Choosing a hymn makes it Shared: it uses the shared version and keeps its copy up to date. When the hymn is gone from the library the row is CopyOnly and uses its copy, with the line that it is no longer in the shared library. If the hymn comes back, or another is chosen, the row is Shared again. -->

### SM4. A Make slides run, as the progress dialog shows it

```mermaid
stateDiagram-v2
  [*] --> Running
  Running --> FinishedWithPPT: every row Done
  Running --> NoSlides: a row was a Problem
  Running --> NothingToMake: every row checked out, none has anything to make
  Running --> Stopped: a stop (connection, sign-in, template, Drive full, a failure after the copy)
  FinishedWithPPT --> CleanUp
  CleanUp --> Ended
  NoSlides --> Ended
  NothingToMake --> Ended
  Stopped --> Ended
```

<!-- Text fallback: a run starts Running. It ends FinishedWithPPT when every row is Done, then runs the clean-up of W7. It ends NoSlides when a row was a Problem: the others are Skipped and nothing is made. It ends NothingToMake when every row checked out but none has anything to make: every row is Done, nothing is copied, written, moved or opened, and no clean-up runs (R37). It ends Stopped when it cannot go on; the rows not yet done are Skipped. Each path ends with Close on and the default button. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: the NothingToMake ending is added.) -->

A row in the dialog goes Waiting, then In progress from when work on it begins, then one of Done, Problem or Skipped (U3 Q14, contract C3) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: To do in Google Slides is gone). Several rows can be In progress at once, because every row is checked before any is written (U3 Q16).

## Rules

### The service

- **R1. One service.** The app keeps one service, the one being built. Opening the app shows it as it was left (AC3.4.1). There is no list of services and no copy from earlier services or PPTs (FR3.3).
- **R2. The default slide list.** A new service, and New service, start from `presets/normal.yaml`, the only preset; there is no order or preset choice anywhere (FR3.3, AC3.1.2). The list has a Supplications row right after the Spiritual Wisdom row (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). The Holy Communion slides are not in it and are added with "+ Add slide".
- **R3. New service asks first.** New service asks "Start a new service? Everything typed in this service will be cleared." with Cancel as the default button and Escape cancelling. Remove acts at once (Q3 A).
- **R4. The service file.** `service.json` holds the date and the rows (contract C9). It is read once when the main window opens and written after every change (W5). An older file that has keys this app does not know is read and written back with them (contract C9). A value of the wrong type under a key the app knows (for example a number among a row's items, or settings that are not an object) is dropped on load and logged with the row's place and the key, never the value, and the next save writes the row without it; the app is the file's only writer (Changed 2026-12-26, u4-service-builder code-generation, review-02).
- **R5. An unreadable service file** (one that cannot be read, or is damaged, edited by hand, not a JSON object, or has rows that are not a list) is deleted when it can be, and a new service starts from the default slide list; the app says once "Your saved service couldn't be opened, so a new one was started." in a small dialog over the main window as it opens, with OK as the only button and the default, and Escape closing it; it never shows again in that session, and the bottom bar keeps the start-up note (W1 step 6) (Changed 2026-12-26, u4-service-builder code-generation, review-02 answers: David's "Yes to both recommendations"; the line was in the bottom bar and hid the start-up note). A file that cannot be deleted is overwritten by the next save. No copy of it is kept. A row inside a readable file that has no id or no type is dropped and logged; the rest of the service loads (Q7 A). (Changed 2026-12-25, u4-service-builder code-generation, review-01: David's answer to review finding R-01, "Yes, drop attempts to recover or save service.json, and start fresh if it cannot be read or is corrupt.", replaces the rename to `service.json.bad`.)
- **R6. A slide type that is gone.** A row whose type key is not in `slide-types.yaml` stays in the list, named "Slide no longer available" (never its key or its saved title; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3), with the warning "⚠ This slide type is no longer available. Remove this row." Its settings are kept unchanged, it has no editor (the right panel shows the warning), and Make slides is off until it is removed (R16; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). The run's own check makes it a Problem with the same words (Q7 A, R22).
- **R7. A date that has passed.** A saved date before today, in the computer's time zone, is kept, and a line under the date says "This date has passed. Choose New service to start this week's service, or change the date." The line goes away when the date is today or later (Q4 A).
- **R8. A check result belongs to its row and its text.** The result of a passage check (W4) is kept with its row and the field text it was made for, in memory for the session only. It counts only while that row's field holds that text: when the text changes, the result no longer shows, and when the field holds that text again, for example after undoing New service or a passage change (R32), the row's warning comes back with no new check. A result that comes back for text the field no longer holds is ignored. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes: a result was dropped when the text changed.)

### Rows and editors

- **R9. Row warnings** show in the list (the amber warning icon in place of the green Done icon, R33; a screen reader hears the reason with the row) and, with the reason, in the editor, before Make slides (FR3.6, FR15.2) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). The reasons, in this order, the first that applies:
  1. the type is gone (R6); or the type lacks a setting the editor reads, its `name` (R11), the `titleMaxLength` of a type the run titles (R10), or the `numberedItems` of a type whose editor is `text-blocks` (R15): "A setting is missing from the shared library. Ask the developer." The editor still shows the row's fields (such a type without `numberedItems` shows its items unnumbered, with the Numbered list button), and Make slides is off while the warning shows (R16) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). A missing setting that no editor reads still stops the run at its settings check (FR13.3a);
  2. a hymn row with no hymn: "Choose a hymn" (AC3.3.1);
  3. a passage or reference-passage row with an empty field: "Choose a passage" (AC5.5.2); a Sermon row's empty passage field gives no warning (R34) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9);
  4. the last passage check found a piece `NotFound`: "We couldn't find '[piece]'", or `TooLarge`: "This passage is too long for one request. Choose a shorter passage." (AC5.5.1);
  5. the row still needs something typed (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). A Catechism body and a quote are Markdown, so each counts as empty when it shows nothing on a slide, by the same rule as a text item (R15), for example only `****` or `---` (Changed 2026-12-26, u4-service-builder code-generation, Step 20 review answers: David's "if markdown renders as empty, it should validate any non-empty constraint"):
     - a Catechism row with an empty body: "Type the catechism.";
     - a Spiritual Wisdom row with an empty quote: "Type the quote." An empty source is fine;
     - a Sermon row with an empty title or an empty speaker: "Type the sermon title and speaker." An empty passage is fine and makes no passage slides (R34);
     - a Next Week's Schedule row with no name under the template's roles: "Type at least one name." Once the schedule editor has read the template's roles (`frontend-components.md` ScheduleEditor), only the names saved under those roles count, so a row whose only names are for roles the template no longer has warns; until the roles are read, every saved name counts. The run counts them the same way, against the template's roles it has read (R22) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes: every saved name counted).
  An Announcements or Supplications row with no item that has text has no warning and shows the green tick; it makes no slides (R15). In a new service, both Catechism rows, Spiritual Wisdom, Sermon and Next Week's Schedule rows warn until they are filled, as the hymn and passage rows do (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: an empty Announcements or Supplications row no longer warns).
  While any row shows a warning, Make slides is off, and its tooltip says "Fix the rows marked ⚠ first." (R16, M2a). When no row shows a warning but no row has anything to make, Make slides is off too, with the tooltip "Add something to make first." (R16) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). The run still checks every row again (R22, FR12.3); its own Problems are for what only the run finds, such as a passage that is not found when it is fetched, and a stop (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: a warning turns Make slides off).
- **R10. Titles.** A row has a Title field when its type's `editor` is `passage`, `text-blocks`, `catechism`, `quote`, `header`, `sermon` (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) or `title-only`, except the Opening Passage, whose template slide has no `{Title}`: the editor knows it by the tag `autoppt:opening-passage`, the same rule the run's settings check uses (`SettingsCheck`). The `reference-passage`, `hymn` and `schedule` editors and the static types never show one (a reference-titled passage's slides are titled with the reference, and a hymn's with its own title). The Title field does not depend on `titleMaxLength` being there: a type that shows one but has no `titleMaxLength` keeps the field, with no length limit, and the row warns that a setting is missing (R9). A new row's title is the preset row's title, else the type's `defaultTitle`, else empty. Every `defaultTitle` in `slide-types.yaml` and every `title` in `presets/normal.yaml` is written in title case, for example "Bible Verse Memorization", "Bible Verse Memorization (Next Week)", "Monthly Scripture" and "Spiritual Wisdom and Profound Sayings", so a new row's Title field shows its title that way. "Catechism (this week)" stays as it is, and Chinese Monthly Scripture keeps 本月金句. The Sunday Service Header's default title is "Sunday Service" and the Worship Header's is "Worship". A row saved earlier keeps its title as it was saved; New service brings the new titles. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8) The editor stops typing past `titleMaxLength` characters (counted as Unicode code points) and shows the title as typed; the slides show it in capitals (FR4.5, U3 Q33 A). Every `titleMaxLength` in `slide-types.yaml` is 50, except the Sermon's 120 (R34), so a title such as "THE WESTMINSTER SHORTER CATECHISM Q&A #85" (41 characters) fits (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). A pasted title longer than the limit is cut at the limit.
- **R11. Slide type names and "+ Add slide".** Each slide type's `name` in `slide-types.yaml` is what the app shows for it in the slide list, in "+ Add slide" and as the heading of its editor; it is required on every type, with no fallback (Q10 A, FR13.3). A row in the slide list is named by its type's `name` only, never by its typed title: two Bible Passage rows are both "Bible Passage", told apart by their passages. At the right of the row, right aligned, the list shows the row's main setting: a passage or reference-passage row its passage as typed, a hymn row the hymn's title, a text-blocks row the number of its items that have text (R15), "(5)" (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes: every item was counted), a Catechism row the first line of its body that shows something on a slide, as plain text with the Markdown marks left out, and nothing when the body shows nothing (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: David's "Let's make the catechism preview on the left bar show the body, not the title"; it showed the typed title), a header row its typed title, the Sermon row its sermon title, a Spiritual Wisdom row its quote's source (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5), and Chinese Monthly Scripture "✎"; static and schedule rows show nothing there. A hymn row with no hymn shows nothing there either: only its warning (R9). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: the list showed a row's typed title, and "Hymn: [title]" or "Hymn: (none chosen)" for a hymn row.) The row's name is always shown in full. The setting at the right shows at most 20 characters (counted as Unicode code points); a longer one is cut there with "…". When a row is too narrow for both, the setting is cut shorter still, with "…", and the name stays whole. A screen reader hears the full setting with the row, and the support details keep it whole (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). The progress dialog shows the setting the same way, cut at 20 characters in the same grey, and its screen reader hears it whole (R17) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 25: the progress dialog showed it whole). The list is at least as wide as a row with the status icon, the longest slide type `name` in `slide-types.yaml` and a 20-character setting ("1 Corinthians 13:4-7"), measured with the list's own font and padding, and never under 320 pixels, so a long passage seldom widens it; a wider row still widens it, up to 450 pixels, or to that least width when it is wider (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: David's "Can we make the minimum width of the left slide box wider"). The setting is drawn in a muted grey taken from the FlatLaf theme, readable in the light and the dark theme, with at least 4.5:1 contrast on the list's background. On a selected row the name and the setting both use the selection's text colour. The name keeps its look. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8) The progress dialog and the support details name a row the same way (R17, R26) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). Monthly Scripture is its own slide type, `monthly-scripture` (name "Monthly Scripture", default title "Monthly Scripture"; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: the default title is in title case, R10), laid out and edited as a passage, so the default slide list's Monthly Scripture row is named "Monthly Scripture", with its passage at the right. A service saved earlier keeps its Monthly Scripture row as a Bible Passage row with its title, and it still makes the same slides; New service brings the new row (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). The menu lists every type that has a name, in file order, the static types under "Static slide ▸", with Call to Worship and the Sermon each its own entry (Q11 A, AC4.1.1; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). A type with no `name` is left out of the menu and logged with the file, the type and the key. A row whose type has no name (from the default slide list or a saved service) is named "Unnamed slide" (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: never its saved title), with the warning "⚠ A setting is missing from the shared library. Ask the developer."; Make slides is off while it shows (R16; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11), and the run's own check makes it a Problem with the same words (R22). A static row says "This slide is copied as it is and has no settings." (AC4.1.2). Next week's rows are empty in a new service like every other row (AC4.1.3).
- **R12. Hymn rows.** A hymn row keeps the hymn's id and a copy of its title and blocks as last seen (Q6 A). Whenever the library is read (opening the main window, after Check for updates), each hymn row is matched by id with `cachedHymns()`:
  - found: the row uses the shared version and its copy is refreshed to it;
  - not found: the row uses its copy, and the editor says "This hymn is no longer in the shared library. Its lyrics are kept for this service." (FR7.7).
  The picker is read-only: choosing a hymn shows its lyrics and nothing can be typed into them; editing, saving and New hymn come with U5 (unit-of-work.md U4, review A-05).
- **R13. Save failure.** As W5 step 3 (Q8 A). The "Changes not saved" line and the error dialog never say "file", "disk path" or any technical word beyond the message. When the hymns or the settings could not be read as the main window opened, so `service.json` was never read, the app never writes `service.json` in that session (a good saved service is never replaced); after the operator's first change the bottom bar shows "⚠ Changes not saved" and keeps it for the rest of that session, with no dialog (David: "Yes, show Changes not saved"). (Changed 2026-12-25, u4-service-builder code-generation, review-01)
- **R14. What a row hands the run.** For each row in list order, `ServiceBuilder` builds `RunRequest.Row`: the row id, the type key, the title (empty for types with none), the passage field as typed, the hymn (R12: the shared version, or the copy when the hymn is gone; empty when none is chosen), the text of a Catechism or quote row, a text-blocks row's items each kept apart (R15; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5), the quote's source, the schedule names by placeholder key, and the Sermon's speaker; and, once for the request, the delete-last-week option from `UserSettings` (R24). A text-blocks row hands only its items that have text: an item with no text is left out, numbered or not (R15) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). A text-blocks row hands its items one by one and no text: its items are no longer also joined into one text (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). A reference-titled passage row hands no title: its slides are titled with the reference (FR5.2). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
- **R15. Text items.** A row whose type's editor is `text-blocks` (Announcements, Supplications) hands its items that have text to the run in order (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: an item with no text is left out, numbered or not), each kept apart from the next, so the layout knows where each item starts. An item has text when its Markdown shows something on a slide. Spaces (no-break and other Unicode spaces too), invisible format characters such as a zero-width space, emphasis marks with no words (`**`, `****`), a horizontal line `---`, a lone `>` or `#`, and a link with no words show nothing, so an item made only of these has no text: it makes no slide, takes no number and is not counted in the slide list's "(n)" (R11). A row whose items are all such items is like an empty row: no warning and no slides. The slide list, Make slides (R16), what a row hands the run (R14), the run and the layout all use this one rule (U3 BR5.7) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). Each item starts its own slide and never shares a slide with another item. An item too tall for one slide still continues on more slides, split between paragraphs, then at sentences, and every one of its slides has the row's title (FR9.3; U3 BR5.1, BR5.7). This is how every `text-blocks` row is laid out, not a slide-type setting. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: David's "For announcements (and supplication if not already), each entry/item should be put on a new slide, I see that in announcements that 2 items are put into 1 slide".) A row with no item that has text makes no slides at all: it has no warning, shows the green tick, and the progress dialog shows it Done (R9, R17). Items are added one at a time with "+ Add item", or several at once with "Paste several…" (R36) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: David's "both Announcements and Supplication can show ✅ if empty. If either is empty, do not generate the respective slides (no empty slides)"). When the row's type has `numberedItems: true` (Supplications today), the app numbers the items: each item starts with its number, "1. ", "2. ", in item order, so the numbers count 1, 2, 3 across the slides (FR9.3, FR9.6, Q9 A). A number the operator typed at the start of an item's first line ("1." or "1)", then a space or the end of the line) is replaced by the app's number, so each item shows one number; a number later in the item, or one that is not a list number such as "1.5 million", stays (Added 2026-12-26, u4-service-builder code-generation, Step 20 review answers: David's "1 yes"). A numbered item keeps its number whatever it starts with: before a quote, a heading or code, the number is on the same line as its first text; before a list, the number is on a line of its own, kept on the same slide as the list. Blank lines before an item's first text are left out, so they never part the number from it (U3 BR5.2) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). Only the items that have text are numbered: an item with no text gets no number and no slide, so the numbers always start at 1 and have no gaps. For example, the items "For the sick", an empty item and "For the missionaries" make two slides numbered 1 and 2. The editor keeps the empty box as it is, with its label, and the saved service is unchanged (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). Every later line of an item, a second paragraph included, is indented by the width of its number marker ("1. " is 3 spaces, "10. " is 4), so it stays under that item's number; an empty line between paragraphs stays empty. Those boxes have no Numbered list button (frontend-components.md TextEditor). `numberedItems` is required on every type whose editor is `text-blocks` and nowhere else; such a type in the service without it is a missing setting at Make slides (FR13.3a). A Catechism row (editor `catechism`, Q13) has one title and one body, never more than one: the body is handed to the run as it is, and its slides are laid out as text blocks (`layoutKind: text-blocks`), so `numberedItems` does not apply to it and it needs none. The this-week and next-week Catechism rows of the default slide list are two rows, each with its own title and body (FR9.4). A quote has one text. Under every text box (an item, the Catechism body, the quote) the editor warns while the text holds something the slides cannot show as written: "⚠ Some of this can't be shown on the slides and will appear as plain text." for a heading, a quote mark, code, HTML, an image, a pasted table, or two or more bold or italic marks in a row left unpaired in a text that has words (`a ** b`, `a *** b`, `Name: ______`; a single `*` or `_` does not count); and "⚠ Some of this won't show on the slides." for a link, bold or italic part with nothing to see (`[](example)`, `[ ](x)`, `** **`), for a horizontal line (`---`, or `***` alone on a line), which the slides leave out (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31: a horizontal line had the plain-text line), and for unpaired marks in a text with no words (`**`, `__`, `****` alone), which makes nothing (Changed 2026-12-26, u4-service-builder code-generation, review-03 answers: David's "For the questions, go with your recommendations"; a lone `**` or `__` had the plain-text line), by the same rule as the empty checks (R9). Whether the text has words is decided for the whole box: in a box with words, a line of only marks is written on the slide as it is, so it gets the plain-text line. With both, only the first shows. The line is in the editor only: it does not keep Make slides off and adds no ⚠ in the slide list (FR9.2, AC9.1.2, `frontend-components.md` TextEditor) (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 30: David's "The "Some of this can't be shown on the slides and will appear as plain text" warning seems to render with 3+ "*", but "**" doesn't show it nor [](example). Can we improve the empty rendering detection?").
- **R16. Make slides is on** only when the service has at least one row, no run is going, no row shows a warning (R9), and at least one row has something to make (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). While it is off because a row shows a warning, its tooltip says "Fix the rows marked ⚠ first." While the service has rows and none of them shows a warning but none has anything to make, it is off with the tooltip "Add something to make first." A row has something to make when it makes at least one slide; every row does except an Announcements or Supplications row with no item that has text (R15), so this happens only when every row is such a row. When both could apply, "Fix the rows marked ⚠ first." wins. With no rows it is off as before (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). In a new service, the rows that warn until they are filled keep it off (W2 step 6). It comes on as soon as the last warning goes, when a row has something to make (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). Pressing it while a run goes does nothing, because the button is off and the progress dialog blocks the window (AC3.5.1, FR3.9). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: David's "Disable Make slides button as long as there's a "!" state"; this replaces the rule that a warning never turns Make slides off.)
- **R36. Edit all items.** In the Announcements and Supplications editor, "Edit all…" beside "+ Add item" opens the dialog "Edit all items" (`frontend-components.md` PasteSeveralDialog). It opens holding the row's items as they are now, one blank line between them, with the cursor at the top; the app's Supplications numbers are not in it. Done replaces the row's whole item list with what the box holds, split as below, as one undo step (R32); Done with the box as it was filled changes nothing, saves nothing and makes no undo step; a box left empty or blank removes every item. Items with no text are not put in the box, and the spaces at an item's ends are trimmed. Done with the box exactly as it opened is never split, so an item with a blank line inside stays one item; once the box is edited, Done splits it as below and such an item comes back as two items. A grey note under the box says "A blank line starts a new item." (Changed 2026-12-26, u4-service-builder code-generation, review-03 answers: David's "For the questions, go with your recommendations"; an item with a blank line inside came back as two items after Done with no change.) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: David's "can we change `Paste several` to more of a bulk editer, where I can click again after pasting to see the full list of entries again"; it was "Paste several…", and Add added the parts after the existing items.) Done splits the text at blank lines: one or more lines that are empty or hold only spaces, no-break, other Unicode and zero-width spaces included. Each part has those characters stripped from its ends, and a part with no text is dropped (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes: only ordinary spaces counted). A single line break inside a part stays. The parts become the row's items, in order (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20). Cancel, Escape and the window's close button change nothing (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: the close button). (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: David's "A bulk add feature for announcements and supplications?") The dialog is 480 by 360. Tab in the box moves the focus to Done first, then Cancel, and Shift+Tab goes back the same way, to the box from Done, so a tab is never typed in the box (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes: Add first; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: Add is now Done). However the dialog closes, by Done, Cancel, Escape or the window's close button, the focus goes back to the "Edit all…" button (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20). A mouse wheel or trackpad swipe over an item's box that shows no scroll bar of its own scrolls the editor; a box that shows its own scroll bar scrolls itself. The same holds for the Catechism body, the quote and the hymn's lyrics (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: David's "it seems I can't scroll with swipe gestures or mouse wheel if my mouse is covering over the individual entry boxes").
- **R34. The Sermon.** One slide type, `sermon` (name "Sermon", layout kind `sermon`, editor `sermon`), holds a title, a speaker and a passage. Its row makes the Sermon Header slide on its `tag`, `autoppt:title-text 13`: the sermon title in capitals at the template size, never written small, and the speaker, with no date. Then it makes the passage slides on its `passageTag`, `autoppt:title-text 4`: each chapter's slides titled with its reference, with no reference line, as a reference-passage row (U3 BR2.6). An empty passage field makes no passage slides and is neither a warning nor a Problem. An empty title or an empty speaker is a warning, "Type the sermon title and speaker.", which keeps Make slides off, and the run's own check makes it a Problem with the same words (R9, R16, R22) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). The passage field is checked like every passage field (W4), with the same `?` help. `passageTag` is required on a type whose editor is `sermon` and nowhere else, and `SettingsCheck` checks it like `tag`. The type has `titleMaxLength: 120` for the sermon title, and `titleSmallScale: 0.8`, used only by the passage slides' reference titles. The default slide list has one `sermon` row where it had a Sermon Header and a Sermon Passage row. A service saved earlier keeps its `sermon-header` and `sermon-passage` rows as rows whose type is gone (R6) until the operator removes them; New service brings the new row. (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: David's "Let's actually combine sermon header and sermon passage into one slide type. If no passage is selected, we can skip generating the sermon passage slides")

### The progress dialog

- **R17. Row states.** Each row is listed with a symbol, a word and the row's name as the slide list shows it: the slide type's name, never the typed title, and at the right the row's main setting (R11), for example "Hymn" with "Love Incarnate" or "Sermon" with "The Light of the Wor…" (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 25). A row with no main setting (static and schedule rows, a hymn row with no hymn) shows the name only, and so does the Chinese Monthly Scripture row, whose slide-list `✎` is not shown here (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27). The row is laid out like the slide list (R11): the name at the left, never cut and wrapping when the dialog is narrow, and the setting at the right edge of the first line, right aligned, in the slide list's muted grey and cut at 20 characters with "…"; a screen reader hears the full setting. A Problem row's reason goes on its own line under the name (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: no To do row's instruction; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 25: David's "Can we use the same slide order formatting, for example, with the left-right alignment, coloring (grey for config), and showed config in the Making your slides window"; the setting followed the name after a space and was never cut). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5.) The states are Waiting (no symbol), In progress `⟳`, Done (a green tick icon), Problem (a red cross icon) with its plain reason, and Skipped `–` (contract C3, AC12.2.1). The Chinese Monthly Scripture row of a finished run is Done like any other made row, with no line under it; the reminder to add its picture is only in its slide's speaker notes (AC11.1.2) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: David's "Let's also remove the "add the Chinese verse picture to slide #" text in the Making your slides window after generation"; it was To do in Google Slides `✎` with "add the Chinese verse picture to slide N"). An Announcements or Supplications row with no item that has text makes no slides and is Done; it is not a Problem and not Skipped (R15) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). This holds in a run with nothing to make too (R37) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). The count reads "[n] of [N] rows finished", n being the rows no longer waiting or in progress. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2: Done and Problem show colour icons, R33) Every row has a state column of one fixed width: the colour icon of Done or Problem, or the text symbol of the other states in a cell as large as an icon (empty for Waiting), then the word. So the words of Waiting, In progress, Done, Problem and Skipped rows all start at the same place (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: no To do rows) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
- **R18. A run that made no PPT because of a Problem row** has the first line "⚠ No slides were made. Fix the rows marked Problem, then choose Make slides again." in the stopped-run layout: Open in browser and Copy link off, Close on and the default button, and nothing about last week's slides (Q5 A; AC12.2.2).
- **R37. A run with nothing to make.** Make slides is off while no row has anything to make (R16), so this is a safeguard. If a run still starts with nothing to make, it makes no PPT. The checks before the copy run as usual (the template read, the row checks of R22 and the settings check, W6 step 3), and when one of them finds a Problem or a stop, that ending shows instead (R18, R19). When they all pass and no row has anything to make, the run ends there: it copies no template, writes nothing, moves nothing to the Trash, runs no clean-up of last week's PPT (W7) and opens nothing. Every row shows Done (R17), and the run ends `FINISHED` with no link, no notices and no Try again (contract C3), so the dialog knows it from a finished run with no link and no Problem row. The first line is "Nothing to make: every row is empty.", with no icon, because nothing went wrong (R33). The rest is the layout of R18: Open in browser and Copy link off and no link, Close on and the default button, and no Try again, Copy details for support or Open log folder. (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: David's "Let's ahead with your recommendations")
- **R19. A stopped run** has the first line "⚠ The run stopped: [the stop's message]" (contract C2's table, for example "The internet connection was lost", "Please sign in with Google again.", "Your Google Drive is full", the share-the-template message, "Couldn't make a copy of the slide template. Try Make slides again." or "Couldn't make the slides. Try again. If it keeps happening, contact the developer."). The rows not yet done show Skipped and no link is shown (AC12.2.3, AC12.2.4). After a stop after the copy other than a lost connection, when `trashCopy` worked, `MakeSlidesRun` adds "The unfinished PPT was moved to the Trash." to the outcome's notices; after a lost connection, or when the Trash failed, nothing more is said, and the copy stays marked in progress for the next finished run (AC12.4.2, FR12.5: the requirements win over mockup M4c, which showed a line about it). A stopped run also offers "Copy details for support" and "Open log folder" (FR15.2). After a run stops for a lost connection, the connection cover shows over the progress dialog, which stays open under it, and the cover can be used there (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
- **R20. Buttons after a run.** Close is on and the default, and Escape closes the dialog (Escape does nothing while the run goes). A finished run with a PPT turns on Open in browser and Copy link. A run whose outcome has `tryAgain`, a stopped run or a run that made no PPT because of a Problem row (an ESV `KeyRejected` row, "Ask the developer for a new setup file.", contract C2), shows Try again, which closes the dialog and runs Make slides again with the service as it is now (AC12.2.5). When a row shows a warning by then, Try again closes the dialog and starts no run, as Make slides is off; the row's ⚠ and Make slides' tooltip say why (R9, R16) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). A run with nothing to make shows no Try again (R37) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). A stop for `SignInExpired` shows Sign in again, which opens the sign-in-again step (M8b) and returns to the main window after it (AC15.3.2).
- **R21. Messages come from the run.** The dialog shows the run's own words: the row reasons from `rowProblem`, and the stop's message, the Trash line of R19 and the clean-up lines of W7, all in `RunOutcome.notices`, which `MakeSlidesRun` fills before `runEnded`. The dialog adds none of its own except R18's first line, R19's "The run stopped:" prefix and R37's first line (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). After a stop, the first notice is the stop's message, shown only in the first line; every later notice is a summary line. After a finished run, or one that made no PPT, every notice is a summary line.

### The run (completing MakeSlidesRun)

- **R22. Rows that can't be made are found first.** Before the settings check, the run makes a Problem of every row whose type is no longer in `slide-types.yaml` ("This slide type is no longer available. Remove this row."), whose type has no `name` ("A setting is missing from the shared library. Ask the developer.", logged with the file, the type and the key; Q10 A), whose hymn is not chosen ("Choose a hymn"), whose passage field is empty ("Choose a passage"; not a Sermon row, whose empty passage field makes no passage slides, R34; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3), or that still needs something typed, with R9's words: a Catechism with an empty body ("Type the catechism."), a Spiritual Wisdom row with an empty quote ("Type the quote."), a Sermon with an empty title or speaker ("Type the sermon title and speaker."), or a Next Week's Schedule with no name under the template's roles, which the run has read from the template by then ("Type at least one name."; Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes: every role name empty) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). An Announcements or Supplications row with no item that has text is not among them: it is Done with no slides (R15, R17). When every row passes and no row has anything to make, the run ends with nothing to make (R37) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). Each of these reasons is also a row warning, which keeps Make slides off (R16), so this check is a safeguard; the Problems an operator sees are mostly the ones only the run finds, such as a passage not found when it is fetched (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). Each row gets the first of these reasons that applies, in this order. The settings check covers the other rows only. When it passes, those rows are fetched and laid out, so every problem shows at once (FR12.3, Q7 A). When it finds a missing setting, the run stops with "A setting is missing from the shared library. Ask the developer." before any passage is fetched (AC13.2.3): the rows already marked keep Problem, the rest show Skipped, and no PPT is made. This replaces U3's rule that a type not in the shared library stops the whole run.
- **R23. One run at a time.** `MakeSlidesRun` refuses a second run while one goes, as well as the button being off (FR3.9).
- **R24. Clean-up only after a finished run** with a PPT, as W7 says (FR12.4, FR12.5). `MakeSlidesRun` gets `SlidesCleanerPort` through its constructor (Guice), and the delete-last-week option through `RunRequest` (a new `deleteLastWeeks` field, read from `UserSettings` by `ServiceBuilder` when it builds the request, R14). The clean-up runs after `markFinished` and before `runEnded`, so its lines are in `RunOutcome.notices`; the PPT opens in the browser after `runEnded`. Its failures are lines in the notices and never change the run's outcome. Nothing in clean-up is retried. A run with nothing to make makes no PPT, so it runs no clean-up (R37) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).

### Settings, errors and wording

- **R25. Theme.** Light (FlatLaf Light) or dark (FlatLaf Dark), applied to every open window at once and saved in `settings.json`. At start, the app reads the saved theme from `settings.json`, a small local read, and applies it before the first window shows, so the start-up screen and the first-start wizard use it too; with no saved theme (or no `settings.json` yet) they are light (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: David's "dark mode in startup window"). Text contrast is at least 4.5:1 in both, measured on every screen U4 builds (AC18.4.2, NFR8). Make slides is filled with the theme's accent colour (FlatLaf's `Component.accentColor`) with white text: #2675bf at 4.80:1 in the light theme and #4b6eaf at 5.06:1 in the dark theme. Its hover and pressed shades are a little darker, so the white text stays readable; while it is off it looks like any other button that is off; it changes with the theme at once; and it is still not a default button (W6 step 1, R30) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). While it has the focus, a 2 px ring in the theme's text colour surrounds it, in the light and the dark theme, because the accent-coloured ring FlatLaf would draw barely shows against its fill (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). The parts the app keeps from one showing to the next, the connection cover, the editor panel's kept parts (such as the empty-service text while a row's editor shows) and the library download dialog, take the new theme before they next show, so a theme switch made while they were hidden reaches them too. After a theme switch the hymn picker keeps its search text, its undo and its component name (`hymn.search`) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
- **R26. Support details** (`ErrorModel`, FR15.3): "AutoPPT [version]", the operating system and its version, the Java version, the error code, the exception class name, and the affected row: its slide type's name with the row's main setting in brackets, as the slide list names it (R11), for example "Hymn (Love Incarnate)" or "Sermon (The Light of the World)"; a row with no main setting, and the Chinese Monthly Scripture row, has its name only, with no brackets; then the passage field as typed and the reference ESV returned when the row has a passage, never the passage text (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). It is passed through `Redactor`. For a stopped run the run supplies its part in `RunOutcome.support` (present only on a STOPPED run): the error code (`PortFailure.code()`, or `ErrorModel`'s `UNEXPECTED` for any other exception), the exception class name, and the row being written or checked when the run stopped, when there was one (its `RowId`, from which the dialog takes the row's name, main setting and passage field; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). The version, the operating system and the Java version are added by `ErrorModel`. No exception message and no stack trace. The error code is `PortFailure.code()` for a port failure; `ErrorModel` gives its own codes to the failures it owns (`SERVICE_SAVE_FAILED`, `SERVICE_READ_FAILED`, `UNEXPECTED`). This settles contract-summary.md's open question on who owns the codes.
- **R27. Name suggestions: removed.** The app keeps no schedule name suggestions and offers none. Each role in the Next Week's Schedule editor is one plain text field, with no drop-down (`frontend-components.md` ScheduleEditor). The number R27 is kept so references to it stay valid. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: David's "for Next Week's Schedule, do not use a dropdown for the inputs, use a simple raw text input"; nothing shows the suggestions any more.)
- **R28. The error dialog** (M5) opens for a runtime problem outside a run: the first failed save (R13), and an unexpected failure of background work in the main window ("Something went wrong. Try again. If it keeps happening, contact the developer."). It has a plain summary, what to try, Copy details for support, Open log folder and OK (the default; Escape closes it) (FR15.2).
- **R29. Plain words.** No U4 screen says "GitHub", "repo", "commit", "API" or "token"; the output is "PPT" or "slides", never "deck"; the setup file is "Setup file" (FR15.7, NFR18). All U4 text is in the app's resource files (FR13.6).
- **R30. Keyboard.** Every control is reachable by Tab and Shift+Tab; in a dialog, Enter presses its default button; the main window has no default button, and no key starts Make slides (W6 step 1); Alt+Up and Alt+Down move the selected row; Delete removes it; the `?` help button opens with Enter or Space (AC18.4.1, AC5.2.2). Dialog defaults and Escape follow interaction-spec.md's table. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback)
- **R31. Quitting during a run.** Quitting the app while Make slides runs (closing the main window, Cmd+Q, or closing from the taskbar) first asks "Slides are being made. Quit anyway?" with Keep making slides (the default; Escape keeps making slides) and Quit anyway. Keep making slides changes nothing. Quit anyway saves the service and settings as usual, then stops the run where it is: a copy already made stays in Drive marked in progress, and the next finished run moves it to the Trash (FR12.5); last week's PPT is not touched (Changed 2026-12-24, u4-service-builder nfr-design, Q6).
- **R32. Undo and redo.** Undo is Cmd+Z on macOS and Ctrl+Z on Windows; redo is Cmd+Shift+Z on macOS and Ctrl+Y (or Ctrl+Shift+Z) on Windows. In a focused text field they undo and redo the typing in that field only. The date field's text, the link address field and the wizard's name field have this field undo too (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). When nothing typed in the date field is left to undo, the undo key goes on to the window and undoes its last change, a date changed with the arrows included (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). Anywhere else in the main window they undo and redo the last change to the service as a whole: add, remove, move, drag and drop, New service, choosing a hymn, the date, and the typing in a field, where one run of typing in one field of one row is one step. A run of typing ends when the selected row changes or another text field gets the focus, so typing on two visits to a field is two steps (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). A schedule name typed and then deleted leaves the row as it was before: no empty name is saved, and it makes no undo step (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). Up to 50 steps are kept, in memory only, and they are gone when the app closes. An undone or redone change is saved like any other change (W5, R13), and the selected row stays when it is still there. Undoing New service or a passage change brings back the row's passage warning from the check kept for that text, with no new check (R8) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). Opening the window, selecting a row, a passage check and the hymn refresh after Check for updates are not steps. Choosing a hymn clears the hymn search field's own history, so the next undo there takes the pick back (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2). (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback: David's "I want to be avalaible CTRL-Z whenever possible (undoing slide delete, text insert, etc.)")
- **R33. Status icons.** Where a screen shows a status, a colour icon stands in for the text symbol: an amber warning triangle for a warning (`⚠`), a green tick for done or success (`✔`), and a red cross for a problem or a failure. The red cross is on a progress row that is a Problem, on the first line of a stopped run and of a run that made no slides because of a Problem row (R18, R19), and on the error dialog's summary (R28); the first line of a run with nothing to make has no icon (R37) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12); every other line that starts with `⚠` shows the amber triangle, and every line that starts with `✔` the green tick. In the slide list, a row with no warning shows the green tick and a row with a warning the amber triangle (R9) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). The green tick means the row has none of R9's warnings, so it does not keep Make slides off with a warning; Make slides is still off when no row has anything to make (R16) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). Make slides still checks every row again (FR12.3) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). The icons are drawn by the app with fixed colours, so they look the same on macOS and Windows and in the light and dark themes, and each is read out as "Warning", "Done" or "Problem"; these three words are screen text in `messages.properties` (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). The words of each line stay as they are, so a symbol never stands alone. The log, the support details and anything copied keep the text symbols. Other marks (`⟳`, `–`, `✎`, `▶`) stay as text. (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2: David's "For the icons, can we use the emoji/color variants of them like ⚠️, ✅, ❌" and "Let's go with A for color icon image")
- **R35. The sign-in status.** The right end of the bottom bar, right aligned, shows a small colour dot and a line beside it. The dot is painted by the app with fixed colours, like the status icons (R33), so it looks the same on macOS and Windows and in both themes. It shows one of three states:
  - a green dot and "Signed in with Google" when the user is signed in;
  - an amber dot and "No internet connection" while U2's connection monitor reports the connection lost;
  - a red dot and "Sign in again needed" after a run stopped because sign-in expired (`SignInExpired`, R20), until signing in again works: the sign-in-again step succeeds, or a later run finishes, which also shows that Google sign-in works. A run that stops for any other reason leaves the red dot.
  While the connection is lost, the amber dot shows, even when sign-in is needed. When the connection returns, the red dot shows again if sign-in is still needed, otherwise the green one. A screen reader reads the dot as "Signed in", "Offline" or "Sign in needed". These three words and the three lines are screen text in `messages.properties`. The line never shows the account's address. The bottom bar's other note (W1 step 6, R13) stays at the left, after Settings. There is no greeting anywhere on the main window. (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4: David's "Let's actually remove the "Hi <name>!" greeting altogether and move Signed in with Google onto the right side, let's add a small 🟢 (green dot, so "🟢 Signed in with Google") or something to indicate status, we can use other color dots to indicate failures/errors like")

## Error handling and corner sweep

| Case | What happens |
|---|---|
| The service has no rows | "This service has no slides yet. Choose New service to start from the usual slides, or add slides one at a time with + Add slide." Make slides is off (AC3.3.2, R16) |
| The library has no hymns | The hymn picker says "No hymns yet. Open Settings and choose Check for updates." (AC3.3.2; U5 adds New hymn) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). After a Check for updates that brings hymns, the picker's list is filled and the line goes away (W8 step 4) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |
| A hymn deleted elsewhere | The row keeps its copy (R12) |
| A slide type removed from the shared library | R6 and R22 |
| A preset row with an unknown key | Skipped and logged; the rest load (contract C7) |
| A row left without what it needs typed (a Catechism body, a quote, a sermon title or speaker, a schedule name) | It warns (R9 reason 5), and Make slides is off with the tooltip "Fix the rows marked ⚠ first." until it is filled (R16). An empty quote source and an empty Sermon passage are fine (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) |
| An Announcements or Supplications row with no item that has text | No warning and the green tick; it makes no slides and the progress dialog shows it Done (R15, R17) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) |
| An item that holds only spaces (no-break or zero-width ones too), `**`, `---`, a lone `>` or `#`, or a link with no words | It has no text: no slide, no number, not counted in "(n)"; a row of only such items is like an empty row (R15) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |
| A numbered Supplications item that starts with a quote, a heading, code or a list | It keeps its number: on the same line as its first text, or on a line of its own above a list, on the same slide (R15) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |
| A schedule whose only names are for roles the template no longer has | It warns "Type at least one name." once the roles are read, and the run makes it a Problem (R9, R22) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |
| Any row with a warning | Make slides is off, with the tooltip "Fix the rows marked ⚠ first." (R16) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) |
| Rows, none with a warning, but none with anything to make (only Announcements or Supplications rows with no item that has text) | Make slides is off, with the tooltip "Add something to make first." (R16). A warning's tooltip wins when a row warns (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |
| A run that starts with nothing to make anyway | No PPT: nothing is copied, written, moved to the Trash or opened, and no clean-up runs; the first line is "Nothing to make: every row is empty." with no Open link (R37) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |
| Try again pressed while a row shows a warning | The dialog closes and no run starts; the row's ⚠ and Make slides' tooltip say why (R20) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |
| A numbered Supplications item with no text, between items with text | It gets no number and no slide; the numbers start at 1 with no gaps, and the editor keeps the empty box (R15) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |
| "Paste several items" with no part that has text, or only blank lines | Add closes the dialog and nothing is added (R36) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: Add closes the dialog) |
| Tab pressed in the "Paste several items" box | The focus moves to the buttons; no tab is typed (R36) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |
| Pasted parts with single line breaks or spaces around them | Each part is trimmed and keeps its single line breaks (R36) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) |
| A damaged or missing `settings.json` at start | The start-up screen and the first-start wizard are light (R25) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) |
| A long setting in the slide list | Cut at 20 characters with "…", or shorter to fit the row; the name is never cut (R11) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9) |
| An unreadable service file | R5 |
| A full disk on save | R13 |
| The connection lost while editing, checking or saving | The cover (U2); typed work stays; a passage check ends with no warning; the bottom bar shows the amber dot and "No internet connection" (R35) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) |
| The connection lost while a dialog is open | The cover is application modal and belongs to the topmost open dialog (for example Settings during Check for updates, or the progress dialog), so it shows over that dialog and can be used while the dialog stays open; nothing behind it takes input (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |
| The connection lost during a run | R19; the copy is left marked in progress (FR12.5); the cover shows over the progress dialog (R19) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |
| The window closed while a save runs | The final save waits for it and runs exactly once, and the app quits only after it has written (W5 step 4) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |
| The connection lost during Check for updates | W8 step 3 |
| Sign-in expired at Make slides | R20, Sign in again; the bottom bar shows the red dot and "Sign in again needed" until signing in again works (R35) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) |
| Settings closed while Check for updates runs | The check finishes in the background. Settings opened again while it still runs says "Checking for updates…" and shows the result if the check ends while that window is open; Settings opened after it ended starts with an empty result line (W8 step 5) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up: David's "Yes, show Checking for updates..."; it was an empty line while the check ran) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: David's "I don't want to see the message again when I reopen the settings window"; its line showed the next time Settings opened) |
| Signed out in Settings | W9 step 6 |
| The window's saved position off every screen | Moved onto the main screen (W1) |
| A very long title pasted | Cut at `titleMaxLength` (R10) |
| A very long passage | No text shown (Q2 B); the layout pages it (U3) |
| Emoji, right-to-left text or one very long word in an editor | Saved and handed to the run as typed; the layout handles it (FR9.7, U3) |
| A check result for older text arriving late | Ignored (R8) |
| Two copies of the app | U2's single-copy lock (AC3.5.2) |
| A run started while another goes | Impossible (R16, R23) |

## Traceability

| Criteria | Rule or workflow |
|---|---|
| AC2.3.3 | W9 step 5 |
| AC3.1.1 to AC3.1.3 | W2, R1, R2 |
| AC3.2.1 to AC3.2.3 | W3, R35 (AC3.2.1's sign-in status; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4), `frontend-components.md` MainWindow |
| AC3.3.1, AC3.3.2 | R9, the corner sweep |
| AC3.4.1, AC3.4.2 | R4, W5, SM2 |
| AC3.5.1 | R16, R23 |
| AC4.1.1 to AC4.1.3 | R11 |
| AC4.2.3 | R34, `frontend-components.md` SermonEditor (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) |
| AC5.1.1, AC5.2.2, AC5.7.1, AC5.7.2, AC5.7.4 | R10, R2, `frontend-components.md` PassageEditor |
| AC5.5.1, AC5.5.2 | W4, R9 |
| AC7.1.1 | R12, `frontend-components.md` HymnPicker |
| AC7.6.1, AC7.6.3 | W8 |
| AC9.1.1, AC9.1.2, AC9.3.1, AC9.4.2 | R15, `frontend-components.md` TextEditor, CatechismEditor, QuoteEditor |
| AC9.2.1, AC9.2.2 (the parts on rows with nothing to make and on numbered items with no text) | R15, R16, R37 (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |
| AC10.1.1 | `frontend-components.md` ScheduleEditor |
| AC10.2.3 | Removed: R27 (the name suggestions are removed) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8) |
| AC11.1.1, AC11.1.2 | R17, `frontend-components.md` TitleOnlyEditor |
| AC12.1.1, AC12.1.2 | W6 |
| AC12.2.1 to AC12.2.5 | R17 to R22 |
| AC12.3.1 to AC12.3.3, AC12.4.1 to AC12.4.3 | W7, R19, R24 |
| AC12.5.1, AC12.7.1, AC12.7.2 | R19 (the run's messages, U3) |
| AC14.1.1 to AC14.1.3, AC14.2.1 | W9, W8 (Check for updates in Settings; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) |
| AC15.1.1 to AC15.1.3 | R9, R26, R28 |
| AC15.3.1 to AC15.3.3 | R19, R20, W8, R35 (the red and amber dots; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) |
| AC15.4.1, AC15.4.2, AC18.10.1 | R29 |
| AC18.1.1 | R17 |
| AC18.4.1, AC18.4.2 | R25, R30, R31 (the quit dialog's default and Escape) |
| AC18.6.1, AC18.6.2 | R4, R5, R13 |

## Assumptions & Open Questions

- [assumption] **Supplications typed with their own numbers.** A Supplications box has no Numbered list button, but an operator can still type "1. " at the start of an item; it is then a numbered list inside the item, and the slide shows both numbers: the app's number on a line of its own, then the item's own list (R15; Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). The editor does not strip it, because pasted text goes in as it is (Q1 A).
- [assumption] **"Unnamed slide" and "Slide no longer available"** are the app's own words for a row it cannot name (R6, R11). They are screen text, not settings, and the row always carries a warning.
- [assumption] **The bottom bar says "Signed in with Google"**, beside its green dot at the right end (R35), without the account's address: the app asks Google for Slides and Drive access only and makes no call to learn the address (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4).
- [assumption] The service saves on every change with no delay timer: one save at a time, and the latest state written last (W5). The app is not performance sensitive (requirements.md Assumptions).
- The assumption on how name suggestions join is removed with the suggestions (R27) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8).
- [assumption] A stopped run also offers Copy details for support and Open log folder (R19), because FR15.2 says runtime problems do; the M4c mockup did not show them.
- None otherwise.
