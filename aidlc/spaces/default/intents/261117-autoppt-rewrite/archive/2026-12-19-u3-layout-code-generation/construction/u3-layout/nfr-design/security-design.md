# Security Design: u3-layout

Unit U3 (kind `library`) is pure layout logic in `core`. This file designs how U3 meets its NFR requirements (`construction/u3-layout/nfr-requirements/security-requirements.md`, NFR9.1 to NFR18.1). Because U3's kind is `library`, there is no separate performance, scalability, reliability or observability design; the parts that would go there are here (D1 to D5) and in `logical-components.md`. Decisions come from `nfr-design-questions.md` (Q1 to Q7, confirmed 2026-12-12, and Q8 to Q11, the answers to review-01; Changed 2026-12-12, u3-layout nfr-design).

## Security parts

| ID | Design | Meets |
|---|---|---|
| S1 | **No secret reaches U3.** The layouts take only `ConfigurationSnapshot`, `TemplateInfo`, the row content and, for hymns, a `RandomGenerator`. No U3 class takes `Secrets`, `SecretStore` or any port (Q1). | NFR9.1 |
| S2 | **Structure-only logging.** Each layout logs through SLF4J into U2's existing Logback pipeline, with its known-secret converter (U2 S3). At INFO, one line per row: the slide type key, the slide count and the rule events (title cut, verse split, 2-line title). At WARN, the settings check (one line per missing key: file, slide type key, key; and one line per unknown layout kind: `slide-types.yaml`, the slide type key and the layout kind as written, Q7 A; Changed 2026-12-12, u3-layout nfr-design, review-01 Minor 7) and an unmeasurable slide (tag and what is missing). The typed reference is written only through the existing `LogRef`, which quotes it, joins it onto one line and cuts it to 100 characters (FR15.4). No other row text is passed to a logger call (Q1). | NFR9.2 |
| S3 | **No network.** `core` holds no network client; U3's classes call no port. ESV text, the library and `TemplateInfo` arrive from U2's adapters through `MakeSlidesRun`, and slides leave through `SlideWriterPort` (Q1). | NFR10.1 |
| S4 | **The settings check.** One class in `autoppt.core.config`, beside `Configuration`, takes the snapshot and the slide types of the service's rows and returns the missing settings (file, slide type key, key). It also returns any slide type whose layout kind this app does not know (Q7 A): it maps each used slide type's `layoutKind` string from `slide-types.yaml` to the one `LayoutKind` enum (D2), and a string with no enum value is reported this way (Q10 A; Changed 2026-12-12, u3-layout nfr-design, review-01 Minor 5). `MakeSlidesRun` calls it once, right after `TemplateReaderPort.read` and before any `BibleSource` call (Q4 A). Anything returned makes no slides and shows "A setting is missing from the shared library. Ask the developer."; no ESV request is made and no row is laid out. No new failure kind is added to contract C2 (Q1). | NFR12.1; FR13.3a; BR8.4 |
| S5 | **Malformed values.** `Configuration` keeps U2's rule: a value that is present but not a number, or below its minimum (for example `hymnSplitFrom` above `hymnSplitTo`), makes the file malformed as contract C7 says. Only a missing value goes to S4 (BR8.1). | NFR12.1 |
| S6 | **Wording.** U3's two new messages go in `core/src/main/resources/autoppt/core/messages.properties`; its fixed slide strings ("— ", "…", the date endings, the hymn counter) are constants in `autoppt.core.layout`. A test searches both for "deck" and for GitHub, repo, commit, API and token. | NFR18.1 |

## Design parts (performance, reliability, testing)

| ID | Design | Meets |
|---|---|---|
| D1 | **Packages.** All layouts and their helpers (paginator, measurer, title rules, numbering, references) are in `autoppt.core.layout`, sharing package-private helpers; `ServiceDates` is in `autoppt.core.dates`; the settings check is in `autoppt.core.config`. Each layout is one class with one public method that takes a row and returns its `PlannedRow` (Q2 A). | NFR14.1 |
| D2 | **Choosing the layout.** `MakeSlidesRun` holds each layout as a field (`passageLayout`, `hymnLayout`, `textBlockLayout`, `simpleSlideLayout`) and picks one with a `switch` on the row's layout kind, so the run reads top to bottom (Q3 B). (Changed 2026-12-12, u3-layout nfr-design, review-01 Minor 5, Q10 A.) The known kinds have one source: a `LayoutKind` enum in `core` (`autoppt.core.config`, beside `SlideType` and the settings check) with one value per kind (`passage`, `reference-passage`, `hymn`, `text-blocks`, `quote`, `header`, `static`, `schedule`, `title-only`) and a lookup from the `slide-types.yaml` string. The settings check (S4) and the `switch` both use it. The `switch` is over the enum and has no `default` branch, so the compiler stops a build that leaves a kind without a branch. `SlideType.layoutKind` stays a string as contract C7 reads it; the run maps it with the same lookup after S4 has passed, so an unknown string cannot reach the `switch`. | NFR13.2; NFR14.1 |
| D3 | **A fresh random generator per run.** The `RunFactory` provider in `AppModule` builds the layouts with `new` for each run and passes `HymnLayout` a new unseeded `RandomGenerator`; tests pass a seeded one (Q1). | NFR13.3 |
| D4 | **Measure each unit once per row.** A layout measures every verse, block or sentence once, keeps the heights in a list while the row is laid out, and drops the list when the row is done; balancing then adds and subtracts kept heights. No cache across rows or runs (Q6 A). | NFR1, NFR3 (via NFR13.4) |
| D5 | **Balancing ends.** Each accepted move lowers the sum of squared line counts. A test asserts the sum falls on every move; a second test lays out a 100-slide service under an explicit JUnit timeout (60 seconds), as a guard against a loop, not a speed target. | NFR13.4 |
| D6 | **Writing the new formatting.** The `PlannedSlide` shape of contract C4 gains `titleSize` and `textBoxTopShift`, and C5's `Style` gains a tab-based `HangingIndent` and `BulletList` with its level and indent, and drops `NumberedList`; `AlignEnd(indentEnd)` and `SpaceAbove(points)` already exist in code and `SlideWriter` already writes them (Changed 2026-12-12, u3-layout nfr-design, review-01 Minor 4). U2's `SlideWriter` adapter in `google` writes the planned slide as the four items below the table say (Changed 2026-12-12, u3-layout nfr-design, review-01 Majors 1 and 2 and Minor 6, Q8 A, Q9 A, Q11 A). This is a change to U2-owned contracts and the adapter, archived and marked "(Changed 2026-12-12, u3-layout nfr-design)" in `contract-summary.md` and `components.md`, and built in U3's Code Generation (Q5 A). | NFR13.1 (the plan stays in `core`); FR5.8, FR9.6, FR11.2 |
| D7 | **Tests and coverage.** U3's code is in `core`, written test-first and under the 80% line floor. Thorough tests for passage layout, pagination, measurement and references; main case plus each corner case of `functional-spec.md` for the rest. The `Verse` chapter and `Passage` parsed ranges are `core` types under the floor; the ESV adapter that fills them is tested against a fake. | NFR13.1, NFR13.2 |
| D8 | **One new library.** `core/build.gradle.kts` adds commonmark-java 0.33.0 as `implementation`, and `core/gradle.lockfile` is updated; measurement keeps the bundled TeX Gyre Adventor through `TextMeasurer`. | NFR15.1, NFR16.1 |

## How `SlideWriter` writes D6

(Added 2026-12-12, u3-layout nfr-design, review-01 Majors 1 and 2 and Minor 6; Q8 A, Q9 A, Q11 A.) Each item is part of the one atomic row batch that `writeRow` already sends, except the speaker note, which follows it.

1. **Formatting order and bullet levels (Q9 A).** The planned `{Text}` carries, at the start of each bullet paragraph, as many tab characters as its nesting level; the layouts compute every `StyledRange` on that text, tabs included. `SlideWriter` first sends every other style request (bold, italic, superscript, link, `HangingIndent`, `AlignEnd`, `SpaceAbove`) at the offsets of the planned text, as today. Then it sends the `createParagraphBullets` requests last, one per bullet paragraph, from the last paragraph to the first, with the preset U2 uses (`BULLET_DISC_CIRCLE_SQUARE`). Google reads the leading tabs as the nesting level and removes them; because bullets go last and from the end, the removed tabs never move a range that is still to be applied. Right after each bullet request, the `BulletList` indent is written with `updateParagraphStyle` (`indentStart`, `indentFirstLine`) on that same paragraph, its end moved back by the tabs just removed, so the list's own indents do not replace U3's (BR5.3). The tab after a number in `HangingIndent` is not at the start of a paragraph and numbered items are plain text (BR5.2), so no bullet request ever covers it and it stays.
2. **Title size (Minor 6).** A present `titleSize` becomes `updateTextStyle` on the new slide's `{Title}` shape (its derived id) over the whole text (`ALL`), with `fontSize` in points and fields `fontSize`.
3. **Text box top shift (Minor 6).** A non-zero `textBoxTopShift` becomes `updatePageElementTransform` with `applyMode: ABSOLUTE` on the new slide's `{Text}` shape (its derived id). The new transform is the source box's transform with `translateY` increased by the shift and `scaleY` multiplied by (h minus the shift) divided by h, where h is the box's drawn height (its `size.height` times `scaleY`). The top moves down by the shift and the bottom stays put. The shift is in points and the transform in EMU (12,700 EMU to a point). For this, `PresentationReading`'s `Shape` gains the shape's `size` (width, height) and `transform` (scale, shear, translate and unit) as read from the template copy, which `clearNotes` already reads once; `SlideView` keeps them per shape. The transform assumes an unrotated box: the template's boxes are not rotated, so there is no rotation check, and a rotated `{Text}` box is an accepted, untested edge case (Changed 2026-12-12, u3-layout nfr-design: the rotation refusal is removed, by the developer's decision).
4. **Speaker note (Major 1, Q8 A).** `clearNotes` still runs once right after the copy and before any row is written, so the `autoppt:` tags in the template slides' notes are cleared first and every duplicate starts with empty notes. For a planned slide whose `notes` is not empty, after the row's batch has succeeded, `SlideWriter` reads the new slide (`presentations.pages.get`) for its notes page's `speakerNotesObjectId` and sends one `batchUpdate` with `insertText` of the note at index 0 into that shape. A retry reads the page again and writes only when the shape is still empty, so the note is never written twice. Today the only note U3 plans is the Chinese Monthly Scripture reminder (FR11.2, BR7.6), so it is the only note in the finished PPT. Code Generation removes the `SLIDES_WRITE_NOTES_NOT_IN_U2` refusal from `addSlide`. These two extra calls are paced with the other writes (A-08).

Writer tests (`google`, against the recorded requests, as U2's writer tests do): a nested bullet (level 1) followed by a bold range and a link range, checking that the bullet request comes after both and that both land on the planned characters; two bullet paragraphs, checking last-to-first order and each indent's shortened range; a 2-line title's `fontSize` request; the top-shift transform for a known unrotated box; the note written after `clearNotes`, only on the slide that has one, and once on a retry.

## The run order with U3

```text
MakeSlidesRun.run
  checkAccess, read template            (U2)
  settings check                         (S4: missing settings or unknown kinds -> stop)
  for each row: fetch passage if any     (U2 BibleSource)
                switch on LayoutKind -> layout.plan(row)   (D2)
  any row Problem -> stop, no PPT        (all or nothing)
  copy template, clear notes             (U2 SlideWriter; the autoppt: tags are cleared first)
  write rows                             (U2 SlideWriter, with D6 formatting; bullets last)
  write the speaker note, if any         (D6 item 4)
```

(Run order changed 2026-12-12, u3-layout nfr-design, review-01 Major 1 and Minor 5.)

## Sources

- [Q1] to [Q11] The developer's answers in `nfr-design-questions.md` (Q8 to Q11 answer review-01).
- [scope] `security-requirements.md` and `tech-stack-decisions.md` (U3 NFR Requirements), `functional-spec.md` and `rules.md` (U3 Functional Design), contracts C2, C4, C5 and C7, U2's `security-design.md` and `logical-components.md`, and today's `Style.java`, `SlideWriter.java` and `PresentationReading.java`.

## Assumptions & Open Questions

None.
