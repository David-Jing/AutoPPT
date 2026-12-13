# NFR Design Questions: u3-layout

Unit U3 (kind `library`) is pure layout logic in `core`. For this kind the stage writes `security-design.md`, `logical-components.md` and `traceability.json`. Q1 lists what your documents already settle; Q2 to Q6 ask how the parts are placed and joined, which the documents do not say.

What exists today in `core`: `autoppt.core.layout` holds `Paginator`, `PassageLayout`, `ChapterReferences`, `TextMeasurer` and `LayoutException`; `autoppt.core.run.MakeSlidesRun` builds one passage row with `PassageLayout` and writes it through `SlideWriterPort`; `autoppt.core.log.LogRef` already writes a typed reference in FR15.4's form (quoted, one line, cut to 100 characters).

## Q1. What your documents already answer

1. **Module direction.** All of U3's code is in `core`, which depends on no other module; the adapters (`google`, `esv`, `library`) depend only on `core`, and `app` wires them (ADR-001 in components.md). Source: components.md; U2 logical-components.md.
2. **Logging.** U3 logs through SLF4J into U2's existing pipeline (the Logback setup with the known-secret converter). It logs only structure and keys (NFR9.2), and writes the typed reference through the existing `LogRef`, which already gives FR15.4's form. Source: U3 security-requirements.md NFR9.2; U2 security-design.md S3.
3. **Failures.** A slide that cannot be measured throws `LayoutException`, which `MakeSlidesRun` turns into the row's Problem "Couldn't measure the slide. Ask the developer." (BR8.2), as U2 does today; the all-or-nothing rule then makes no PPT. A missing setting gives "A setting is missing from the shared library. Ask the developer." (BR8.4), and an omitted-only verse gives "The ESV leaves out '…'. Choose another verse." (BR2.8). None of these adds a failure kind to contract C2. Source: functional design BR2.8, BR8.2, BR8.4; contract C2.
4. **No network, no files.** U3 calls no port that reaches the network and writes no file (NFR10.1, NFR11 N/A). Source: U3 security-requirements.md.
5. **A fresh random generator per run.** The `RunFactory` provider in `AppModule` makes a new unseeded `RandomGenerator` for each run and passes it to `HymnLayout`; tests pass a seeded one (NFR13.3). Source: U3 security-requirements.md NFR13.3.
6. **No new library but commonmark-java.** `core` gains commonmark-java 0.33.0 as an `implementation` dependency, and Code Generation updates `core/gradle.lockfile` (NFR16.1). Source: U3 tech-stack-decisions.md.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Developer] How the layouts are arranged in `core`

U3 adds several layouts (`HymnLayout`, `TextBlockLayout`, `SimpleSlideLayout`), the dates (`ServiceDates`), the settings check and the title rules beside today's `PassageLayout`. How should they be arranged?

A. Keep one package, `autoppt.core.layout`, for every layout and its helpers (paginator, measurer, title rules, numbering, references), and put `ServiceDates` in `autoppt.core.dates` and the settings check in `autoppt.core.config` beside `Configuration`. Each layout is one class with one public method that takes the row and returns its planned slides. (Recommended: the layouts share the paginator and the measurer, so one package keeps their helpers package-private, and the settings check lives with the configuration it reads.)
B. One package per layout kind (`layout.passage`, `layout.hymn`, `layout.text`, `layout.simple`) with the shared parts in `layout.common`, and the dates and the settings check as in A
X. Other (please specify)

[Answer]: A

## Q3. [Developer] How `MakeSlidesRun` picks the layout for a row

U2's `MakeSlidesRun` holds one `PassageLayout`. U3 adds a layout per layout kind (`passage`, `reference-passage`, `hymn`, `text-blocks`, `quote`, `header`, `static`, `schedule`, `title-only`). How does the run choose one?

A. One small interface, `RowLayout`, that every layout implements, and a map from layout kind to layout that the `RunFactory` provider builds for each run (with that run's random generator for the hymn layout). `MakeSlidesRun` looks the row's layout kind up in the map. A kind with no layout in the map is a programming error caught by a test that checks every kind in `slide-types.yaml` has one. (Recommended: adding a layout kind is one map entry, and the run stays one loop.)
B. A `switch` on the layout kind inside `MakeSlidesRun`, which holds each layout as a field
X. Other (please specify)

[Answer]: B. A switch on the layout kind inside MakeSlidesRun, which holds each layout as a field; the developer finds interface-plus-map designs overengineered and wants code he can read top to bottom.

## Q4. [Developer] When the settings check runs within a run

BR8.4 says `MakeSlidesRun` calls the settings check before the template copy (Q47). U2's run order is: check template access and read it, fetch and lay out each row, then copy. Where in that order should the check go?

A. Right after the template is read and before any passage is fetched, once for the whole service: it needs only the configuration and the slide types of the rows. If a setting is missing, no ESV request is made and no row is laid out. (Recommended: it fails fast, spends no ESV request quota, and gives one message for the whole run.)
B. After every row is fetched and laid out, just before the copy, so a run with a missing setting still shows each row's own problems (a bad reference, an omitted verse) at the same time
X. Other (please specify)

[Answer]: A

## Q5. [Developer] How U3's new slide formatting reaches Google

U3 plans formatting that U2's `SlideWriterPort` does not write today: hanging indents with a tab (verses, numbered items, bullets), Google bullets at a nesting level, the right-aligned source line, the smaller 2-line title size, the hymn `{Text}` top shift, the hymn background, and the Chinese Monthly Scripture speaker note. `SlideWriterPort` and its Google adapter are U2's. How should they change?

A. Extend the planned-slide shape that `SlideWriterPort` already takes (contract C5, owned by U2) with the new fields of `PlannedSlide` and `PlannedParagraph` in U3's entities.md, and extend U2's `SlideWriter` adapter in the `google` module to write them. Record it as a change to the U2-owned contract and adapter, archived and marked, and built in U3's Code Generation. (Recommended: one port stays the only way slides are written, and the fields are already designed.)
B. Add a second port for the new formatting, written after `SlideWriterPort` has written the text
X. Other (please specify)

[Answer]: A

## Q6. [Developer] Measuring the same text more than once

The paginator measures each verse, block or sentence, and balancing (BR3.2) may measure the same units again as it moves them. U2 measures each unit once per layout. Should U3 keep the measured heights?

A. Measure each unit once per row and keep its height in a list while the row is laid out; drop it when the row is done. No cache across rows or runs. (Recommended: balancing then only adds and subtracts heights, and nothing is kept that could go stale.)
B. No keeping: measure again whenever a unit moves
X. Other (please specify)

[Answer]: A

## Q7. [Developer] A layout kind the switch does not know (follow-up to Q3)

Q3 B puts a `switch` on the layout kind inside `MakeSlidesRun`. The layout kind comes from `slide-types.yaml` in the shared library, and today's loader does not check it, so a typo or a kind added for a later app version (for example `layoutKind: pasage`) could reach the switch. Option A's safety test is gone with the map. What should happen?

A. The settings check (Q4 A), which runs once before any passage is fetched, also checks that every slide type used by the service has a layout kind this app knows. An unknown one makes no slides and shows the same message, "A setting is missing from the shared library. Ask the developer."; the log names `slide-types.yaml`, the slide type key and its layout kind. The switch's `default` branch then only guards against a programming error. (Recommended: one check, one message, the run fails before any ESV request, and no new failure kind.)
B. The switch's `default` branch makes that row Problem "Couldn't measure the slide. Ask the developer." (BR8.2), and the run makes no PPT
X. Other (please specify)

[Answer]: A

(Q8 to Q11 added 2026-12-12, u3-layout nfr-design, after review-01. They follow the confirmed summary and were answered by the developer.)

## Q8. [Developer] Writing the speaker note (review-01, Major 1)

The Q5 summary says `SlideWriter` is extended to write the speaker note, but today's `SlideWriter.addSlide` refuses any planned slide with a non-empty `notes` (`SLIDES_WRITE_NOTES_NOT_IN_U2`). U3 plans the Chinese Monthly Scripture reminder there (FR11.2, BR7.6). Who writes it, and when?

A. U3 extends U2's `SlideWriter` to write a planned slide's speaker note, after `clearNotes` has emptied the copy's notes. The `autoppt:` tags live in the template slides' notes and are still cleared first. Code Generation removes the `SLIDES_WRITE_NOTES_NOT_IN_U2` refusal.
B. A later Unit writes the note; until then U3's run leaves the note out
X. Other (please specify)

[Answer]: A. U3 extends U2's SlideWriter to write a planned slide's speaker note, AFTER clearNotes has emptied the copy's notes (the autoppt: tags live in the template slides' notes and are still cleared first). Today the only note U3 plans is the Chinese Monthly Scripture reminder (FR11.2, BR7.6), so it is the only note in the finished PPT. Remove the SLIDES_WRITE_NOTES_NOT_IN_U2 refusal in Code Generation. Add it to D6, the SlideWriter change in components.md and C4.

## Q9. [Developer] How a bullet's nesting level reaches Google (review-01, Major 2)

Google's `createParagraphBullets` has no level field: it takes the level from leading tabs and removes them, which moves the text indices of everything after them. `SlideWriter` applies each styled range at fixed offsets. How is the level written without moving the other ranges?

A. The text carries leading tabs for the nesting level. `SlideWriter` applies all other formatting ranges first, then sends the `createParagraphBullets` requests last, from the last paragraph to the first, so the removed tabs never move a range that is still to be applied. A writer test has a nested bullet followed by a styled range (bold or link).
B. Apply every range from the last to the first, bullets included
X. Other (please specify)

[Answer]: A. The text carries leading tabs for the nesting level; SlideWriter applies all other formatting ranges first, then sends the createParagraphBullets requests last, from the last paragraph to the first, so the removed tabs never move a range that is still to be applied. Add a writer test with a nested bullet followed by a styled range (bold or link).

## Q10. [Developer] One list of known layout kinds (review-01, Minor 5)

Q7 A leaves two lists of known layout kinds: the one the settings check accepts and the `switch` cases in `MakeSlidesRun`. A kind in one and not the other passes the check and fails at run time. How are they kept the same?

A. One `LayoutKind` enum in `core`, used by both the settings check and the `switch` in `MakeSlidesRun`. The `switch` over the enum has no `default` branch, so the compiler catches a missing kind. The settings check maps `slide-types.yaml`'s `layoutKind` string to the enum and reports an unknown one as Q7 A says.
B. A constant set of strings in `core`, with a test that every string has a `switch` branch
X. Other (please specify)

[Answer]: A. One LayoutKind enum in core, used by both the settings check and the switch in MakeSlidesRun; the switch over the enum has no default branch, so the compiler catches a missing kind. The settings check maps slide-types.yaml's layoutKind string to the enum and reports an unknown one as Q7 A says.

## Q11. [Developer] The other review-01 findings (Minors 3, 4, 6 and 7)

Review-01 also found: two output shapes (C4 and U3's entities.md) with no mapping between them (Minor 3); an out-of-date C4 sentence and a C5 note that calls existing styles new (Minor 4); no stated Google request for `titleSize` and `textBoxTopShift` (Minor 6); and no WARN line for an unknown layout kind in S2 (Minor 7). How should they be fixed?

A. As the reviewer's required actions say
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- **Module direction.** All of U3's code is in `core`, which depends on no other module; the adapters depend only on `core`, and `app` wires them (Q1).
- **Logging.** U3 logs through SLF4J into U2's existing pipeline, only structure and keys, and writes the typed reference through the existing `LogRef` in FR15.4's form (Q1).
- **Failures.** An unmeasurable slide throws `LayoutException`, which `MakeSlidesRun` turns into the row's Problem "Couldn't measure the slide. Ask the developer."; a missing setting gives "A setting is missing from the shared library. Ask the developer."; an omitted-only verse gives "The ESV leaves out '…'. Choose another verse." No new failure kind in contract C2 (Q1).
- **No network, no files** in U3's code (Q1).
- **Random generator.** The `RunFactory` provider in `AppModule` makes a new unseeded `RandomGenerator` for each run and passes it to `HymnLayout`; tests pass a seeded one (Q1).
- **Dependency.** `core` gains commonmark-java 0.33.0 as an `implementation` dependency; Code Generation updates `core/gradle.lockfile` (Q1).
- **Packages.** Every layout and its helpers (paginator, measurer, title rules, numbering, references) stay in `autoppt.core.layout`; `ServiceDates` goes in `autoppt.core.dates`; the settings check goes in `autoppt.core.config` beside `Configuration`. Each layout is one class with one public method that takes the row and returns its planned slides (Q2 A).
- **Picking the layout.** `MakeSlidesRun` holds each layout as a field and uses a `switch` on the row's layout kind, so the code reads top to bottom; no interface-plus-map (Q3 B).
- **When the settings check runs.** Once for the whole service, right after the template is read and before any passage is fetched; if a setting is missing, no ESV request is made and no row is laid out (Q4 A).
- **Unknown layout kinds.** The same settings check also checks that every slide type used by the service has a layout kind this app knows. An unknown one makes no slides and shows "A setting is missing from the shared library. Ask the developer."; the log names `slide-types.yaml`, the slide type key and its layout kind. The switch's `default` branch only guards against a programming error (Q7 A).
- **Writing the new formatting.** The planned-slide shape `SlideWriterPort` takes (contract C5, owned by U2) is extended with the new `PlannedSlide` and `PlannedParagraph` fields from U3's entities.md, and U2's `SlideWriter` adapter in `google` is extended to write them: hanging indents with a tab, bullets at a nesting level, the right-aligned source line, the 2-line title size, the hymn `{Text}` top shift, the hymn background and the speaker note. This is recorded as a change to the U2-owned contract and adapter, archived and marked, and built in U3's Code Generation (Q5 A).
- **Measuring.** Each unit is measured once per row and its height kept in a list while the row is laid out, then dropped; no cache across rows or runs (Q6 A).
- **Files this stage writes:** `security-design.md`, `logical-components.md` and `traceability.json`, because U3's kind is `library`.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
