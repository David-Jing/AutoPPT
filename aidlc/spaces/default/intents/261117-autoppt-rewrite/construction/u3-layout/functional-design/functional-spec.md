# Functional Spec: u3-layout

Unit U3 (kind `library`) is the layout logic in `core`: the full `Paginator` with balancing, `PassageLayout`, `HymnLayout`, `TextBlockLayout`, `SimpleSlideLayout` and `ServiceDates`, plus spike S2 (unit-of-work.md U3, changed 2026-12-08). It reads the configuration snapshot (contract C7), the template info (contract C5) and one row's content, and returns the planned slides that `MakeSlidesRun` hands to the Google adapter. It makes no network call (BR8.3).

The data shapes are in `entities.md` and the decision logic in `rules.md`; both are the source of truth. This file is the source of truth for the workflows and the state machines, and carries two derived views at the end.

Stories this Unit implements (from `inception/user-stories/stories.md`, per `unit-of-work-story-map.md`): US3.1, US4.2, US5.1, US5.2 (the layout part, added 2026-12-09), US5.3, US5.4, US5.7, US6.1, US6.2, US6.3, US9.2, US9.3, US9.4, US9.5, US10.1, US10.2, US11.1, US12.6, US13.2 (AC13.2.3, added 2026-12-12) and US18.3. The traceability is in `traceability.json`.

## What changed from the approved documents

The answers in `functional-design-questions.md` changed several approved documents. Each was archived first in `archive/2026-12-08-u3-layout-functional-design/` and marked "(Changed 2026-12-08, u3-layout functional-design)":

- `requirements.md`: FR4.1, FR4.2, FR4.3, FR4.5 (new), FR5.2, FR5.7, FR5.8, FR5.9, FR5.12, FR6.2, FR6.3 (removed), FR6.4, FR9.3, FR9.5, FR9.6, FR12.7.
- `stories.md`: AC4.1.1, AC4.2.3, AC5.2.3, AC5.3.3 (the balancing one), AC5.4.2, US5.7 and AC5.7.2, AC6.1.2, AC6.1.3, AC6.1.4, AC6.2.1, AC9.2.1 to AC9.2.3, AC9.4.2, AC12.6.1.
- `high-level-design.md` (knowledge document): §2.3 Offering row, the F1 settings table, §7.1, §7.2, §7.3 (V3, V5, V6, H4, T2, T3, new A1), §8.1 layout.yaml, the repository tree, the Chinese Monthly Scripture note and §12 S2.
- `components.md`: LayoutSettings, Paginator, PassageLayout, HymnLayout, TextBlockLayout, SimpleSlideLayout and SlideEditors.
- `contract-summary.md` (C7): the layout kinds and editors, the preset example, `verseTextStart`, `titleSmallSize`, and `sourceIndent` removed.
- `unit-of-work.md`: U3 (S2 order, layouts) and U4 (editors).
- `mockups.md` M3b, M3c, M3d, M3i and `wireframes.md` S3a, S3d2, S3g, S3h.
- U2 `functional-spec.md`: the slide types table, the default slide list and its assumption on layouts.
- The test copies `core/src/test/resources/autopptdata/config/slide-types.yaml` and `presets/normal.yaml`, and the assertions in `AutoPptDataFilesTest` that check them (the key list and row 12).

The answers to review-01 (recorded in the questions file, 2026-12-09) changed more, each archived first in `archive/2026-12-09-u3-layout-functional-design/` and marked "(Changed 2026-12-09, u3-layout functional-design)":

- `requirements.md`: FR5.2, FR5.9 and FR5.12 (references give the full chapter and verses, ESV's reference for a piece that is not continuous, the Offering slide number), FR6.4 (third title line, measured once), FR9.6 (nesting and S2).
- `stories.md`: AC5.3.3 (chapter references) and the balancing criterion, renumbered AC5.3.4 because two criteria shared AC5.3.3.
- `unit-of-work-story-map.md`: US5.2 now shared by U3 (layout) and U4 (editor).
- `high-level-design.md`: §2.3 and F1 (Offering slide numbering), V7, F6 layout kinds, the §7.2 "Long hymn titles" row, §12 S2 (Changed 2026-12-12, u3-layout functional-design: review-02 corrected this entry).
- `components.md`: PassageLayout references.
- `contract-summary.md` (C7): the `titleSmallSize` example and the `sourceIndent` note.
- U2 `functional-spec.md`: which preset rows carry a title.

The answers to review-02 (Q28 to Q31, 2026-12-12) changed more, each archived first in `archive/2026-12-12-u3-layout-functional-design/` and marked "(Changed 2026-12-12, u3-layout functional-design)":

- `requirements.md`: FR4.5 and FR6.4 (titles at most 2 lines, the small size only on 2 lines, only hymns move `{Text}`), FR5.8, FR5.10, FR6.2, FR12.7 and the new FR13.3a, FR5.3 (the reference line is built from the canonical reference), FR5.9 (en dash in the first example), FR9.6 (bullet indents).
- `stories.md`: AC5.2.1 and AC6.2.1.
- `unit-of-work-story-map.md`: the U3 count (19) and the US5.2 note (AC5.2.1).
- `contract-summary.md`: the `Passage` entry (verses carry their chapter, and the parsed ranges) and `titleSmallSize` comment, `blockGap`, `paragraphGap`, `hymnSplitFrom` and `hymnSplitTo`, every setting marked required, and the `titleMaxLength` note.
- `components.md`: HymnLayout, TextBlockLayout and LayoutSettings.
- `high-level-design.md`: F6 `layout.yaml` line (`sourceIndent` kept), V6 (en dash), A2, the no-fallback bullet under F6, the §7.2 "Long hymn titles" and "Uniform hymn line length" rows.
- U2 `functional-spec.md`: the U2-owned `Passage` and `Verse` model (Q28), and the removal of the `sideInset`, `referenceRightIndent`, `lineHeight` and `widthScale` fallbacks (Q38 C).

The answers to review-03 (Q45 to Q50, 2026-12-12) changed more, archived first in the same folder and marked the same way:

- `requirements.md`: FR5.8 and FR9.6 (Google's hanging indent only, no spacing fallback), FR13.4 (Check template confirms the hymn `{Title}` is top-anchored).
- `stories.md`: AC6.1.2 (`hymnSplitFrom` and `hymnSplitTo`), US13.2 and the new AC13.2.3 (the settings check).
- `unit-of-work-story-map.md`: US13.2 shared by U2 and U3, the U3 count (20) and a note.
- `unit-of-work.md`: U1's and U3's S2 lines (no spacing fallback).
- `feasibility-assessment.md`: the S2 rows.
- `contract-summary.md`: a C2 row for the settings check, and a C7 note that a missing value no longer fails the load.
- `components.md`: LayoutSettings marker, the shape table row and HymnLayout's split range.
- `high-level-design.md`: §7.1 hanging indent row, V5, the F6 `layout.yaml` line, Check template (title anchoring) and §12 S2.
- U1 `functional-spec.md` and `rules.md`: S2's fallback removed.
- U2 `functional-spec.md`: R16 (the settings check before the copy) and the configuration loading.

The same changes for the real files in AutoPPTData are under [The AutoPPTData changes](#the-autopptdata-changes) for the developer to apply.

## State machines

### SM1. Spike S2

```mermaid
stateDiagram-v2
    [*] --> Pending
    Pending --> TabBuilt: U3 builds the hanging indent with a tab (BR1.4)
    TabBuilt --> Pass: first real Make slides run judged even (BR1.1)
    TabBuilt --> Fail: first words or continuation lines uneven
    Pass --> [*]
    Fail --> [*]: recorded as fail; Code Generation waits for the developer's decision
```

Text version: Pending, then TabBuilt. From TabBuilt the developer's judgement gives Pass (done) or Fail. On Fail the record says status fail and the PPT used, and U3's Code Generation does not complete until the developer decides what to do. There is no spacing fallback: only Google's hanging indent is used (BR1.2; Changed 2026-12-12, u3-layout functional-design, Q50). Each check covers the verses and one numbered list (BR1.1). The result and the PPT used are recorded with U3, as U1's record says for a deferred spike (U1 BR1.3).

### SM2. The background pool in one run

```mermaid
stateDiagram-v2
    [*] --> Fresh: a run starts (also Try again)
    Fresh --> InUse: first hymn picks a background
    InUse --> InUse: next hymn picks from the unused ones
    InUse --> Fresh: every background used, the next pick starts again
    InUse --> [*]: the run ends
```

Text version: every run starts with no background used (Q16 A). Each hymn picks at random from the unused ones. When all are used, the next pick starts again from the full pool (BR4.6).

## Workflows

### W1. Laying out a passage row (PassageLayout)

1. Split the field at semicolons into pieces; each piece has been fetched as one ESV query (FR5.3).
2. Split each piece into `ChapterRun`s at each change of chapter (BR2.3). The chapter is each verse's own, from the ESV verse id (Q28; Changed 2026-12-12).
3. Measure every verse number of the whole row at the body size, times `verseNumberScale` for its raised drawing; compute `VerseStart.start` (BR1.3; Changed 2026-12-19, u3-layout code-generation, Step 15 Q20), with `verseNumberGap` spaces after the widest number when every number in the row has 1 or 2 digits, or `wideVerseNumberGap` spaces when any has 3 (Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33: it was one space).
4. Build each verse paragraph: number, tab, flattened text; superscript on the number; `indentStart = start`, `indentFirstLine = 0`; `spaceAbove = verseGap` except the first on a slide (BR1.4, BR2.1). On the slide where a chapter's reference line lands, after pagination, an empty paragraph replaces the verseGap above the reference when one more line still fits the box, and then neither has space above; otherwise the reference keeps `spaceAbove = verseGap` (BR2.1; Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33). Only Google's hanging indent lines up the continuation lines; no spaces, line breaks or padding are inserted (BR1.2; Changed 2026-12-12, u3-layout functional-design, Q50).
5. Work out each `ChapterRun`'s `referenceText` (BR2.7): ESV's own reference for a piece within one chapter that is not continuous, otherwise the full chapter and verses. Continuity and the list form come from ESV's parsed ranges, never from gaps in the returned verse numbers (Q28; Changed 2026-12-12).
6. For a row of layout kind `passage` (Bible Passage, Opening Passage, Offering), add the chapter's reference paragraph at the end of each `ChapterRun`, right-aligned with `indentEnd = referenceRightIndent` (BR2.4).
7. Paginate each `ChapterRun` on its own with W3, units = whole verses, with the reference line counted on and kept to the last slide, never on a slide of its own (BR2.2, BR3.1, BR3.2; Changed 2026-12-19, u3-layout code-generation, Step 5 Q4).
8. Title each slide: the row's title as typed on every slide (Bible Passage, Offering; empty when cleared), the chapter's `referenceText` (layout kind `reference-passage`, and the passage slides of a row of layout kind `sermon`; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3), or none (Opening Passage) (BR2.5, BR2.6), in capitals (BR6.1).

Example: "Genesis 1-2" on a Monthly Scripture row gives slides titled MONTHLY SCRIPTURE, the last of chapter 1 ending "—Genesis 1:1–31", then slides titled MONTHLY SCRIPTURE for chapter 2 ending "—Genesis 2:1–25". On a Call to Worship row it gives slides titled GENESIS 1:1-31, then GENESIS 2:1-25, with no reference line. "John 3:16, 18" on a Call to Worship row gives one slide titled JOHN 3:16, 18 (Changed 2026-12-09, u3-layout functional-design, review-01 R-04 and Assumption 2).

### W2. Laying out a hymn row (HymnLayout)

1. Take the blocks in file order, as written: the hymn file holds the lyrics as pasted, blocks separated by one or more blank lines, with no headers and no arrangement (BR4.3; Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).
2. Split every lyric line too wide for the box (BR4.2).
3. Decide the title's size and lines once (BR4.5, BR6.2): measure the title in capitals followed by " (9/9)". It either fits on one line at the template size, or it is written on 2 lines at the small size: the `{Title}` box's own template size times the hymn type's `titleSmallScale`, rounded down to a whole point (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13). On 2 lines, the top of `{Text}` moves down by one title line, at the size the title is written in, for every slide of the hymn; its bottom stays where it is. There is no second measuring (Changed 2026-12-12, u3-layout functional-design, Q30: at most 2 lines, replacing Q25).
4. Paginate once with W3 against that box, units = whole blocks, with a block taller than a slide split evenly first (BR4.1).

Worked case: a `{Title}` box that holds 30 capital characters on one line at the template size, and the title "O LOVE THAT WILL NOT LET ME GO" (30 characters). Measured with " (9/9)" it is 36 characters, so it is written on 2 lines at the small size (a 40 pt box at `titleSmallScale` 0.8 gives 32 pt; Changed 2026-12-19, u3-layout code-generation, Step 14 Q13); `{Text}` loses one title line (at the small size) from its top on every slide, and the hymn is laid out once against that box. If it turns out to need 10 slides, "(10/10)" is one character wider than measured; this is accepted.
5. Write "TITLE (n/N)" or the bare title (BR4.4), and pick one background for all the hymn's slides (BR4.6).

### W3. Paginating and balancing (Paginator)

1. Measure each unit's height in lines with the measurement font and kerning, against the box width less padding and indents (the verse start, numbered and bullet indents of BR1.3, BR5.2 and BR5.3), and the box height less `safetyMargin` (S1 values).
2. Fill: place units in order until the next does not fit, then start a new slide (BR3.1). A unit taller than an empty slide is split as its caller says (a verse at a line, a block evenly, a paragraph at sentences into even parts and a sentence at a word; Changed 2026-12-19, u3-layout code-generation, Step 9 Q7). Before the fill, a unit followed by a keep-with-previous unit (the reference or source line) that does not fit with it on an empty slide is split at a line: its last part takes as many of its last lines as fit on one slide with the keep-with-previous unit, gap included, and the rest stays before it (BR2.2, BR3.2; Changed 2026-12-19, u3-layout code-generation, Step 5 Q4).
3. Balance: among every way to cut the units in order into the fill's slide count, where every slide fits, choose the one with the smallest sum of squared line counts; on a tie the earlier slides are the fuller ones. No cut ever falls between a keep-with-previous unit and the unit before it (BR3.2). The slide count never grows (Changed 2026-12-19, u3-layout code-generation, Step 5 Q3; Step 5 Q4).
4. Return the slides with their units. Tests check: the fewest slides, no overflow, and that no other valid split into the same number of slides has a smaller sum of squared line counts, by brute force on small rows (FR5.7; Changed 2026-12-19, u3-layout code-generation, Step 5 Q3).

```text
n = slide count of fill(units); m = number of units
best[0][m] = 0
for k in 1..n, for j in m-1 down to 0:
  best[k][j] = min over e > j, where units j..e-1 fit on one slide
               and no cut falls before a keep-with-previous unit,
               of lines(j..e-1)^2 + best[k-1][e]
slides: from j = 0, each slide ends at the largest e that keeps the best cost,
        so on a tie the earlier slides are the fuller ones
```

(Changed 2026-12-19, u3-layout code-generation, Step 5 Q3: was a loop of single moves between neighbouring slides.)

### W4. Laying out a text item (TextBlockLayout)

1. Parse the CommonMark; render bold, italic, bullet and numbered lists, line breaks and links; anything else becomes plain text, with no warning at Make slides (the editor warns while the user types) (BR5.4; Changed 2026-12-19, u3-layout code-generation, Step 9 Q8). Every single Enter is a new line within the paragraph, a soft line break written like a hard one; a blank line starts a new paragraph (Changed 2026-12-19, u3-layout code-generation, Step 9 Q9).
2. Number every ordered list by BR5.2, before pagination, so the numbers carry on across slides. A nested list's indent starts at its parent item's text start, and a numbered item hangs at the width of the widest number in its list plus one normal space, where the tab stops (Q24). An item split across slides shows no number on the next slide and keeps its indent (Changed 2026-12-09, u3-layout functional-design, review-01 R-03 and R-10). A numbered item keeps its number whatever it starts with: before a quote, a heading or code, the number is on the same line as its first text; before a list, the number is on a line of its own, kept on the same slide as the list (BR5.2; Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). A bullet item hangs at its level's bullet glyph width plus one normal space, and U3 writes that indent after the bullets are created (BR5.3; Changed 2026-12-12, Q29).
3. Measure each paragraph (a list item counts as one). A paragraph taller than an empty slide is split with Java's English sentence breaker into the fewest parts that each fit, as even as possible, each part one paragraph with its sentences joined as written; a sentence taller than a slide is split at a word (BR5.1, BR5.6; Changed 2026-12-19, u3-layout code-generation, Step 9 Q7).
4. Paginate with W3, units = whole paragraphs or parts, `paragraphGap` between them, with the title repeated on every slide (Changed 2026-12-19, u3-layout code-generation, Step 9 Q7). In an Announcements or Supplications row (editor `text-blocks`), each item is its own text item: the steps above run for each item in order, each item starts a new slide, and two items never share a slide; every slide has the row's title, and Supplications' numbers count 1, 2, 3 across the slides (BR5.7; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). The row hands over only its items that have text, numbered or not, so an item with no text gets no slide and no number, and the numbers always start at 1 with no gaps (BR5.7; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). An item has text when its Markdown shows something on a slide: spaces (no-break and other Unicode spaces too), invisible format characters, emphasis marks with no words, `---`, a lone `>` or `#`, and a link with no words show nothing. `TextBlockLayout.hasVisibleText` is this one rule, and the layout itself also leaves out an item that has no text. The row hands its items one by one; they are no longer also joined into one text (BR5.7; Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). A Catechism or Spiritual Wisdom row is one text item, as before.
5. For Spiritual Wisdom, add the source line last, right-aligned (BR5.5). On the slide where it lands, after pagination, an empty paragraph replaces the `paragraphGap` above it when one more line still fits the box, and then neither has space above; otherwise it keeps `paragraphGap` (BR5.5; Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 34).

### W5. Simple slides (SimpleSlideLayout) and dates (ServiceDates)

1. Header (Sunday Service, Worship): title in `{Title}`, `ServiceDate.headerText` in `{Text}` (BR7.1).
2. Sermon (layout kind `sermon`): first the Sermon Header slide, sermon title in `{Title}`, speaker in `{Text}`, no date, on the type's `tag`, `autoppt:title-text 13` (BR7.2); then the passage slides on the type's `passageTag`, `autoppt:title-text 4`, laid out by W1 as a reference-titled passage, and none when the passage field is empty (BR2.6). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: one `sermon` type replaces `sermon-header` and `sermon-passage`)
3. Next Week's Schedule: one value per role, `emptyRoleText` for an empty role, and next week's date (BR7.5, BR7.4).
4. Chinese Monthly Scripture: title only on `autoppt:title-text 2`, empty `{Text}`, reminder in the notes (BR7.6).
5. Static: copied as they are (BR7.7).
6. Every title in capitals (BR6.1), at most 2 lines, at the small size only when on 2 lines, with `{Text}` never moved; the sermon title is the exception (BR6.2; Changed 2026-12-12, Q30).

### W6. Spike S2 (SM1)

1. U3 Code Generation builds W1 with Google's hanging indent and a tab after the number (Q50).
2. The developer makes a real PPT from their own terminal with a long passage that has verses 9, 10 and 100 (for example the field "Psalm 119:9-10; Psalm 119:97-104") and a verse that wraps, on a Bible Passage row; an Announcements row with one numbered list that has items 9 and 10 and an item that wraps; and a Spiritual Wisdom row with a source (Changed 2026-12-09, u3-layout functional-design, review-01 R-03).
3. The developer judges the PPT in Google Slides (BR1.1): verse starts and continuation lines, list item starts and wrapped lines, and the right-aligned source line.
4. The result is recorded with U3's Code Generation. On a failure the record says fail, and Code Generation waits for the developer's decision; there is no spacing fallback (BR1.2, SM1; Changed 2026-12-12, u3-layout functional-design, Q50).

## Error handling at the Unit's boundaries

| Case | What happens |
|---|---|
| A layout value is not a number or is negative | `layout.yaml` is malformed, handled by the existing configuration rule (BR8.1) |
| A placeholder, its size or its font metrics is missing | The row shows Problem "Couldn't measure the slide. Ask the developer."; the log names the tag and what is missing (BR8.2) |
| A raised verse number is wider than `verseTextStart` | Not an error: the measured width wins for the whole row (BR1.3) |
| A title over its length limit, or that does not fit on 2 lines | The editors stop typing past `titleMaxLength`. At layout, a title that still does not fit on 2 lines (a library hymn, a reference title) is cut at the last whole word that fits, with "…", and the row is still made (BR6.2; Changed 2026-12-12, u3-layout functional-design, Q32 A, Q33 A) |
| A request whose verses the ESV all omits ("Matthew 18:11") | ESV returns the neighbours (18:10 and 18:12); the row is Problem "The ESV leaves out 'Matthew 18:11'. Choose another verse." and no PPT is made (BR2.8, Q36 A) |
| A request that runs from one book into the next ("Genesis 50-Exodus 1") | Read from the ranges ESV parsed, before the BR2.8 check; the row is Problem "A passage can't run from one book into the next. Split it with ';' (for example 'Genesis 50; Exodus 1')." and no PPT is made (BR2.9; Added 2026-12-19, u3-layout code-generation, review-01 Q22) |
| A setting a slide type in the service needs is missing (for example `titleMaxLength`, `verseTextStart`, `sideInset`) | Make slides makes no slides and shows "A setting is missing from the shared library. Ask the developer."; the log names the file, the type and the missing key (BR8.4; Changed 2026-12-12, u3-layout functional-design, Q38 C, Q39) |
| The template has no hymn background slide | The hymn row cannot be made, as BR8.2 says; Check template reports it (FR13.4) |
| Unsupported Markdown | Plain text, and the row is still made; Make slides shows and logs no warning, the editor (U4) warns while typing (BR5.4; Changed 2026-12-19, u3-layout code-generation, Step 9 Q8) |
| A word wider than a line | Broken at a character boundary (BR5.6) |

## Corner sweep

- Empty passage field, or a reference not found: handled before layout by U2/U4 (FR5.10).
- A passage of one verse: one slide, its reference "—John 3:16" or, for a reference-titled row, the title JOHN 3:16.
- A piece that is not continuous, "John 3:16, 18": ESV's reference is kept, "—John 3:16, 18" or the title JOHN 3:16, 18, and both verses may share a slide (BR2.7).
- A whole chapter, "Psalm 1": the reference is "—Psalm 1:1–6" and a reference title PSALM 1:1-6 (BR2.7).
- A Bible Passage row whose title was cleared: every slide has an empty title, and each chapter still ends with its reference line (BR2.5).
- A reference line or source line on a balanced chapter: it counts in the last slide's lines, stays there and never starts a slide on its own. A last verse that fits a slide alone but not with the reference line is split at a line, its last lines sharing the slide with the reference line and carrying no verse number (BR2.2, BR3.2; Changed 2026-12-19, u3-layout code-generation, Step 5 Q4).
- A numbered item split across slides: no number on the second slide, the same indent (BR5.2).
- Two paragraphs that each fit on an empty slide: each moves whole; a paragraph taller than a slide is split at sentences into even parts, and a sentence taller than a slide at a word (BR5.1; Changed 2026-12-19, u3-layout code-generation, Step 9 Q7).
- Two short announcements that would fit together on one slide: each takes its own slide, both titled with the row's title. An announcement taller than one slide continues on the next slides with the same title, and the next announcement starts a new slide after it (BR5.7; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5).
- Three short supplications: three slides, numbered 1, 2 and 3 (BR5.2, BR5.7; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5).
- Three supplications whose second item has no text: two slides, numbered 1 and 2 (BR5.7; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).
- A template with no hymn background slide: the hymn row cannot be made (BR4.6, BR8.2).
- A hymn title on 2 lines: written at the small size (the box's template size times the hymn type's `titleSmallScale`, rounded down; Changed 2026-12-19, u3-layout code-generation, Step 14 Q13), and `{Text}` loses one title line from its top (BR4.5). A 1-line title is never at the small size (BR6.2).
- A 2-line title on any other slide type: written at the small size, and `{Text}` does not move (BR6.2).
- "Matthew 18", where the ESV omits verse 11 (verified by the developer): ESV parses one range, so the piece is continuous; the reference line is "—Matthew 18:1–35" and a reference title MATTHEW 18:1-35 (BR2.7, Q28). The same holds for every verse the ESV omits.
- "Matthew 18:11" alone: ESV returns 18:10 and 18:12, and the parsed range holds no returned verse; the row is Problem "The ESV leaves out 'Matthew 18:11'. Choose another verse." and no PPT is made (BR2.8, Q36 A).
- "Genesis 50-Exodus 1": the parsed range runs from Genesis into Exodus; the row is Problem "A passage can't run from one book into the next. Split it with ';' (for example 'Genesis 50; Exodus 1')." and no PPT is made; "Genesis 50; Exodus 1" is two pieces and is laid out as usual (BR2.9; Added 2026-12-19, u3-layout code-generation, review-01 Q22).
- A library hymn title that does not fit on 2 lines at the small size: cut in the title text at the last whole word that fits, and the counter follows the "…" ("LONG TITLE… (2/5)") (BR6.2, BR4.5, Q33 A, Q45).
- A sermon title of 120 characters: at the template size on as many lines as it needs; nothing moves (BR6.2, Q35 A).
- "Genesis 1:30-2:3, 5": ESV parses two ranges; chapter 1 ends "—Genesis 1:30–31" and chapter 2 ends "—Genesis 2:1–3, 5"; as reference titles, GENESIS 1:30-31 then GENESIS 2:1-3, 5 (BR2.7, Q26, Q28).
- A wrapped bullet item: its lines are measured at its indentStart, the glyph width plus one normal space (BR5.3).
- A continuous range "John 3:16-18": the reference line is "—John 3:16–18" with an en dash, the title JOHN 3:16-18 with a hyphen (BR2.7, Q27).
- A chapter of 176 verses (Psalm 119): the start is the width of "176" plus `wideVerseNumberGap` spaces (1) for the whole row (Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33: it was a space).
- A Bible Passage spanning chapters with a typed title: the title is the same on every slide.
- A hymn with one block taller than two slides: split into three even parts.
- A hymn whose chorus is written twice: shown twice, in file order; blocks are split at one or more blank lines, a line of only spaces counting as blank (BR4.3; Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).
- A numbered list written 1, 1, 1 that continues on a second slide: 1, 2 on the first, 3 on the second.
- A numbered list written 3, 5, 7: shown 3, 5, 7.
- A title with no letters that change case (本月金句, "2026"): unchanged.
- Turkish or another computer language setting: the upper case does not depend on it (BR6.1).
- Try again after a failure: the backgrounds are picked again (BR4.6).

## The AutoPPTData changes

Nothing under `/Users/david/Documents/AutoPPTData` is edited by this stage. The developer applies these changes and commits them. The test copies in this project already carry the same content.

**When to apply.** `config/slide-types.yaml` and `config/presets/normal.yaml` can be applied at any time: the U2 build does not check layout kinds and reads only the `bible-passage` tag, which does not change. Apply them soon: `AutoPptDataFilesTest` says the files under `core/src/test/resources/autopptdata/` are byte-identical copies of AutoPPTData's `config/` folder, and the test copies of these two files already carry the change, so that statement is untrue until AutoPPTData has it too.

**`sourceIndent` stays.** AutoPPTData's `config/layout.yaml` keeps `sourceIndent` until every user runs a U3 build, because the U2 build fails to load `layout.yaml` without it (it stops with a missing-field error and the whole configuration is lost). U3 ignores the value, so keeping it costs nothing. The test copy of `layout.yaml` keeps it too, and loses it in the same commit as AutoPPTData's, so the two stay identical (Changed 2026-12-09, u3-layout functional-design, review-01 R-08 and the developer's answer).

### `config/slide-types.yaml`

Replace the whole file with the lines at the end of this section (Changed 2026-12-19, u3-layout code-generation, Step 15 Q18 and Q19: the full file is given, because spike S2 corrected the layout tags). Compared with AutoPPTData's file today, it:

- adds `reference-titled-passage` (Call to Worship, Sermon Passage) and `prayer-of-confession`;
- gives `offering` the default title "Offering"; the Offering is on `autoppt:offering` only (Q19);
- moves `sermon-header` to `autoppt:title-text 13` and `chinese-monthly-scripture` to `autoppt:title-text 2`, and deletes the `title-only` type;
- moves `announcements`, `supplications` and `spiritual-wisdom` to `autoppt:title-text 2` (Q18). No type uses `autoppt:title-text 3`, the template's dynamic Apostles' Creed layout: the static creed is used;
- puts `prayer-of-confession` on `autoppt:title-text 5`, which only it uses (Q19). It is laid out like a Bible Passage row: its title in capitals on every slide, a new slide for each chapter, each chapter ending with its reference line;
- adds `titleMaxLength` and `titleSmallScale` (below) and replaces the "Provisional" header comment.

Every slide type that writes a `{Title}` must get `titleMaxLength` before a U3 build is used (Q32 A, Q37), and every one of them but `sermon-header` must also get `titleSmallScale` (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13). A title too long for one line is written on 2 lines at its `{Title}` box's own template size times `titleSmallScale`, rounded down to a whole point; 0.8 is the starting value for every type (the template's 72 pt header title gives 57, the 45 pt titles give 36, the 40 pt titles give 32). Set each `titleMaxLength` so the widest capitals fit on 2 lines at that small size in its box; the 40s below are working values, the same as in this project's test copy. A U3 build with any of them missing makes no slides and shows "A setting is missing from the shared library. Ask the developer." (BR8.4). The U2 build ignores keys it does not know, so the values can be added now (Changed 2026-12-12, u3-layout functional-design).

`titleMaxLength: 40` and `titleSmallScale: 0.8` go on every type with a `{Title}` but `sermon-header`, which gets `titleMaxLength: 120` only, and `spiritual-wisdom`, whose `titleSmallScale` is `1.0` so a 2-line title keeps the template size (Changed 2026-12-19, u3-layout code-generation, Step 15 Q20); `opening-passage` (no `{Title}`), `next-week-schedule` and the static types get neither.

The whole file, the same as this project's `core/src/test/resources/autopptdata/config/slide-types.yaml`, byte for byte (Changed 2026-12-19, u3-layout code-generation, Step 15 Q18 and Q19):

```yaml
# The slide types (contract C7; tags from contract C10). "+ Add slide" is built from this list.
# Which title-text layout each type uses was checked against the template in spike S2
# (2026-12-19): autoppt:title-text 3 is a dynamic Apostles' Creed layout no type uses, because
# the static creed is used; autoppt:title-text 5 is Prayer of Confession's alone. The static tag
# names are still provisional until the first full service is made.
# The key is the identity of a type. Presets and the service file store the key.
# Several types may share one layout tag. A static type that spans several template slides
# lists its tags in order under "tags"; every other type has one "tag".
# Every type with a {Title} has titleMaxLength: the most characters its title may have (the
# hymn counter not counted). Every one of them but sermon-header also has titleSmallScale: a
# title too long for one line is written on 2 lines at its {Title} box's size times this,
# rounded down to a whole point (0.8 turns 72 pt into 57, 45 into 36 and 40 into 32).
# The titleMaxLength values other than sermon-header's 120 are working values for now.
# Read-only in the app. The developer edits this file.
schemaVersion: 1
types:
  - key: opening-passage
    tag: "autoppt:opening-passage"
    layoutKind: passage
    editor: passage
    defaultTitle: null
  - key: bible-passage
    tag: "autoppt:title-text 2"
    layoutKind: passage
    editor: passage
    defaultTitle: null # each preset row gives its own title
    titleMaxLength: 40
    titleSmallScale: 0.8
  # Changed 2026-12-08 (u3-layout functional-design): Call to Worship and Sermon Passage.
  # Each chapter's slides are titled with its reference and have no reference line;
  # the preset row's title is the row label in the slide list only.
  - key: reference-titled-passage
    tag: "autoppt:title-text 2"
    layoutKind: reference-passage
    editor: reference-passage
    defaultTitle: null
    titleMaxLength: 40
    titleSmallScale: 0.8
  # Changed 2026-12-19 (u3-layout code-generation, Q19): Prayer of Confession has its own
  # layout, autoppt:title-text 5. It is laid out like a Bible passage with its own title.
  - key: prayer-of-confession
    tag: "autoppt:title-text 5"
    layoutKind: passage
    editor: passage
    defaultTitle: "Prayer of Confession"
    titleMaxLength: 40
    titleSmallScale: 0.8
  - key: offering
    tag: "autoppt:offering"
    layoutKind: passage
    editor: passage
    defaultTitle: "Offering" # Changed 2026-12-08: the template's Offering slide has a {Title} placeholder
    titleMaxLength: 40
    titleSmallScale: 0.8
  - key: sunday-service-header
    tag: "autoppt:title-text 1"
    layoutKind: header
    editor: header
    defaultTitle: null
    titleMaxLength: 40
    titleSmallScale: 0.8
  - key: worship-header
    tag: "autoppt:title-text 1"
    layoutKind: header
    editor: header
    defaultTitle: null
    titleMaxLength: 40
    titleSmallScale: 0.8
  - key: sermon-header
    tag: "autoppt:title-text 13" # Changed 2026-12-08: sermon title in {Title}, speaker in {Text}, no date
    layoutKind: header
    editor: header # with speaker
    defaultTitle: null
    titleMaxLength: 120 # written at the template size on as many lines as it needs
  - key: announcements
    tag: "autoppt:title-text 2" # Changed 2026-12-19 (Q18): was title-text 3
    layoutKind: text-blocks
    editor: text-blocks
    defaultTitle: "Announcements"
    titleMaxLength: 40
    titleSmallScale: 0.8
  - key: supplications
    tag: "autoppt:title-text 2" # Changed 2026-12-19 (Q18): was title-text 3
    layoutKind: text-blocks
    editor: text-blocks
    defaultTitle: "Supplications"
    titleMaxLength: 40
    titleSmallScale: 0.8
  - key: catechism
    tag: "autoppt:title-text 4"
    layoutKind: text-blocks
    editor: text-blocks
    defaultTitle: null # each preset row gives its own title
    titleMaxLength: 40
    titleSmallScale: 0.8
  - key: spiritual-wisdom
    tag: "autoppt:title-text 2" # Changed 2026-12-19 (Q18): was title-text 5
    layoutKind: quote
    editor: quote
    defaultTitle: "SPIRITUAL WISDOM AND PROFOUND SAYINGS"
    titleMaxLength: 40
    titleSmallScale: 1.0 # Changed 2026-12-19 (Q20): a 2-line title keeps the template size
  - key: chinese-monthly-scripture
    tag: "autoppt:title-text 2" # Changed 2026-12-08: was title-text 13; the title-only type is removed
    layoutKind: title-only
    editor: title-only
    defaultTitle: "本月金句"
    titleMaxLength: 40
    titleSmallScale: 0.8
  - key: hymn
    tag: "autoppt:hymn-background" # the pool, the one tag that may repeat in the template
    layoutKind: hymn
    editor: hymn
    defaultTitle: null
    titleMaxLength: 40
    titleSmallScale: 0.8
  - key: next-week-schedule
    tag: "autoppt:schedule"
    layoutKind: schedule
    editor: schedule
    defaultTitle: null
  - key: lords-prayer
    tags: ["autoppt:static lords-prayer 1", "autoppt:static lords-prayer 2"]
    layoutKind: static
    editor: null
    defaultTitle: null
  - key: holy-communion
    tags:
      - "autoppt:static holy-communion 1"
      - "autoppt:static holy-communion 2"
      - "autoppt:static holy-communion 3"
    layoutKind: static
    editor: null
    defaultTitle: null
  - key: apostles-creed
    tags: ["autoppt:static creed 1", "autoppt:static creed 2"]
    layoutKind: static
    editor: null
    defaultTitle: null
  - key: doxology
    tag: "autoppt:static doxology"
    layoutKind: static
    editor: null
    defaultTitle: null
  - key: benediction
    tag: "autoppt:static benediction"
    layoutKind: static
    editor: null
    defaultTitle: null
```

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: the file above, and the list and the two paragraphs before it, are `slide-types.yaml` as written at U3. U4 changed it since; its functional-spec lists every change. Today one `sermon` type (layout kind and editor `sermon`) replaces `sermon-header` and the Sermon Passage: its `tag`, `autoppt:title-text 13`, is the Sermon Header slide, and its new `passageTag`, `autoppt:title-text 4`, is the reference-titled passage slides. It has `titleMaxLength: 120` for the sermon title and `titleSmallScale: 0.8`, used only by the passage slides' reference titles; the sermon title is still never made smaller. `catechism` is on `autoppt:title-text 2`, and `call-to-worship`, the Call to Worship type that replaced `reference-titled-passage` at U4, is on `autoppt:title-text 4`.)

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: today the file also has a `monthly-scripture` type, name "Monthly Scripture", default title "MONTHLY SCRIPTURE", on `autoppt:title-text 2`, with layout kind and editor `passage`, `titleMaxLength: 50` (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9) and `titleSmallScale: 0.8`. The `text-blocks` types are unchanged in the file; each of their items now starts its own slide (BR5.7).)

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: today every `defaultTitle` in the file is written in title case, for example `spiritual-wisdom`'s "Spiritual Wisdom and Profound Sayings", `monthly-scripture`'s "Monthly Scripture" and the Bible Verse Memorization types' "Bible Verse Memorization" and "Bible Verse Memorization (Next Week)". `sunday-service-header` has `defaultTitle: "Sunday Service"` and `worship-header` has `defaultTitle: "Worship"`. `chinese-monthly-scripture` keeps 本月金句. The slides still show every title in capitals (BR6.1).)

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9: every `titleMaxLength: 40` in the file above, and in the two paragraphs before it, is `titleMaxLength: 50` today, so a title such as "THE WESTMINSTER SHORTER CATECHISM Q&A #85" fits. The Sermon keeps `titleMaxLength: 120`. These are still working values, chosen by the developer as BR6.2 says.)

Hymns (Q6): a hymn file has no block headers such as `[v1]` and no `arrangement`; the blocks are separated by blank lines, in the order sung. Nothing in `config/` mentions either, so no config line changes for it (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).

### `config/presets/normal.yaml`

Replace the comment line "skipped and reported. Bible passage and catechism rows give their own title." with:

```yaml
# skipped and reported. Bible passage and catechism rows give their own title; a
# reference-titled passage row's title is its label in the slide list only (its slides
# are titled with the passage reference). Every slide title is shown in capitals.
# Changed 2026-12-08 (u3-layout functional-design).
```

Then change five rows:

| Row | Before | After |
|---|---|---|
| 6 | `type: bible-passage`, `title: "Bible Verse Memorization (this week)"` | `type: bible-passage`, `title: "BIBLE VERSE MEMORIZATION"` |
| 8 | `type: bible-passage`, `title: "Bible Verse Memorization (next week)"` | `type: bible-passage`, `title: "BIBLE VERSE MEMORIZATION (NEXT WEEK)"` |
| 12 | `type: bible-passage`, `title: "Call to Worship"` | `type: reference-titled-passage`, `title: "Call to Worship"` |
| 16 | `type: bible-passage`, `title: "Prayer of Confession"` | `type: prayer-of-confession # Changed 2026-12-19 (u3-layout code-generation, Q19): was bible-passage`, `title: "Prayer of Confession"` (Changed 2026-12-19, u3-layout code-generation, Step 15 Q19) |
| 19 | `type: bible-passage`, `title: "Sermon Passage"` | `type: reference-titled-passage`, `title: "Sermon Passage"` |

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: this table is `presets/normal.yaml` as changed at U3. Today row 12 is `type: call-to-worship` with no title, and the Sermon Header row and row 19 are one `type: sermon` row; U4's functional-spec lists the changes.)

"Monthly Scripture" (row 3) stays as it is and shows as MONTHLY SCRIPTURE (FQ18 A).

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: the sentence above is row 3 as it was at U3. Today row 3 is `type: monthly-scripture`, its own slide type, laid out as a passage, whose slides are still titled MONTHLY SCRIPTURE; U4's functional-spec lists the change.)

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: rows 6 and 8 in the table above are as changed at U3. Today every preset `title` is written in title case: the two Bible Verse Memorization rows have "Bible Verse Memorization" and "Bible Verse Memorization (Next Week)", sharing one slide type (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up, after feedback 13-14). The two Catechism rows are titled "The Westminster Shorter Catechism Q&A" and "The Westminster Shorter Catechism Q&A (Next Week)" (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up, after feedback 15-20). The slides still show every title in capitals (BR6.1).)

The whole file after these changes, the same as this project's `core/src/test/resources/autopptdata/config/presets/normal.yaml`, byte for byte (Changed 2026-12-19, u3-layout code-generation, Step 15 Q19):

```yaml
# The default slide list every new service starts from (contract C7, FR3.3).
# Provisional: today's order, taken from the 27 September and 4 October 2026 PPTs.
# The developer corrects it here as a data change. This is the only preset the app reads.
# Each row names a slide-type key from slide-types.yaml; a row whose key is not there is
# skipped and reported. Bible passage and catechism rows give their own title; a
# reference-titled passage row's title is its label in the slide list only (its slides
# are titled with the passage reference). Every slide title is shown in capitals.
# Changed 2026-12-08 (u3-layout functional-design).
schemaVersion: 1
rows:
  - type: opening-passage
  - type: sunday-service-header
  - type: bible-passage
    title: "Monthly Scripture"
  - type: chinese-monthly-scripture
  - type: announcements
  - type: bible-passage
    title: "BIBLE VERSE MEMORIZATION"
  - type: catechism
    title: "Catechism (this week)"
  - type: bible-passage
    title: "BIBLE VERSE MEMORIZATION (NEXT WEEK)"
  - type: catechism
    title: "Catechism (next week)"
  - type: spiritual-wisdom
  - type: worship-header
  - type: reference-titled-passage
    title: "Call to Worship"
  - type: lords-prayer
  - type: hymn
  - type: hymn
  - type: prayer-of-confession # Changed 2026-12-19 (u3-layout code-generation, Q19): was bible-passage
    title: "Prayer of Confession"
  - type: apostles-creed
  - type: sermon-header
  - type: reference-titled-passage
    title: "Sermon Passage"
  - type: hymn
  - type: offering
  - type: hymn
  - type: doxology
  - type: benediction
  - type: next-week-schedule
```

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: today the `sermon-header` row and the `reference-titled-passage` row titled "Sermon Passage" above are one `type: sermon` row, and the `reference-titled-passage` row titled "Call to Worship" is `type: call-to-worship`.)

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: today the `bible-passage` row titled "Monthly Scripture" above is `type: monthly-scripture`.)

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: today the two rows titled "BIBLE VERSE MEMORIZATION" and "BIBLE VERSE MEMORIZATION (NEXT WEEK)" above are titled "Bible Verse Memorization" and "Bible Verse Memorization (Next Week)", in title case like every preset title. The slides still show them in capitals.)

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: today the file also has a `type: supplications` row right after the `spiritual-wisdom` row above. An Announcements or Supplications row with no item that has text makes no slides; U4's functional-spec, R15, says so.) (Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: such a row hands over only its items that have text, so a Supplications item with no text is never numbered, and a service whose rows are all such rows makes no PPT; U4's functional-spec, R15 and R37, says so.) (Note added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up: today the two Catechism rows above are titled "The Westminster Shorter Catechism Q&A" and "The Westminster Shorter Catechism Q&A (Next Week)", and the next-week Bible Verse Memorization row is `type: bible-verse-memorization`; U4's functional-spec, changes 23 and 24, gives the lines.)

### `config/layout.yaml` and `config/fonts.yaml`

No setting has a fallback any more (Q38 C): every setting a slide type uses must be in the file **before the first U3 build is used**, or Make slides makes no slides and shows "A setting is missing from the shared library. Ask the developer." The U2 build ignores keys it does not know, so all of these can be added now. Keep `sourceIndent` as it is (see above).

| Setting | File | Needed by | Value to add | In AutoPPTData today |
|---|---|---|---|---|
| `verseGap` | layout.yaml | passage, reference-passage | (unchanged) | 12, present |
| `blockGap` | layout.yaml | hymn | 12 (today's `verseGap`) | missing: add |
| `paragraphGap` | layout.yaml | text-blocks, quote | 12 (today's `verseGap`) | missing: add |
| `hymnSplitFrom` | layout.yaml | hymn | 0.4 | missing: add |
| `hymnSplitTo` | layout.yaml | hymn | 0.8 | missing: add |
| `safetyMargin` | layout.yaml | passage, reference-passage, hymn, text-blocks, quote (the kinds whose body text is paged) (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C) | (unchanged) | 0, present |
| `sideInset` | layout.yaml | those five kinds, and every type whose title is measured (every type with a `{Title}` but sermon-header) (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C) | 7.2 (the old fallback) | missing: add |
| `referenceRightIndent` | layout.yaml | passage types, quote | (unchanged) | 36, present (the old fallback was 18) |
| `emptyRoleText` | layout.yaml | schedule | (unchanged) | "N/A", present |
| `verseTextStart` | layout.yaml | passage, reference-passage | 0 (gives the old behaviour: the measured number width alone) | missing: add |
| `verseNumberScale` | layout.yaml | passage, reference-passage | 0.65, checked on real slides in spike S2; above 0, at most 1 (Added 2026-12-19, u3-layout code-generation, Step 15 Q20; Changed 2026-12-19, u3-layout code-generation, Step 15 Q21: no longer a working value) | missing: add |
| `titleSmallScale` | slide-types.yaml, per type | every type with a `{Title}` but sermon-header | 0.8 for every type to start, 1.0 for spiritual-wisdom (Changed 2026-12-19, u3-layout code-generation, Step 15 Q20); your value per type, above 0 and at most 1 (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13; replaces `titleSmallSize` in layout.yaml) | missing: add |
| `lineHeight` | fonts.yaml, per font | every font fonts.yaml maps, for the five paged kinds (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C) | (unchanged) | 1.23, present for both fonts |
| `widthScale` | fonts.yaml, per font | every font fonts.yaml maps, for the five paged kinds and every type whose title is measured (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C) | (unchanged) | 1.0, present for both fonts |
| `titleMaxLength` | slide-types.yaml, per type | every type with a `{Title}` | your value per type; 120 for sermon-header (40 for the rest as working values) | missing: add |

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: this table is the settings as listed at U3. Today the `sermon` type takes the place of `sermon-header`: it has `titleMaxLength: 120` and also `titleSmallScale` 0.8, used only by its passage slides' reference titles, and its passage slides need the same settings as the `reference-passage` kind (BR8.4).)

(Note added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9: the working `titleMaxLength` in the table's last row is 50 today, not 40, for every type with a `{Title}` but the Sermon, which keeps 120.)

In `config/layout.yaml` (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13: there is no small title size line, and these are the exact lines):

1. Replace the comment `# Space between two verses, and before the reference line.` with `# Space between two verses, and above the reference line. Passages only.`
2. Replace the comment `# Indent of a quote's source line (used by later slide types).` with `# Not used by the app any more; kept because older app versions fail to start without it.` Keep `sourceIndent: 6` below it.
3. Replace the comment `# Gap between the reference line (for example "—Psalm 23") and the right edge of the box.` with these two lines:

```yaml
# Gap between the right edge of the box and the reference line (for example "—Psalm 23:1–6")
# and the Spiritual Wisdom source line.
```

4. Replace the last line, `# Not set: sideInset, taken off each side of the box width (7.2 pt when left out).`, with these lines:

```yaml
# Slides' inner padding on each side of a text box, in points (spike S1).
sideInset: 7.2

# Points from the inside of the box padding to the first word of each verse.
# The app uses this or the widest raised verse number plus one space, whichever is larger.
# 0 uses the measured number width alone.
verseTextStart: 0

# The width of a raised verse number as a fraction of its width at the body size: Google
# Slides draws a raised number smaller, so the verse text starts closer to it.
# 0.65 was checked on real slides in spike S2 (2026-12-19).
verseNumberScale: 0.65

# Space between hymn blocks that share a slide.
blockGap: 12

# Space between paragraphs and list items in announcements, supplications, catechism
# and quotes, and above the Spiritual Wisdom source line.
paragraphGap: 12

# A lyric line too wide for the box is split at punctuation between these fractions
# of its length, otherwise at the space nearest the middle.
hymnSplitFrom: 0.4
hymnSplitTo: 0.8
```

The finished `layout.yaml` is the same as this project's `core/src/test/resources/autopptdata/config/layout.yaml`, byte for byte (Changed 2026-12-12, u3-layout functional-design, Q40 A, Q41 A, Q43 C; Changed 2026-12-19, u3-layout code-generation, Step 14 Q13).

In `config/fonts.yaml`, replace the line `#   widthScale: multiplies the measured text width (1.0 when left out).` with these two lines (Q38 C):

```yaml
#   widthScale: multiplies the measured text width.
# Both are required for every font above: a missing one makes no slides.
```

The finished `fonts.yaml` is the same as this project's test copy, and so is `presets/normal.yaml` after the changes above (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13).

## Entity relationships (derived from entities.md)

```mermaid
erDiagram
    SlideType ||--o{ PassageRow : "types"
    PassageRow ||--|{ PassagePiece : "has"
    PassagePiece ||--|{ ChapterRun : "splits into"
    ChapterRun ||--|{ Verse : "holds"
    PassageRow ||--|| VerseStart : "computes"
    LayoutSettings ||--o{ VerseStart : "verseTextStart"
    HymnRow ||--|{ HymnBlock : "holds"
    BackgroundPool ||--o{ HymnRow : "gives a background"
    TextItem ||--|{ TextParagraph : "holds"
    PlannedSlide ||--|{ PlannedParagraph : "holds"
    ServiceDate ||--o{ PlannedSlide : "dates"
```

Text version: a slide type types each passage row; a row has pieces, each split into chapter runs of verses, and one verse start computed with `verseTextStart`. A hymn row holds blocks and gets a background from the pool. A text item holds paragraphs. Every layout produces planned slides of planned paragraphs, and the service date dates the header and schedule slides.

## Rules summary (derived from rules.md)

| Group | Rules |
|---|---|
| S2 and the verse start | BR1.1 to BR1.4 |
| Passages | BR2.1 to BR2.8 |
| Balancing | BR3.1, BR3.2 |
| Hymns | BR4.1 to BR4.7 |
| Text blocks | BR5.1 to BR5.6 |
| Titles | BR6.1, BR6.2 |
| Simple slides and dates | BR7.1 to BR7.7 |
| Configuration and failures | BR8.1 to BR8.4 |

## Sources

- [Q1] The documents' answers for U3, with changes 1.1 to 1.4, and the corrections at the summary confirmation (static titles across chapters, capitals for every title and the preset titles, and the kept "Sermon Passage" label).
- [Q2] to [Q16] The developer's answers on S2, `verseTextStart`, hymn lines, numbering, sentence boundaries, the source line, headers and backgrounds, with the follow-up answers FQ1 to FQ18 in the same file that refine them.
- [scope] Requirement, story and contract ids come from `requirements.md`, `stories.md` and `contract-summary.md`. The template slides were read from the developer's updated template (the 15th slide, slide 14 counting from 0, `autoppt:offering` with `{Title}` and `{Text}`; Changed 2026-12-12). The legacy rule for titled and reference-titled passages is from the legacy app's `SlideInputs.ini` (https://github.com/David-Jing/AutoPPTMaker/blob/main/AutoPPTMaker/SlideInputs.ini, a private repository).

## Assumptions & Open Questions

(Changed 2026-12-09, u3-layout functional-design: the five assumptions of the first version were answered by the developer after review-01 and are now decisions.)

- [decided] The reference-titled passage type uses the layout kind and editor `reference-passage`, with no editable title, because the title is defined by the verse source; the row label is in the preset row's existing `title` field, so the preset format does not change (review-01 Assumption 1, FQ14).
- [decided] A nested numbered or bulleted list starts its indent at its parent item's text start, and a numbered item's hanging indent is the width of the widest number in that list plus one normal space, where the tab stops (review-01 R-03, Q24; BR5.2).
- [decided] Every title and reference line gives the full chapter and verses, with the book name as U2 already writes it: "Psalm 1" gives "Psalm 1:1-6" (review-01 Assumption 2; BR2.7).
- [decided] Every title is at most 2 lines, kept so by a length limit; the small size is used only on a 2-line title; only hymns move `{Text}`; the Sermon Header's sermon title has a generous limit and its wrapping does not matter (Q30, replacing the Q17 and Q25 answers; BR6.2, BR4.5; Changed 2026-12-12).
- [decided] The hymn title is measured once with the counter "(9/9)" before layout; a hymn of 10 or more slides may run slightly wider (review-01 Assumption 3; BR4.5).
- [decided] The ESV "Psalm 119" stanza headings are already removed by U2's `EsvClient`; U3 does not handle headings.
- [decided] Only Google's hanging indent lines up verses, numbered items and bullets; there is no spacing fallback, and nothing inserts line breaks or padding; a failed S2 is recorded and waits for the developer (Q50, replacing Q8; BR1.2, BR1.4).
- [decided] A cut hymn title keeps its counter after the "…" ("LONG TITLE… (2/5)"), and the measuring includes " (9/9)" (Q45; BR6.2, BR4.5).
- [decided] The hymn slide's `{Title}` box must be top-anchored; Check template (U6) confirms it; the template's is anchored top left (Q46; BR4.5).
- [decided] `MakeSlidesRun` calls U3's settings check before the template copy; a missing layout or font value no longer fails the load, and `sourceIndent` is no longer read (Q47; BR8.4).
- Open: S2's result, which W6 records during U3's Code Generation.
- [decided] A numbered item's hanging indent is the width of the widest number in its list plus one normal space, and the tab stop sits at that point - the same rule as verses (Q24; BR5.2).
- [decided] Each verse carries its chapter, from the ESV verse id, and `Passage` carries ESV's parsed ranges; a piece is continuous when ESV parsed it as one range (Q28; a change to the U2-owned model; BR2.7).
- [decided] U3 writes each bullet paragraph's indents itself: the bullet glyph's width plus one normal space per level (Q29; BR5.3).
- [decided] The title limit is `titleMaxLength`, required on every slide type with a `{Title}` in `slide-types.yaml`, the hymn counter not counted (Q32 A, Q37).
- [decided] The editors stop typing past it; at layout a title over 2 lines is cut at the last whole word with "…" and the row is still made (Q33 A).
- [decided] The small title size is the `{Title}` box's own template size times the slide type's `titleSmallScale` in `slide-types.yaml` (above 0, at most 1), rounded down to a whole point; required, with no fallback, on every type whose title is measured (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13; replaces Q34 A's one `titleSmallSize` in `layout.yaml`, because the template's `{Title}` sizes differ by slide: 72, 45 and 40 pt).
- [decided] The sermon title's limit is 120 characters; it is written at the template size on as many lines as it needs, never at the small size, and nothing else moves (Q35 A).
- [decided] The ESV omits some verses (Matthew 18:11, Acts 8:37 and others); the developer verified that a request for "Matthew 18:11" returns 18:10 and 18:12. Continuity comes from ESV's parsed ranges for every omitted verse, never from gaps in returned verse numbers (Q28; BR2.7).
- [decided] A request whose verses the ESV all omits stops its row: "The ESV leaves out '<reference>'. Choose another verse." (Q36 A; BR2.8).
- [decided] A request that runs from one book into the next is not supported and stops its row: "A passage can't run from one book into the next. Split it with ';' (for example 'Genesis 50; Exodus 1')." (Added 2026-12-19, u3-layout code-generation, review-01 Q22; BR2.9).
- [decided] `titleMaxLength` is required on every slide type with a `{Title}`; when one is missing, Make slides makes no slides and shows "A setting is missing from the shared library. Ask the developer." (Q39); the log names the file, type and key (Q37; BR8.4).
- [decided] No layout or font setting has a fallback or default. Each is required for the slide types it applies to, and Make slides checks them before anything is made in Drive (Q38 C; BR8.1, BR8.4).
- [decided] A missing setting shows "A setting is missing from the shared library. Ask the developer."; no new failure kind; the log names the file, the type and the key (Q39; BR8.4).
- [decided] The hymn split range is two settings, `hymnSplitFrom` 0.4 and `hymnSplitTo` 0.8, required for the hymn type (Q40 A; BR4.2).
- [decided] Hymn blocks use `blockGap` and text paragraphs `paragraphGap`, each 12; `verseGap` is for passages only (Q41 A; BR4.1, BR5.1, BR5.5).
- [decided] The space after a verse number, list number or bullet stays one normal space, following each box's font and size (Q42 A).
- [decided] `titleSmallScale` starts at 0.8 on every type whose title is measured, and the developer sets each type's value: a 72 pt header title gives 57, 45 gives 36, 40 gives 32 (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13; replaces Q43 C's 80% `titleSmallSize`).
- [decided] A hymn's blocks in file order (FR6.6; there is no arrangement, Changed 2026-12-19, u3-layout code-generation, Step 8 Q6) and line spacing from the template (Google's rule) are not settings (Q44).
- [decided] A piece that crosses chapters with a gap in one of them gives each chapter its own slides and reference; the chapter with the gap uses the list form, "Genesis 2:1-3, 5" (Q26; BR2.7).
- [decided] Reference lines keep the en dash ("—Genesis 1:30–31", "—John 3:16–18"); titles keep the hyphen ("GENESIS 1:1-31") (Q27; BR2.7).
- Open: the values of `verseTextStart` and each type's `titleMaxLength`, which the developer sets after S2 and the first real hymns; every one is required, with no fallback, and each type's `titleSmallScale` starts at 0.8 (Q38 C; Changed 2026-12-19, u3-layout code-generation, Step 14 Q13).
- Open: the U3 slide samples for the U1 recheck of the S1 values (U1 BR1.5) are the W6 PPT and the first real hymns and announcements.
