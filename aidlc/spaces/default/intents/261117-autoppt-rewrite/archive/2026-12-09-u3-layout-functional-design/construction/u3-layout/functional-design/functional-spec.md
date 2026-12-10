# Functional Spec: u3-layout

Unit U3 (kind `library`) is the layout logic in `core`: the full `Paginator` with balancing, `PassageLayout`, `HymnLayout`, `TextBlockLayout`, `SimpleSlideLayout` and `ServiceDates`, plus spike S2 (unit-of-work.md U3, changed 2026-12-08). It reads the configuration snapshot (contract C7), the template info (contract C5) and one row's content, and returns the planned slides that `MakeSlidesRun` hands to the Google adapter. It makes no network call (BR8.3).

The data shapes are in `entities.md` and the decision logic in `rules.md`; both are the source of truth. This file is the source of truth for the workflows and the state machines, and carries two derived views at the end.

Stories this Unit implements (from `inception/user-stories/stories.md`, per `unit-of-work-story-map.md`): US3.1, US4.2, US5.1, US5.3, US5.4, US5.7, US6.1, US6.2, US6.3, US9.2, US9.3, US9.4, US9.5, US10.1, US10.2, US11.1, US12.6 and US18.3. The traceability is in `traceability.json`.

## What changed from the approved documents

The answers in `functional-design-questions.md` changed several approved documents. Each was archived first in `archive/2026-12-08-u3-layout-functional-design/` and marked "(Changed 2026-12-08, u3-layout functional-design)":

- `requirements.md`: FR4.1, FR4.2, FR4.3, FR4.5 (new), FR5.2, FR5.7, FR5.8, FR5.9, FR5.12, FR6.2, FR6.3 (removed), FR6.4, FR9.3, FR9.5, FR9.6, FR12.7.
- `stories.md`: AC4.1.1, AC4.2.3, AC5.2.3, AC5.3.3 (the balancing one), AC5.4.2, US5.7 and AC5.7.2, AC6.1.2, AC6.1.3, AC6.1.4, AC6.2.1, AC9.2.1 to AC9.2.3, AC9.4.2, AC12.6.1.
- `high-level-design.md` (knowledge document): §2.3 Offering row, the F1 settings table, §7.1, §7.2, §7.3 (V3, V5, V6, H4, T2, T3, new A1), §8.1 layout.yaml, the repository tree, the Chinese Monthly Scripture note and §12 S2.
- `components.md`: LayoutSettings, Paginator, PassageLayout, HymnLayout, TextBlockLayout, SimpleSlideLayout and SlideEditors.
- `contract-summary.md` (C7): the layout kinds and editors, the preset example, `verseTextStart`, `hymnTitleSmallSize`, and `sourceIndent` removed.
- `unit-of-work.md`: U3 (S2 order, layouts) and U4 (editors).
- `mockups.md` M3b, M3c, M3d, M3i and `wireframes.md` S3a, S3d2, S3g, S3h.
- U2 `functional-spec.md`: the slide types table, the default slide list and its assumption on layouts.
- The test copies `core/src/test/resources/autopptdata/config/slide-types.yaml` and `presets/normal.yaml`, and the assertions in `AutoPptDataFilesTest` that check them (the key list and row 12).

The same changes for the real files in AutoPPTData are under [The AutoPPTData changes](#the-autopptdata-changes) for the developer to apply.

## State machines

### SM1. Spike S2

```mermaid
stateDiagram-v2
    [*] --> Pending
    Pending --> TabBuilt: U3 builds the hanging indent with a tab (BR1.4)
    TabBuilt --> Pass: first real Make slides run judged even (BR1.1)
    TabBuilt --> Fail: first words or continuation lines uneven
    Fail --> SpacingBuilt: measured spacing replaces the tab (BR1.2)
    SpacingBuilt --> FallbackPass: the PPT is made and judged again
    SpacingBuilt --> Decide: still uneven
    Pass --> [*]
    FallbackPass --> [*]
    Decide --> [*]: the developer decides with U3's Code Generation
```

Text version: Pending, then TabBuilt. From TabBuilt the developer's judgement gives Pass (done, method tab) or Fail. Fail leads to SpacingBuilt, then FallbackPass (done, method measured-spacing) or, if still uneven, a decision by the developer. The result, the method and the PPT used are recorded with U3, as U1's record says for a deferred spike (U1 BR1.3).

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
2. Split each piece into `ChapterRun`s at each change of chapter (BR2.3).
3. Measure every verse number of the whole row as raised text at the body size; compute `VerseStart.start` (BR1.3).
4. Build each verse paragraph: number, tab, flattened text; superscript on the number; `indentStart = start`, `indentFirstLine = 0`; `spaceAbove = verseGap` except the first on a slide (BR1.4, BR2.1). With the S2 fallback, measured spaces replace the tab (BR1.2).
5. For a Bible Passage, Opening Passage or Offering row, add the chapter's reference paragraph at the end of each `ChapterRun`, right-aligned with `indentEnd = referenceRightIndent` (BR2.4).
6. Paginate each `ChapterRun` on its own with W3, units = whole verses (BR2.2, BR3.1, BR3.2).
7. Title each slide: the row's title on every slide (Bible Passage, Offering), the chapter's reference (reference-titled passage), or none (Opening Passage) (BR2.5, BR2.6), in capitals (BR6.1).

Example: "Genesis 1-2" on a Monthly Scripture row gives slides titled MONTHLY SCRIPTURE, the last of chapter 1 ending "—Genesis 1", then slides titled MONTHLY SCRIPTURE for chapter 2 ending "—Genesis 2". On a Call to Worship row it gives slides titled GENESIS 1:1-31, then GENESIS 2:1-25, with no reference line.

### W2. Laying out a hymn row (HymnLayout)

1. Take the blocks in arrangement order, as written (BR4.3).
2. Split every lyric line too wide for the box (BR4.2).
3. Measure the title in capitals with the counter it will need. Because the counter depends on the slide count, measure first with the widest counter possible for the likely count, then confirm after paginating. Apply BR4.5; a wrapped title shortens the `{Text}` box for every slide of the hymn.
4. Paginate with W3, units = whole blocks, with a block taller than a slide split evenly first (BR4.1).
5. Write "TITLE (n/N)" or the bare title (BR4.4), and pick one background for all the hymn's slides (BR4.6).

### W3. Paginating and balancing (Paginator)

1. Measure each unit's height in lines with the measurement font and kerning, against the box width less padding and indents, and the box height less `safetyMargin` (S1 values).
2. Fill: place units in order until the next does not fit, then start a new slide (BR3.1). A unit taller than an empty slide is split as its caller says (a verse at a line, a block evenly, a sentence at a word).
3. Balance: for each pair of neighbouring slides, move one whole unit across when it fits and narrows their line-count difference; repeat until no move narrows a difference (BR3.2). The slide count never grows.
4. Return the slides with their units. Tests check: the fewest slides, no overflow, and no single remaining move that narrows a difference (FR5.7).

```text
fill(units) -> slides
repeat
  changed = false
  for each neighbouring pair (a, b):
    if moving last(a) to b, or first(b) to a, fits and lowers |lines(a) - lines(b)|:
      move it; changed = true
until not changed
```

### W4. Laying out a text item (TextBlockLayout)

1. Parse the CommonMark; render bold, italic, bullet and numbered lists, line breaks and links; anything else becomes plain text with the FR9.2 warning (BR5.4).
2. Number every ordered list by BR5.2, before pagination, so the numbers carry on across slides. A nested list's indent starts at its parent item's text start.
3. Split paragraphs into sentences with Java's English sentence breaker (BR5.1).
4. Paginate with W3, units = whole sentences, with the title repeated on every slide.
5. For Spiritual Wisdom, add the source line last, right-aligned (BR5.5).

### W5. Simple slides (SimpleSlideLayout) and dates (ServiceDates)

1. Header (Sunday Service, Worship): title in `{Title}`, `ServiceDate.headerText` in `{Text}` (BR7.1).
2. Sermon Header: sermon title in `{Title}`, speaker in `{Text}`, no date, on `autoppt:title-text 13` (BR7.2).
3. Next Week's Schedule: one value per role, `emptyRoleText` for an empty role, and next week's date (BR7.5, BR7.4).
4. Chinese Monthly Scripture: title only on `autoppt:title-text 2`, empty `{Text}`, reminder in the notes (BR7.6).
5. Static: copied as they are (BR7.7).
6. Every title in capitals (BR6.1).

### W6. Spike S2 (SM1)

1. U3 Code Generation builds W1 with the tab method.
2. The developer makes a real PPT from their own terminal with a long passage that has verses 9, 10 and 100 (for example the field "Psalm 119:9-10; Psalm 119:97-104") and a verse that wraps, on a Bible Passage row and a Spiritual Wisdom row with a source.
3. The developer judges the PPT in Google Slides (BR1.1): verse starts and continuation lines, and the right-aligned source line.
4. On a failure, Code Generation switches to measured spacing (BR1.2) and the developer judges again.
5. The result is recorded with U3's Code Generation.

## Error handling at the Unit's boundaries

| Case | What happens |
|---|---|
| A layout value is not a number or is negative | `layout.yaml` is malformed, handled by the existing configuration rule (BR8.1) |
| A placeholder, its size or its font metrics is missing | The row shows Problem "Couldn't measure the slide. Ask the developer."; the log names the tag and what is missing (BR8.2) |
| A raised verse number is wider than `verseTextStart` | Not an error: the measured width wins for the whole row (BR1.3) |
| A hymn title still does not fit on two lines | Treated as BR8.2: the row cannot be measured |
| Unsupported Markdown | Plain text with a warning, and the row is still made (BR5.4) |
| A word wider than a line | Broken at a character boundary (BR5.6) |

## Corner sweep

- Empty passage field, or a reference not found: handled before layout by U2/U4 (FR5.10).
- A passage of one verse: one slide, its reference "—John 3:16" or, for a reference-titled row, the title JOHN 3:16.
- A chapter of 176 verses (Psalm 119): the start is the width of "176" plus a space for the whole row.
- A Bible Passage spanning chapters with a typed title: the title is the same on every slide.
- A hymn with one block taller than two slides: split into three even parts.
- A numbered list written 1, 1, 1 that continues on a second slide: 1, 2 on the first, 3 on the second.
- A numbered list written 3, 5, 7: shown 3, 5, 7.
- A title with no letters that change case (本月金句, "2026"): unchanged.
- Turkish or another computer language setting: the upper case does not depend on it (BR6.1).
- Try again after a failure: the backgrounds are picked again (BR4.6).

## The AutoPPTData changes

Nothing under `/Users/david/Documents/AutoPPTData` is edited by this stage. The developer applies these changes and commits them. The test copies in this project already carry the same content.

**When to apply.** `config/slide-types.yaml` and `config/presets/normal.yaml` can be applied at any time: the U2 build reads only the `bible-passage` row and ignores the rest. The `config/layout.yaml` change waits until U3's code ships, because the U2 build still requires `sourceIndent`.

### `config/slide-types.yaml`

Replace the `bible-passage` and `offering` entries with these three:

```yaml
  - key: bible-passage
    tag: "autoppt:title-text 2"
    layoutKind: passage
    editor: passage
    defaultTitle: null # each preset row gives its own title
  # Changed 2026-12-08 (u3-layout functional-design): Call to Worship and Sermon Passage.
  # Each chapter's slides are titled with its reference and have no reference line;
  # the preset row's title is the row label in the slide list only.
  - key: reference-titled-passage
    tag: "autoppt:title-text 2"
    layoutKind: reference-passage
    editor: reference-passage
    defaultTitle: null
  - key: offering
    tag: "autoppt:offering"
    layoutKind: passage
    editor: passage
    defaultTitle: "Offering" # Changed 2026-12-08: the template's Offering slide has a {Title} placeholder
```

Change the `sermon-header` tag:

```yaml
  - key: sermon-header
    tag: "autoppt:title-text 13" # Changed 2026-12-08: sermon title in {Title}, speaker in {Text}, no date
    layoutKind: header
    editor: header # with speaker
    defaultTitle: null
```

Change the `chinese-monthly-scripture` tag, and delete the whole `title-only` entry:

```yaml
  - key: chinese-monthly-scripture
    tag: "autoppt:title-text 2" # Changed 2026-12-08: was title-text 13; the title-only type is removed
    layoutKind: title-only
    editor: title-only
    defaultTitle: "本月金句"
```

### `config/presets/normal.yaml`

Replace the comment line "skipped and reported. Bible passage and catechism rows give their own title." with:

```yaml
# skipped and reported. Bible passage and catechism rows give their own title; a
# reference-titled passage row's title is its label in the slide list only (its slides
# are titled with the passage reference). Every slide title is shown in capitals.
# Changed 2026-12-08 (u3-layout functional-design).
```

Then change four rows:

| Row | Before | After |
|---|---|---|
| 6 | `type: bible-passage`, `title: "Bible Verse Memorization (this week)"` | `type: bible-passage`, `title: "BIBLE VERSE MEMORIZATION"` |
| 8 | `type: bible-passage`, `title: "Bible Verse Memorization (next week)"` | `type: bible-passage`, `title: "BIBLE VERSE MEMORIZATION (NEXT WEEK)"` |
| 12 | `type: bible-passage`, `title: "Call to Worship"` | `type: reference-titled-passage`, `title: "Call to Worship"` |
| 19 | `type: bible-passage`, `title: "Sermon Passage"` | `type: reference-titled-passage`, `title: "Sermon Passage"` |

"Monthly Scripture" (row 3) stays as it is and shows as MONTHLY SCRIPTURE (FQ18 A).

### `config/layout.yaml` (after U3's code ships)

Delete the `sourceIndent` lines, change the `referenceRightIndent` comment, and add the two optional values when the developer wants them (they may be left out):

```yaml
# Gap between the right edge of the box and the reference line (for example "—Psalm 23")
# and the Spiritual Wisdom source line.
referenceRightIndent: 36

# Optional. Points from the inside of the box padding to the first word of each verse.
# The app uses this or the widest raised verse number plus one space, whichever is larger.
# verseTextStart: 30

# Optional. The smaller size for a hymn title that does not fit on one line.
# hymnTitleSmallSize: 32
```

The commented values are examples only; S2 and the first real hymns show what suits the template.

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
| Passages | BR2.1 to BR2.6 |
| Balancing | BR3.1, BR3.2 |
| Hymns | BR4.1 to BR4.7 |
| Text blocks | BR5.1 to BR5.6 |
| Titles | BR6.1 |
| Simple slides and dates | BR7.1 to BR7.7 |
| Configuration and failures | BR8.1 to BR8.3 |

## Sources

- [Q1] The documents' answers for U3, with changes 1.1 to 1.4, and the corrections at the summary confirmation (static titles across chapters, capitals for every title and the preset titles, and the kept "Sermon Passage" label).
- [Q2] to [Q16] The developer's answers on S2, `verseTextStart`, hymn lines, numbering, sentence boundaries, the source line, headers and backgrounds, with the follow-up answers FQ1 to FQ18 in the same file that refine them.
- [scope] Requirement, story and contract ids come from `requirements.md`, `stories.md` and `contract-summary.md`. The template slides were read from the developer's updated template (slide 15 `autoppt:offering` with `{Title}` and `{Text}`). The legacy rule for titled and reference-titled passages is from the legacy app's `SlideInputs.ini` (https://github.com/David-Jing/AutoPPTMaker/blob/main/AutoPPTMaker/SlideInputs.ini, a private repository).

## Assumptions & Open Questions

- [assumption] The reference-titled passage type uses the new layout kind and editor `reference-passage`, and keeps its row label in the preset row's existing `title` field, so the preset format does not change (FQ14 A asked for a row label, not how it is stored).
- [assumption] A nested numbered or bulleted list starts its indent at its parent item's text start, and the hanging indent of a numbered item is the width of the widest number in that list plus one tab (BR5.2). Google's default bullet indent is used for bullets.
- [assumption] The book name in a title and in a reference line is the one the reference line already uses in U2 (for example "Psalm" for one chapter of Psalms).
- [assumption] A hymn title that still does not fit on two lines is treated as a slide that cannot be measured (BR8.2); no third size is tried.
- [assumption] The hymn counter is measured first at the widest it can be for the likely slide count and confirmed after pagination (W2 step 3).
- [decided] The ESV "Psalm 119" stanza headings are already removed by U2's `EsvClient`; U3 does not handle headings.
- Open: S2's result, which W6 records during U3's Code Generation.
- Open: the values of `verseTextStart` and `hymnTitleSmallSize`, which the developer sets after S2 and the first real hymns (both are optional).
- Open: the U3 slide samples for the U1 recheck of the S1 values (U1 BR1.5) are the W6 PPT and the first real hymns and announcements.
