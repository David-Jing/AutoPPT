# Entities: u3-layout

Unit U3 (kind `library`) is the layout logic in `core`: the full `Paginator`, `PassageLayout`, `HymnLayout`, `TextBlockLayout`, `SimpleSlideLayout` and `ServiceDates` (unit-of-work.md U3; components.md). It keeps no data store. The entities below are the inputs it reads (the configuration values and the content of one row) and the plan it hands to `MakeSlidesRun`, which the Google adapter writes. Requirements are in `inception/requirements-analysis/requirements.md` (FR3.2, FR4, FR5, FR6, FR9, FR10, FR11, FR17.1). Decisions come from `functional-design-questions.md` (Q1 to Q16, FQ1 to FQ18, the three corrections at the summary confirmation, and the answers to review-01).

(Changed 2026-12-09, u3-layout functional-design, review-01: ChapterRun reference text (R-04 and Assumption 2), TextParagraph and PlannedParagraph list fields (R-05), the hymn title lines (R-02), and LayoutSettings `sourceIndent` timing.)

```yaml
entities:
  - name: LayoutSettings
    description: The layout values read from AutoPPTData layout.yaml (contract C7). One set for the whole template. No value has a fallback or default; each is required for the slide types it applies to, and a missing one stops Make slides (BR8.4; Changed 2026-12-12, u3-layout functional-design, Q38 C).
    attributes:
      - name: verseGap
        type: number (points)
        required: for passage and reference-passage types, and the sermon type's passage slides (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
        min: 0
        description: Space above each verse after the first and above the reference line (passages only since 2026-12-12, u3-layout functional-design, Q41 A).
      - name: blockGap
        type: number (points)
        required: for the hymn type
        min: 0
        description: Space between hymn blocks that share a slide (Q41 A; 12 today, the old verseGap value).
      - name: paragraphGap
        type: number (points)
        required: for text-blocks and quote types
        min: 0
        description: Space between text paragraphs and list items, and above the Spiritual Wisdom source line (Q41 A; 12 today).
      - name: hymnSplitFrom
        type: number (fraction of the line's characters)
        required: for the hymn type
        min: 0
        max: 1
        description: Start of the range in which a too-wide lyric line is split at punctuation (Q40 A; 0.4).
      - name: hymnSplitTo
        type: number (fraction of the line's characters)
        required: for the hymn type
        min: 0
        max: 1
        description: End of that range (Q40 A; 0.8); at least hymnSplitFrom.
      - name: safetyMargin
        type: number (points)
        required: for the kinds whose body text is paged (passage, reference-passage, sermon, hymn, text-blocks, quote) (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C; sermon: Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
        min: 0
        description: Taken off the box height before deciding what fits (S1; 0 today).
      - name: sideInset
        type: number (points)
        required: for the paged kinds and for every type whose title is measured, the types that need titleSmallScale (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C; Step 14 Q13)
        min: 0
        description: Slides' inner padding on each side of the box (S1; 7.2 today). No longer has a fallback (Q38 C).
      - name: referenceRightIndent
        type: number (points)
        required: for passage types (reference line) and the quote type (source line)
        min: 0
        description: The end indent of the passage reference line and of the Spiritual Wisdom source line (Q14 A, FQ5 A). No longer has a fallback (Q38 C).
      - name: verseTextStart
        type: number (points)
        required: for passage and reference-passage types, and the sermon type's passage slides (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
        min: 0
        description: Distance from the inside of the box padding to the first word of each verse (Q4 A). One value for every passage slide type (Q5 A). The verse start is max(this, the widest verse number in the row times verseNumberScale, plus one normal space) (Q6 B, FQ7 X; Changed 2026-12-19, u3-layout code-generation, Step 15 Q20); 0 gives the measured width alone (Q38 C).
      - name: verseNumberScale
        type: number
        required: for passage and reference-passage types, and the sermon type's passage slides (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
        min: above 0
        max: 1
        description: The width of a raised verse number as a fraction of its width at the body size, because Slides draws a superscript smaller than the body text. No fallback; 0.65 is a working value the developer tunes after S2 (Added 2026-12-19, u3-layout code-generation, Step 15 Q20).
      - name: emptyRoleText
        type: string
        required: for the schedule type
        description: The text for an empty role ("N/A" today). No longer has a fallback (Q38 C).
    constraints:
      - There is no small title size in layout.yaml: each slide type sets its own `titleSmallScale` in slide-types.yaml, because the {Title} sizes differ by slide (72, 45 and 40 pt in the template) (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13; titleSmallSize removed).
      - sourceIndent is not read by U3 (FQ5 A). AutoPPTData's layout.yaml keeps it until every user runs a U3 build, because the U2 build fails to load layout.yaml without it (review-01 answer, Changed 2026-12-09).

  - name: FontMetrics
    description: One entry of fonts.yaml metrics, for every font fonts.yaml maps (contract C7). Added 2026-12-12, u3-layout functional-design (Q38 C) so the measurement has no hidden fallback. Each value is required only where it is used (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C).
    attributes:
      - name: lineHeight
        type: number
        required: for every font fonts.yaml maps, by the kinds whose body text is paged (passage, reference-passage, sermon, hymn, text-blocks, quote) (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C; sermon: Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
        description: Line height as a multiple of the font size (S1; 1.23 today). No longer falls back to the measurement font's own.
      - name: widthScale
        type: number
        required: for every font fonts.yaml maps, by the paged kinds and by every type whose title is measured, the types that need titleSmallScale (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C; Step 14 Q13)
        description: Multiplies measured widths (S1; 1.0 today). No longer falls back to 1.0.

  - name: SlideType
    description: One entry of slide-types.yaml (contract C7). U3 reads its layout kind and default title. The layout rules key on layoutKind, never on the slide-type key, so a new type added in slide-types.yaml behaves like the others of its kind (Changed 2026-12-09, R-10).
    attributes:
      - name: key
        type: string
        required: true
        unique: true
      - name: tag
        type: string
        required: true
      - name: passageTag
        type: string
        required: for a type whose editor is sermon, and nowhere else
        description: The tag of the sermon type's reference-titled passage slides (autoppt:title-text 4); its tag is the Sermon Header slide (autoppt:title-text 13). The settings check checks it like tag (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3).
      - name: layoutKind
        type: enum
        required: true
        allowed_values: [passage, reference-passage, sermon, hymn, text-blocks, quote, header, static, schedule, title-only]
        description: sermon is the Sermon Header slide followed by the reference-titled passage slides, none when the passage field is empty (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3).
      - name: defaultTitle
        type: string
        required: false
      - name: titleMaxLength
        type: integer
        required: for every type with a {Title} (BR8.4, Q37)
        min: 1
        description: The most characters a title of this type may have, the hymn counter not counted, set so the widest capitals fit on 2 lines at the small size (titleSmallScale; Changed 2026-12-19, u3-layout code-generation, Step 14 Q13); the editors stop typing past it; the sermon type uses 120 for its sermon title (Q32 A, Q35 A; Added 2026-12-12, u3-layout functional-design; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: was the sermon-header type). A missing value stops Make slides with no slides made and "A setting is missing from the shared library. Ask the developer." (BR8.4, Q37, Q39).
      - name: titleSmallScale
        type: number
        required: for every type whose title is measured, which is every type with a {Title}; on the sermon type it is used only by the passage slides' reference titles, and the sermon title never uses it (Q35 A; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
        min: above 0
        max: 1
        description: The scale of the small size for a title written on 2 lines; the small size is the {Title} box's own template size times this value, rounded down to a whole point. Set by the developer per type; 0.8 to start for every type (72 pt gives 57, 45 gives 36, 40 gives 32). A value not above 0 or above 1 makes slide-types.yaml malformed; a missing value stops Make slides with no slides made and "A setting is missing from the shared library. Ask the developer." (BR8.4) (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13; replaces layout.yaml titleSmallSize, Q34 A and Q43 C).
    constraints:
      - reference-passage is new (FQ14 A). Its rows have no editable title; the preset row's title field holds the row label only (review-01 Assumption 1).
      - bible-passage, monthly-scripture (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5), bible-verse-memorization (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 13-14: it serves next week's row too; bible-verse-memorization-next-week was removed), chinese-monthly-scripture, announcements, supplications, catechism and spiritual-wisdom use autoppt:title-text 2; call-to-worship, and the sermon type's passage slides (its passageTag), use autoppt:title-text 4; prayer-of-confession alone uses autoppt:title-text 5 and is laid out like bible-passage; offering alone uses autoppt:offering; the sermon type's Sermon Header slide (its tag) alone uses autoppt:title-text 13; no type uses autoppt:title-text 3 (FQ12 A, FQ16 A; Changed 2026-12-19, u3-layout code-generation, Step 15 Q18 and Q19; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: catechism moved to 2, call-to-worship and the Sermon's passage slides to 4).

  - name: PassageRow
    description: One passage row of the service as U3 receives it, with its passages already fetched.
    attributes:
      - name: slideType
        type: reference
        references: SlideType.key
        required: true
      - name: title
        type: string
        required: false
        description: For layoutKind passage, the typed or default title as typed, which may be empty; it is never replaced by a reference (BR2.5). For reference-passage, the row label in the app only. Absent for the Opening Passage.
      - name: pieces
        type: list of PassagePiece
        required: true
        min: 1
    relationships:
      - to: PassagePiece
        cardinality: one-to-many
        direction: PassageRow has PassagePieces in field order

  - name: PassagePiece
    description: One part of the passage field between semicolons, sent as one ESV query (FR5.3).
    attributes:
      - name: canonicalReference
        type: string
        required: true
        description: The reference ESV returns for the piece, for example "John 3:16, 18".
      - name: continuous
        type: boolean
        required: true
        description: True when ESV parsed the piece as one range, so a verse the ESV omits (Matthew 18:11 and every other omitted verse) never makes it look gapped (Changed 2026-12-12, u3-layout functional-design, Q28; was the returned verses forming one unbroken run).
      - name: parsedRanges
        type: list of verse-id range (BBCCCVVV first and last)
        required: true
        min: 1
        description: ESV's parsed ranges for the piece, passed on in U2's Passage (Added 2026-12-12, u3-layout functional-design, Q28; a change to the U2-owned model).
      - name: chapters
        type: list of ChapterRun
        required: true
        min: 1
    relationships:
      - to: ChapterRun
        cardinality: one-to-many
        direction: PassagePiece is split into ChapterRuns at each new chapter (V7)

  - name: ChapterRun
    description: The verses of one piece that belong to one chapter. Every ChapterRun starts a new slide and is balanced on its own (V7, FR5.7).
    attributes:
      - name: book
        type: string
        required: true
        description: The book name as U2 already writes it in the reference line (for example "Psalm" for one chapter of Psalms).
      - name: chapter
        type: integer
        required: true
        min: 1
      - name: firstVerse
        type: integer
        required: true
        min: 1
      - name: lastVerse
        type: integer
        required: true
      - name: verses
        type: list of Verse
        required: true
        min: 1
      - name: referenceText
        type: string
        required: true
        description: The chapter's reference without the dash (BR2.7).
    constraints:
      - lastVerse is at least firstVerse.
      - referenceText is always the full chapter and verses (review-01 Assumption 2, Changed 2026-12-09) - a piece within one chapter that is not continuous keeps ESV's canonical reference unchanged ("John 3:16, 18"); a chapter with a gap in a piece that crosses chapters uses the list form ("Genesis 2:1-3, 5", Q26); otherwise "Book chapter:first-last" for a run of verses, also for a whole chapter ("Psalm 1:1-6"), and "Book chapter:verse" for one verse (R-04).
      - The reference line writes "—" plus referenceText, with an en dash between two verse numbers ("—Genesis 1:30–31", "—John 3:16–18"). A reference title writes referenceText with a hyphen ("GENESIS 1:1-31", FQ2 B), in capitals (FR4.5) (Q27).

  - name: Verse
    description: One verse, flattened into one paragraph (FR5.5).
    attributes:
      - name: chapter
        type: integer
        required: true
        min: 1
        description: Taken from the ESV verse id BBCCCVVV (Added 2026-12-12, u3-layout functional-design, Q28; a change to the U2-owned Verse).
      - name: number
        type: integer
        required: true
        min: 1
      - name: text
        type: text
        required: true

  - name: VerseStart
    description: Computed once per PassageRow. The point where every verse's first word and every continuation line start (Q6 B, FQ7 X).
    attributes:
      - name: widestNumberWidth
        type: number (points)
        required: true
        description: The width of the widest raised verse number in the whole row, plus one normal space at the body size, measured with the measurement font.
      - name: start
        type: number (points)
        required: true
        description: max(widestNumberWidth times verseNumberScale plus one space, verseTextStart); a verseTextStart of 0 gives the measured width alone (Changed 2026-12-12, u3-layout functional-design, Q38 C; Changed 2026-12-19, u3-layout code-generation, Step 15 Q20).

  - name: HymnRow
    description: One hymn row - the hymn's title and its blocks in file order, the sung order (FR6.6; Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).
    attributes:
      - name: title
        type: string
        required: true
      - name: titleLines
        type: integer
        required: true
        min: 1
        max: 2
        description: 1 or 2, decided before the slides are laid out (BR4.5, BR6.2; Changed 2026-12-12, u3-layout functional-design, Q30, replacing Q25).
      - name: blocks
        type: list of HymnBlock
        required: true
        min: 1
        description: Each block as written, in file order, a repeat written out again where it is sung; nothing is collapsed or merged (FQ4 A; Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).

  - name: HymnBlock
    attributes:
      - name: lines
        type: list of text
        required: true
        min: 1

  - name: BackgroundPool
    description: The template slides tagged autoppt:hymn-background, and the ones already used in this run.
    attributes:
      - name: available
        type: list of slide id
        required: true
      - name: usedThisRun
        type: list of slide id
        required: true
    constraints:
      - Empty at the start of every run, so each run picks again (Q16 A).

  - name: TextItem
    description: One announcement, supplication, catechism body or quote, parsed from CommonMark (FR9.2). Each item of an Announcements or Supplications row is its own TextItem, with the row's title; it starts on a new slide and never shares a slide with another item (BR5.7). A Catechism or Spiritual Wisdom row is one TextItem (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5).
    attributes:
      - name: title
        type: string
        required: true
      - name: paragraphs
        type: list of TextParagraph
        required: true
      - name: sourceLine
        type: string
        required: false
        description: Spiritual Wisdom only (FR9.5).

  - name: TextParagraph
    attributes:
      - name: kind
        type: enum
        required: true
        allowed_values: [plain, bullet, numbered]
      - name: level
        type: integer
        required: true
        default: 0
        min: 0
        description: The list nesting level (FQ13 A).
      - name: listId
        type: identifier
        required: false
        description: Which list the item belongs to; items of one CommonMark list share it, a nested list has its own (Added 2026-12-09, R-05).
      - name: writtenNumber
        type: integer
        required: false
        description: For numbered items, the number the user wrote before the item (Added 2026-12-09, R-05).
      - name: shownNumber
        type: integer
        required: false
        description: For numbered items, the number shown (BR5.2).
      - name: runs
        type: list of styled text (bold, italic, link)
        required: true

  - name: PlannedSlide
    description: One slide of the plan U3 hands to MakeSlidesRun (contract C4 plan shape owned by U2). The layouts return it as C4's PlannedSlide record with StyledRanges; this entry and PlannedParagraph describe the same plan field by field, mapped in "How the plan maps to contract C4" below (Changed 2026-12-12, u3-layout nfr-design, review-01 Minor 3).
    attributes:
      - name: templateTag
        type: string
        required: true
      - name: title
        type: string
        required: false
        description: Always in capitals when present (FR4.5). May be empty for a passage row whose title was cleared.
      - name: titleSize
        type: number (points)
        required: false
        description: Set only when a title, on any slide type, is written on 2 lines, at the small size, the {Title} box's template size times the type's titleSmallScale, rounded down (BR6.2; Changed 2026-12-12, Q30, Q34 A; Changed 2026-12-19, u3-layout code-generation, Step 14 Q13).
      - name: textBoxTopShift
        type: number (points)
        required: false
        default: 0
        description: Hymn slides only. One title line height, at the size the title is written in, when the hymn title is on 2 lines; otherwise 0. Its bottom stays put. Other slide types never move {Text}. The hymn slide's {Title} box must be top-anchored, which Check template (U6) confirms (FQ8 A, Q46; Changed 2026-12-12, u3-layout functional-design, Q30).
      - name: paragraphs
        type: list of PlannedParagraph
        required: true
      - name: background
        type: slide id
        required: false
        description: Hymn slides only.
      - name: speakerNote
        type: string
        required: false
        description: Chinese Monthly Scripture reminder only (FR11.2).

  - name: PlannedParagraph
    attributes:
      - name: text
        type: text
        required: true
      - name: spaceAbove
        type: number (points)
        required: false
      - name: alignment
        type: enum
        allowed_values: [start, end]
        default: start
      - name: indentStart
        type: number (points)
        required: false
      - name: indentFirstLine
        type: number (points)
        required: false
      - name: indentEnd
        type: number (points)
        required: false
      - name: superscriptRanges
        type: list of character range
        required: false
      - name: styleRuns
        type: list of styled range (bold, italic, link)
        required: false
      - name: bullet
        type: boolean
        default: false
      - name: level
        type: integer
        default: 0
        min: 0
        description: The list nesting level of a bullet or numbered paragraph (Added 2026-12-09, R-05).

  - name: ServiceDate
    description: The coming Sunday and the dates derived from it (FR3.2, FR10.2).
    attributes:
      - name: serviceDate
        type: date
        required: true
      - name: nextWeekDate
        type: date
        required: true
      - name: headerText
        type: string
        required: true
        description: "September 27th, 2026" with the ordinal ending raised (FR4.3).
```

## Summary

- **Configuration:** `LayoutSettings` gains `verseTextStart` and `verseNumberScale` (Changed 2026-12-19, u3-layout code-generation, Step 15 Q20); `SlideType` gains `titleMaxLength` and `titleSmallScale` (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13; was `LayoutSettings.titleSmallSize`). No layout or font setting has a fallback: each is required for the slide types it applies to (Q38 C). U3 does not read `sourceIndent`, which AutoPPTData keeps until every user runs a U3 build. `SlideType` gains the `reference-passage` layout kind, and the rules key on the layout kind. `SlideType` later gains the `sermon` layout kind and `passageTag` (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3).
- **Passages:** a `PassageRow` has pieces, each piece is split into `ChapterRun`s, and each `ChapterRun` holds `Verse`s. A `ChapterRun`'s `referenceText` always gives the full chapter and verses, or ESV's own reference for a piece that is not continuous. It is used in the reference line, or as the slide title for a reference-titled row and for the Sermon's passage slides (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). One `VerseStart` per row lines up every verse.
- **Hymns:** a `HymnRow` holds its blocks as written, in file order (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6), and its number of title lines (1 or 2), decided before layout. The `BackgroundPool` starts empty on every run.
- **Text:** a `TextItem` holds plain, bullet and numbered `TextParagraph`s with their list, nesting level, written number and shown number.
- **Output:** `PlannedSlide` and `PlannedParagraph` are what U3 hands on. The title is always in capitals and at most 2 lines.
- **U2 model change (2026-12-12):** U2's `Verse` gains its chapter, from the ESV verse id, and `Passage` carries ESV's parsed ranges (Q28).
- **Dates:** `ServiceDate` gives the service date, next week's date and the header text.

## How the plan maps to contract C4

(Added 2026-12-12, u3-layout nfr-design, review-01 Minor 3; U3 NFR Design Q5 A, Q8 A, Q9 A.) The layouts return contract C4's `PlannedSlide` record, with the paragraph formatting carried as `StyledRange`s whose `Style` values are contract C5's. `PlannedSlide` and `PlannedParagraph` above are the same plan described field by field, and map to it as below. Offsets in a `StyledRange` count characters of the `{Text}` replacement, paragraph breaks and leading tabs included.

| Entity field | C4 / C5 |
|---|---|
| `PlannedSlide.templateTag` | `templateTag` |
| `PlannedSlide.title` | `replacements["{Title}"]` |
| `PlannedSlide.titleSize` | `titleSize` (empty when not set) |
| `PlannedSlide.textBoxTopShift` | `textBoxTopShift` (0 when not set) |
| `PlannedSlide.paragraphs` | `replacements["{Text}"]`: the paragraphs' texts joined with a paragraph break, and each paragraph's formatting as `StyledRange`s on `{Text}`. The other placeholders a slide type fills (`{Date}`, the schedule roles) are further `replacements` entries |
| `PlannedSlide.background` | `backgroundIndex`: the index within the hymn background pool, as `TemplateInfo.hymnBackgrounds` lists it, not a slide id |
| `PlannedSlide.speakerNote` | `notes` (empty when not set); written after `clearNotes` (Q8 A) |
| `PlannedParagraph.text` | that paragraph's part of `{Text}`; a bullet paragraph starts with one tab per `level` (Q9 A) |
| `PlannedParagraph.spaceAbove` | `SpaceAbove(points)` |
| `PlannedParagraph.alignment: end` with `indentEnd` | `AlignEnd(indentEnd)`; `alignment: start` adds no style |
| `PlannedParagraph.indentStart`, `indentFirstLine` (not a bullet) | `HangingIndent(start, firstLine)`, with a tab after a written number (BR5.2) |
| `PlannedParagraph.superscriptRanges` | one `Superscript` range each |
| `PlannedParagraph.styleRuns` | `Bold`, `Italic` or `Link(url)` ranges |
| `PlannedParagraph.bullet: true` with `level`, `indentStart`, `indentFirstLine` | the leading tabs, and `BulletList` with that `level` and indent (BR5.3) |
| `PlannedParagraph.level` on a numbered paragraph | no style of its own: the number is plain text and the level only changes the `HangingIndent` U3 computes |
