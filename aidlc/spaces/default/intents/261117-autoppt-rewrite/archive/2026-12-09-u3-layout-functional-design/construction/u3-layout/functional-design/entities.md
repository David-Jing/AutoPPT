# Entities: u3-layout

Unit U3 (kind `library`) is the layout logic in `core`: the full `Paginator`, `PassageLayout`, `HymnLayout`, `TextBlockLayout`, `SimpleSlideLayout` and `ServiceDates` (unit-of-work.md U3; components.md). It keeps no data store. The entities below are the inputs it reads (the configuration values and the content of one row) and the plan it hands to `MakeSlidesRun`, which the Google adapter writes. Requirements are in `inception/requirements-analysis/requirements.md` (FR3.2, FR4, FR5, FR6, FR9, FR10, FR11, FR17.1). Decisions come from `functional-design-questions.md` (Q1 to Q16, FQ1 to FQ18 and the three corrections at the summary confirmation).

```yaml
entities:
  - name: LayoutSettings
    description: The layout values read from AutoPPTData layout.yaml (contract C7). One set for the whole template.
    attributes:
      - name: verseGap
        type: number (points)
        required: true
        min: 0
        description: Space above each verse after the first, above the reference line, between hymn blocks and between text paragraphs.
      - name: safetyMargin
        type: number (points)
        required: true
        min: 0
        description: Taken off the box height before deciding what fits (S1; 0 today).
      - name: sideInset
        type: number (points)
        required: false
        default: 7.2
        min: 0
        description: Slides' inner padding on each side of the box (S1).
      - name: referenceRightIndent
        type: number (points)
        required: false
        default: 18
        min: 0
        description: The end indent of the passage reference line and of the Spiritual Wisdom source line (Q14 A, FQ5 A).
      - name: verseTextStart
        type: number (points)
        required: false
        min: 0
        description: Distance from the inside of the box padding to the first word of each verse (Q4 A). One value for every passage slide type (Q5 A). Absent means only the measured number width is used (Q6 B, FQ7 X).
      - name: hymnTitleSmallSize
        type: number (points)
        required: false
        min: 1
        description: The smaller font size for a hymn title that does not fit on one line (Q11 A). Absent means no smaller size (FQ8 A).
      - name: emptyRoleText
        type: string
        required: false
        default: "N/A"
    constraints:
      - sourceIndent is no longer read (FQ5 A). The U2 build still requires it, so AutoPPTData keeps it until U3's code ships.

  - name: SlideType
    description: One entry of slide-types.yaml (contract C7). U3 reads its layout kind and default title.
    attributes:
      - name: key
        type: string
        required: true
        unique: true
      - name: tag
        type: string
        required: true
      - name: layoutKind
        type: enum
        required: true
        allowed_values: [passage, reference-passage, hymn, text-blocks, quote, header, static, schedule, title-only]
      - name: defaultTitle
        type: string
        required: false
    constraints:
      - reference-passage is new (FQ14 A). The keys bible-passage, reference-titled-passage and chinese-monthly-scripture use autoppt:title-text 2; sermon-header alone uses autoppt:title-text 13 (FQ12 A, FQ16 A).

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
        description: The typed or preset title. Shown on every slide for layoutKind passage with a title (bible-passage, offering). The row label only for reference-passage (FQ14 A). Absent for opening-passage.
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
      - name: coversWholeChapter
        type: boolean
        required: true
      - name: verses
        type: list of Verse
        required: true
        min: 1
    constraints:
      - lastVerse is at least firstVerse.
      - The reference line text is "—Book chapter" when coversWholeChapter, otherwise "—Book chapter:first–last" with an en dash, or "—Book chapter:verse" for one verse (FR5.9).
      - The title text, for a reference-passage row only, is "Book chapter:first-last" with a hyphen, or "Book chapter:verse" for one verse, also for a whole chapter (FQ2 B), written in capitals (FR4.5).

  - name: Verse
    description: One verse, flattened into one paragraph (FR5.5).
    attributes:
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
        description: max(widestNumberWidth, verseTextStart), or widestNumberWidth alone when verseTextStart is absent.
      - name: method
        type: enum
        required: true
        allowed_values: [tab, measured-spacing]
        default: tab
        description: tab until S2 fails; measured-spacing is the S2 fallback (Q8 A).

  - name: HymnRow
    description: One hymn row: the hymn's title and its blocks in arrangement order (FR6.6).
    attributes:
      - name: title
        type: string
        required: true
      - name: blocks
        type: list of HymnBlock
        required: true
        min: 1
        description: Each block as written, in arrangement order, repeats included; nothing is collapsed or merged (FQ4 A).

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
    description: One announcement, supplication, catechism body or quote, parsed from CommonMark (FR9.2).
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
      - name: shownNumber
        type: integer
        required: false
        description: For numbered paragraphs, the number shown (BR5.2).
      - name: runs
        type: list of styled text (bold, italic, link)
        required: true

  - name: PlannedSlide
    description: One slide of the plan U3 hands to MakeSlidesRun (contract C5 plan shape owned by U2).
    attributes:
      - name: templateTag
        type: string
        required: true
      - name: title
        type: string
        required: false
        description: Always in capitals when present (FR4.5).
      - name: titleSize
        type: number (points)
        required: false
        description: Set only when a hymn title uses hymnTitleSmallSize.
      - name: textBoxTopShift
        type: number (points)
        required: false
        default: 0
        description: How far the top of {Text} moves down for a wrapped hymn title; its bottom stays put (FQ8 A).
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

- **Configuration:** `LayoutSettings` gains the optional `verseTextStart` and `hymnTitleSmallSize`, and drops `sourceIndent`. `SlideType` gains the `reference-passage` layout kind.
- **Passages:** a `PassageRow` has pieces, each piece is split into `ChapterRun`s, and each `ChapterRun` holds `Verse`s. A `ChapterRun` gives the reference line text, or the slide title for a reference-titled row. One `VerseStart` per row lines up every verse.
- **Hymns:** a `HymnRow` holds its blocks as written, in arrangement order. The `BackgroundPool` starts empty on every run.
- **Text:** a `TextItem` holds plain, bullet and numbered `TextParagraph`s with their nesting level and shown number.
- **Output:** `PlannedSlide` and `PlannedParagraph` are what U3 hands on. The title is always in capitals.
- **Dates:** `ServiceDate` gives the service date, next week's date and the header text.
