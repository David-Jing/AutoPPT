# Rules: u3-layout

The layout rules U3 builds in `core` (unit-of-work.md U3). Each rule names its source in `inception/requirements-analysis/requirements.md` and the answer in `functional-design-questions.md` that settled it. Group 1 is spike S2 and the verse start, 2 passages, 3 balancing, 4 hymns, 5 text blocks, 6 titles, 7 simple slides and dates, 8 configuration and failures. The rules key on a slide type's `layoutKind` (passage, reference-passage, hymn and so on), never on its key, so a type added to `slide-types.yaml` follows the rules of its kind (Changed 2026-12-09, u3-layout functional-design, review-01 R-10).

```yaml
rules:
  - id: BR1.1
    statement: Spike S2 is run as the first real Make slides run after U3 builds the real hanging indent, and the developer judges the PPT.
    category: policy
    applies_to: VerseStart
    trigger: U3's passage layout with the tab method is built.
    logic: IF the hanging indent with a tab after the raised number is built THEN the developer makes a real PPT with a long passage holding 1-, 2- and 3-digit verse numbers (for example verses 9, 10 and 100) and a verse that wraps, and one numbered list with a wrapped item and the numbers 9 and 10; S2 passes IF the first word of every verse and every continuation line start at the same place, and the first word of every list item and its wrapped lines line up, in Google Slides, judged by eye. The result and the method are recorded with U3. (Changed 2026-12-09, u3-layout functional-design, review-01 R-03: the numbered list added.)
    violation: U3's Code Generation is not complete without the recorded S2 result.
    source: FR17.1, FR5.8, FR9.6 (Q2 C, Q3 A, FQ6 A, review-01 R-03)

  - id: BR1.2
    statement: There is no spacing fallback; if S2 fails, it is recorded as a fail and U3's Code Generation waits for the developer's decision.
    category: policy
    applies_to: VerseStart, TextParagraph
    trigger: S2 fails.
    logic: IF S2 fails THEN the record says status fail and the PPT used, and U3's Code Generation does not complete until the developer decides what to do. No normal or superscript spaces, manual line breaks or padding are ever written in place of Google's hanging indent (Q50; Changed 2026-12-12, u3-layout functional-design: the measured-spacing fallback of Q8 A is removed).
    violation: Spaces or line breaks are inserted to line up text, or Code Generation completes after a failed S2.
    source: FR17.1, FR5.8, FR9.6 (Q8, review-01 R-09, Q50)

  - id: BR1.3
    statement: Every verse of a row starts its text at the same point, the larger of verseTextStart and the widest verse number in the row times verseNumberScale, plus verseNumberGap normal spaces when every verse number in the row has 1 or 2 digits, or wideVerseNumberGap spaces when any has 3 (Changed 2026-12-19, u3-layout code-generation, Step 15 Q20. Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33, it was one normal space).
    category: calculation
    applies_to: VerseStart
    trigger: A passage row is laid out.
    logic: The app measures every verse number of the whole row (all pieces and chapters) at the body size, takes the widest, multiplies it by verseNumberScale (layout.yaml, the width of a raised number as a fraction of its width at the body size, because Slides draws a superscript smaller), and adds N normal spaces at the body size, N being layout.yaml's verseNumberGap (2) when every verse number of the row has 1 or 2 digits, or its wideVerseNumberGap (1) when any has 3. Both are required for every type that lays out passages, with no fallback; the one a row needs, when missing, means it cannot be measured (BR8.1). start = max(that width times the font's widthScale, verseTextStart) (Changed 2026-12-19, u3-layout code-generation, Step 15 Q20. Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33, N was always 1). A verse's later lines and a split part hang at start. Numbered list items are not raised and keep BR5.2's measurement at the body size. start is measured from the inside of the box padding and written unchanged as indentStart.
    violation: First words do not line up between verses 9 and 10, or a number overlaps its first word.
    source: FR5.8 (Q4 A, Q5 A, Q6 B, FQ7 X)

  - id: BR1.4
    statement: A verse paragraph has a hanging indent at the verse start, and every line after the first, including the part of a split verse on the next slide, starts there.
    category: constraint
    applies_to: PlannedParagraph
    trigger: A verse paragraph is planned.
    logic: indentStart = start, indentFirstLine = 0, the paragraph text is the number, a tab, then the verse text; the number range is superscript. The continuation of a verse split across slides keeps indentStart = start with no number. Lines are measured against the box width minus 2 x sideInset minus start. Only Google's hanging indent lines up the continuation lines: nothing inserts manual line breaks or padding; the app measures word widths only to estimate where each line wraps, so the paginator knows how many lines each paragraph takes (Q50; Changed 2026-12-12, u3-layout functional-design).
    violation: Continuation lines start at the box edge or text overflows the box.
    source: FR5.8, FR5.6 (Q7 A)

  - id: BR2.1
    statement: Each verse is one flattened paragraph, with verseGap above each verse after the first, and above the reference line unless a blank line fits there.
    category: constraint
    applies_to: Verse
    trigger: A passage is laid out.
    logic: Poetry line breaks are replaced by spaces; IF a verse is not the first on its slide THEN spaceAbove = verseGap. The chapter's reference line (BR2.4) is paginated with verseGap above it, as before; then, on the slide where it lands, IF that slide's height with one blank line in place of the verseGap above the reference still fits the box (lines times line height, plus the gaps, minus verseGap, plus one line, at most the capacity) THEN an empty paragraph goes before the reference and neither has space above, ELSE the reference keeps spaceAbove = verseGap. This never adds a slide or moves a verse (Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33).
    violation: Psalm lines show their poetry breaks.
    source: FR5.5

  - id: BR2.2
    statement: A verse that does not fit starts the next slide, and only a verse taller than a whole slide is split, at a line boundary; the one exception is a chapter's last verse that does not fit on an empty slide with the reference line (BR3.2) (Changed 2026-12-19, u3-layout code-generation, Step 5 Q4).
    category: constraint
    applies_to: ChapterRun
    trigger: A verse does not fit in the space left on a slide.
    logic: IF the verse fits on an empty slide THEN it moves whole to the next slide; ELSE it is split after the last line that fits, and the rest continues on the next slide under BR1.4. Exception: IF the chapter's last verse and its reference line do not fit together on an empty slide THEN the verse is split at a line first, its last part being as many of its last lines as fit on one slide with the reference line (gap included); the continuation part has no verse number, as for any split verse (Changed 2026-12-19, u3-layout code-generation, Step 5 Q4).
    violation: A verse is broken across slides when it would have fitted whole, other than the last verse of the exception.
    source: FR5.6 (Code Generation Step 5 Q4, 2026-12-19)

  - id: BR2.3
    statement: Every piece of the passage field and every new chapter starts a new slide.
    category: constraint
    applies_to: PassagePiece
    trigger: A piece or a chapter begins.
    logic: The row is split at each semicolon into pieces, and each piece at each change of chapter into ChapterRuns; each ChapterRun starts on a new slide and is balanced on its own.
    violation: Two chapters share a slide.
    source: FR5.3, FR5.9

  - id: BR2.4
    statement: A Bible Passage, Opening Passage or Offering row ends each chapter with its reference line, aligned to the right and kept referenceRightIndent from the right edge.
    category: constraint
    applies_to: ChapterRun
    trigger: The last slide of a ChapterRun of a passage or opening or offering row.
    logic: The last paragraph of the ChapterRun's last slide is "—" plus the ChapterRun's referenceText (BR2.7), with spaceAbove = verseGap, alignment end and indentEnd = referenceRightIndent. The line is part of the space the paginator checks and counts in the last slide's line count when slides are balanced; it is attached to the chapter's last verse, is never cut from it and never starts a slide on its own; when the two do not fit together on an empty slide, the verse is split first as BR2.2's exception says (Changed 2026-12-19, u3-layout code-generation, Step 5 Q4).
    violation: The reference is missing, on the wrong slide, or overflows.
    source: FR5.1, FR5.9, FR5.12

  - id: BR2.5
    statement: A row with a typed or default title shows that same title on every slide, whatever chapters the passage covers.
    category: constraint
    applies_to: PassageRow
    trigger: A row of layoutKind passage that has a {Title} placeholder (bible-passage, offering) is laid out.
    logic: Every slide of the row gets the row's title as typed (Offering default "Offering"); it is never replaced by a reference. A title the user cleared is written empty on every slide (Changed 2026-12-09, u3-layout functional-design, review-01 R-10). The Opening Passage has no title.
    violation: A static title changes between chapters.
    source: FR5.2, FR5.12, FR5.1 (summary correction 1, FQ15 A, FQ18 A)

  - id: BR2.6
    statement: A reference-titled passage row titles each chapter's slides with that chapter's reference and has no reference line.
    category: constraint
    applies_to: ChapterRun
    trigger: A row of layoutKind reference-passage (Call to Worship) is laid out, or the passage slides of a row of layoutKind sermon (the Sermon), on the type's passageTag (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3).
    logic: The title of every slide of a ChapterRun is the ChapterRun's referenceText (BR2.7) in capitals, with a hyphen in a range ("GENESIS 1:1-31", "JOHN 3:16, 18"); no reference paragraph is written. A reference-passage row has no editable title; the preset row's title is the row label in the app only (review-01 Assumption 1). A Sermon row's title is the sermon title on its Sermon Header slide only (BR7.2); a Sermon row with an empty passage field has no passage slides (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3).
    violation: Call to Worship shows its label as the slide title or ends with a reference line.
    source: FR5.2, FR5.9 (FQ2 B, FQ11 X, FQ14 A, review-01 R-04; Changed 2026-12-09, u3-layout functional-design)

  - id: BR2.7
    statement: A chapter's reference always gives the full chapter and verses; a piece that is not one continuous range keeps ESV's own reference.
    category: calculation
    applies_to: ChapterRun
    trigger: The reference line or reference title of a ChapterRun is written.
    logic: Each ChapterRun is referenced on its own. Its chapter comes from each verse's chapter, taken from the ESV verse id (BBCCCVVV), and continuity from ESV's parsed ranges, never from gaps in the returned verse numbers, so no verse the ESV omits (Matthew 18:11, Acts 8:37 and every other one; verified by the developer, who found that a request for "Matthew 18:11" returns 18:10 and 18:12) makes a piece look gapped. A request whose parsed range holds no returned verse is BR2.8 (Q28; Changed 2026-12-12, u3-layout functional-design). IF the piece lies within one chapter AND ESV parsed it as more than one range THEN referenceText = the canonical reference ESV returned, unchanged ("John 3:16, 18"; verses 16 and 18 may share a slide); ELSE IF the parsed ranges that fall in this chapter are more than one (a piece that crosses chapters with a gap in this chapter) THEN referenceText = book chapter: followed by the list form of those ranges clipped to the chapter, each range first-last (or one verse) and ranges joined by ", " ("Genesis 1:30-2:3, 5" gives "Genesis 1:30-31" and "Genesis 2:1-3, 5"); "Matthew 18" is one parsed range and gives "Matthew 18:1-35"; ELSE IF its one range clipped to the chapter covers more than one verse THEN book chapter:first-last of that range, also for a whole chapter ("Psalm 1:1-6" for "Psalm 1"); ELSE book chapter:verse ("John 3:16"). The book name is the one U2 already writes. Every dash between two verse numbers is an en dash in the reference line ("—Genesis 1:30–31", "—John 3:16–18", "—Genesis 2:1–3, 5") and a hyphen in a reference title ("GENESIS 1:1-31") (FQ2 B; Changed 2026-12-09, u3-layout functional-design, Q26 and Q27).
    violation: "John 3:16, 18" is shown as "John 3:16-18", or a whole chapter is shown as "Psalm 1".
    source: FR5.2, FR5.9 (Added 2026-12-09, u3-layout functional-design, review-01 R-04 and Assumption 2, Q26, Q27)

  - id: BR2.8
    statement: A piece whose verses the ESV all omits stops its row with a plain reason, and no PPT is made until it is fixed.
    category: validation
    applies_to: PassagePiece
    trigger: A piece is fetched and none of the verse ids ESV returns lies inside the range ESV parsed (ESV returns the neighbours instead, for example 18:10 and 18:12 for "Matthew 18:11").
    logic: The row is Problem with "The ESV leaves out '<the reference as typed>'. Choose another verse." and the all-or-nothing rule applies, as for a reference not found (FR5.10). The neighbours are never laid out. This holds for every verse the ESV omits.
    violation: Neighbouring verses are put on a slide under a reference the operator did not ask for.
    source: FR5.10 (Q36 A; Added 2026-12-12, u3-layout functional-design)

  - id: BR2.9
    statement: A piece whose verses run from one book into the next stops its row with a plain reason, and no PPT is made until it is fixed.
    category: validation
    applies_to: PassagePiece
    trigger: A piece is fetched and the ranges ESV parsed it as do not all lie in one book (the book part of the verse ids BBCCCVVV differs), for example "Genesis 50-Exodus 1". No other ESV call is made.
    logic: The row is Problem with "A passage can't run from one book into the next. Split it with ';' (for example 'Genesis 50; Exodus 1')." and the all-or-nothing rule applies, as for a reference not found (FR5.10). This check runs before BR2.8, so such a piece never shows "The ESV leaves out". Pieces split with ";" across books are each in one book and are laid out as usual.
    violation: A passage across books is reported as verses the ESV leaves out, or its slides name every chapter with the first book.
    source: FR5.10 (Added 2026-12-19, u3-layout code-generation, review-01 Q22)

  - id: BR3.1
    statement: The paginator uses the fewest slides that fit, filling them in order first.
    category: calculation
    applies_to: ChapterRun, HymnRow, TextItem
    trigger: Content that needs more than one slide is laid out.
    logic: Units (whole verses, whole hymn blocks, whole paragraphs; Changed 2026-12-19, u3-layout code-generation, Step 9 Q7) are placed in order on a slide until the next does not fit, then a new slide starts; the result fixes the slide count, which balancing never raises. In a text-blocks row, each item is paginated on its own and starts a new slide, so the fewest slides are counted per item, never across items (BR5.7; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5).
    violation: More slides than needed.
    source: FR5.7, FR6.2, FR9.3

  - id: BR3.2
    statement: Balancing chooses, among every way to cut the units in order into the slide count BR3.1 fixed, where every slide fits, the one with the smallest sum of squared line counts, aiming for at most 2 lines (Changed 2026-12-19, u3-layout code-generation, Step 5 Q3).
    category: calculation
    applies_to: ChapterRun, HymnRow, TextItem
    trigger: BR3.1 produced two or more slides.
    logic: Over the units in order (whole units only; a unit taller than an empty slide is split at its caller's rule first), a dynamic-programming pass finds the best cost of the first j units on k slides, where a slide fits when its lines and the gaps between its units fit the box height, as the fill checks, and the cost is the sum of squared line counts. The pass returns the split with the smallest cost on BR3.1's slide count; on a tie the earlier slides are the fuller ones (22 lines on 3 slides give 8, 7, 7, not 7, 7, 8). Each chapter, hymn and text item is balanced on its own. 14 lines with room for 10 give 7 + 7; 21 one-line units with room for 8 give 7, 7, 7. There is never a cut between a keep-with-previous unit (the reference line, the Spiritual Wisdom source line) and the unit before it, in every case, so it counts in the last slide's lines, never leaves the last slide and never starts a slide on its own. When it and the unit before it do not fit together on an empty slide, the unit before it is split at a line before the fill: its last part takes as many of its last lines as fit on one slide with the keep-with-previous unit (gap included), and the rest stays before it as its own unit (split further at a line if it is still taller than a slide). The parts are units for the fill and for this pass, and the continuation part carries no verse number (Changed 2026-12-19, u3-layout code-generation, Step 5 Q4). Only when not one line fits beside the keep-with-previous unit on a slide does it go alone on the next slide, with no error (Changed 2026-12-19, u3-layout code-generation, Step 5 Q5).
    violation: Another valid split into the same number of slides has a smaller sum of squared line counts, or the tie goes to a later slide (a test checks every valid split of small rows by brute force) (Changed 2026-12-19, u3-layout code-generation, Step 5 Q3).
    source: FR5.7, FR6.2, FR9.3, FR12.7 (Q1.2, FQ3 B; superseded by Code Generation Step 5 Q3, 2026-12-19; Step 5 Q4, 2026-12-19)

  - id: BR4.1
    statement: Hymn blocks on one slide are separated by blockGap (Changed 2026-12-12, u3-layout functional-design, Q41 A); a block that does not fit moves on, and a block taller than a slide is split evenly.
    category: constraint
    applies_to: HymnBlock
    trigger: A hymn is laid out.
    logic: IF a block fits on an empty slide THEN it moves whole; ELSE it is split into the fewest parts that fit, with line counts differing by at most one.
    violation: A block is broken when it would have fitted whole, or split unevenly.
    source: FR6.1

  - id: BR4.2
    statement: Only a lyric line too wide for the box is split, at punctuation between hymnSplitFrom and hymnSplitTo of its length (0.4 and 0.8 today; Changed 2026-12-12, u3-layout functional-design, Q40 A), otherwise at the space nearest the middle.
    category: calculation
    applies_to: HymnBlock
    trigger: A lyric line is measured.
    logic: IF the line fits the box width THEN it stays whole; ELSE split after the last comma, semicolon, exclamation mark or full stop whose position is between hymnSplitFrom and hymnSplitTo of the line's characters, ELSE at the space nearest the middle; repeat on each part until every part fits; a single word too wide is broken at a character boundary (BR5.6).
    violation: Text soft-wraps on the slide, or a line that fits is split.
    source: FR6.2 (Q9 A)

  - id: BR4.3
    statement: Hymn blocks are shown as written, in file order, with no repeat collapse and no merging (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).
    category: constraint
    applies_to: HymnRow
    trigger: A hymn is laid out.
    logic: The blocks follow file order, which is the sung order; the file has no block headers and no arrangement, and blocks are separated by one or more blank lines; a chorus written three times is shown three times; no "(x2)" is added and no blocks are joined (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).
    violation: The PPT differs from what the user wrote.
    source: FR6.3, FR6.6 (Q1.3, Q10 X, FQ4 A; Code Generation Step 8 Q6, 2026-12-19)

  - id: BR4.4
    statement: A hymn of two or more slides shows "TITLE (n/N)" on every slide; a one-slide hymn shows the bare title.
    category: calculation
    applies_to: PlannedSlide
    trigger: A hymn's slides are known.
    logic: N = the hymn's slide count; slide n gets "TITLE (n/N)" in capitals; IF N = 1 THEN the title has no counter.
    violation: "(1/1)" or a wrong counter.
    source: FR6.4

  - id: BR4.5
    statement: A hymn's title size and lines are decided once, before its slides are laid out, by measuring the title with the counter "(9/9)"; a title on 2 lines moves the top of {Text} down by one title line.
    category: calculation
    applies_to: HymnRow, PlannedSlide
    trigger: A hymn row is laid out, before pagination.
    logic: The app measures the title in capitals followed by " (9/9)" against the {Title} box, whatever the hymn's slide count turns out to be, and applies BR6.2 - IF it fits on one line at the template size THEN titleLines = 1 at the template size; ELSE titleLines = 2 at the small size, the {Title} box's own template size times the hymn type's titleSmallScale, rounded down to a whole point (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13). IF titleLines = 2 THEN textBoxTopShift = one title line height at the size the title is written in; the {Text} box's bottom stays where it is. The slides are then laid out once against that box, with no second measuring. Every slide of one hymn uses the same treatment. A hymn of 10 or more slides has a wider counter than measured and may run slightly wider; this is accepted (Q22). Hymns are the only slide type whose {Text} moves (Q30). The hymn slide's {Title} box must be top-anchored, so a second title line grows downward; Check template (U6) confirms it (Q46). A cut title keeps its counter after the "…" (BR6.2, Q45).
    violation: The title overlaps the lyrics, is cut off, or another slide type's {Text} moves.
    source: FR6.4 (Q11 A, FQ8 A, Q22, Q30; Changed 2026-12-12, u3-layout functional-design: titles are at most 2 lines, replacing Q25)

  - id: BR4.6
    statement: Each hymn gets one random background shared by its slides, with no repeat in the run until the pool is used up; each run picks again.
    category: policy
    applies_to: BackgroundPool
    trigger: A hymn is laid out.
    logic: Pick at random from available minus usedThisRun; IF none is left THEN clear usedThisRun and pick from the full pool. The pool starts empty in every run, including Try again. IF the template has no hymn background slide at all THEN the hymn row cannot be made and is handled by BR8.2; Check template reports the missing background (FR13.4) (Changed 2026-12-09, u3-layout functional-design, review-01 R-10).
    violation: Two hymns share a background while unused ones remain.
    source: FR6.5 (Q16 A)

  - id: BR4.7
    statement: No CCLI number, copyright line, song credit or credits slide is added.
    category: constraint
    applies_to: HymnRow
    trigger: A hymn is laid out.
    logic: Only the title, the counter and the lyrics are written.
    violation: Credits appear on a slide.
    source: FR6.7

  - id: BR5.1
    statement: Text paragraphs are separated by paragraphGap (Changed 2026-12-12, u3-layout functional-design, Q41 A), and overflow continues on the next slide between whole paragraphs; only a paragraph taller than a slide is split, at sentence boundaries, otherwise at a word, with the title repeated (Changed 2026-12-19, u3-layout code-generation, Step 9 Q7).
    category: constraint
    applies_to: TextItem
    trigger: A text item does not fit on one slide.
    logic: The units of BR3.1 and BR3.2 are whole paragraphs, a list item counting as a paragraph, with paragraphGap between them. IF a paragraph is taller than an empty slide THEN it is split at sentence boundaries (Java's built-in sentence breaker for the English locale, as it is) into the fewest parts that each fit, as even as possible, like a hymn block split evenly; each part is measured and written as one paragraph, its sentences joined as written; IF one sentence is taller than a slide THEN it is split at a word (BR5.6). Every slide of the item gets the item's title (Changed 2026-12-19, u3-layout code-generation, Step 9 Q7), which is the row's title. In a text-blocks row each item is its own TextItem, starting on a new slide (BR5.7; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5).
    violation: A paragraph is split when it would have fitted whole on an empty slide (Changed 2026-12-19, u3-layout code-generation, Step 9 Q7).
    source: FR9.3, FR9.4, FR9.5 (Q13 B)

  - id: BR5.2
    statement: Every numbered list is written as plain-text numbers with a hanging indent; each item shows the number written before it, except that a list of all-equal numbers counts up from it.
    category: calculation
    applies_to: TextParagraph
    trigger: A CommonMark ordered list is laid out (supplications, announcements, catechism, quotes).
    logic: Items of one list share a listId. IF every item of one list has the same writtenNumber n THEN the items show n, n+1, n+2 and so on; ELSE each item shows its writtenNumber (3, 5, 7 stays 3, 5, 7). The paragraph text is the number, ".", a tab and the item text. The list's start is 0 for a top-level list, and for a nested numbered or bulleted list it is its parent item's text start (its indentStart). A numbered item has indentFirstLine = the list's start and indentStart = the list's start plus the width of the widest "n." in that list plus one normal space, measured at the body size, the same rule as verses (BR1.3); the tab after the number stops at indentStart, so the first word and wrapped lines line up (review-01 R-03, the nesting rule accepted; Changed 2026-12-09, u3-layout functional-design, Q24). Only Google's hanging indent is used, with no spacing fallback (BR1.2, Q50). Numbers carry on across slides. A numbered item split across slides at a sentence shows no number on the next slide and keeps the item's indentStart, as a split verse does (Q7 A). A numbered item keeps its number whatever its first block is: IF it starts with a quote, a heading, code, HTML, or text after a block that shows nothing THEN the number and its tab go before that first text, on the same line; IF it starts with a list THEN the number is a paragraph of its own before the list, kept on the same slide as the list's first paragraph (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). Bold, italic and links inside an item are kept. (Changed 2026-12-09, u3-layout functional-design, review-01 R-03, R-05 and R-10.)
    violation: A continued list restarts at 1, a written number is changed, wrapped lines do not line up, or a numbered item that starts with a quote, a heading, code or a list loses its number or has it on another slide (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
    source: FR9.6, FR9.3 (Q12 A, FQ9 B, FQ13 A, FQ17 A, review-01 R-03)

  - id: BR5.3
    statement: Bullet lists use Google's own bullets at every level, and U3 writes each bullet paragraph's indents itself by the same rule as numbers.
    category: calculation
    applies_to: TextParagraph, PlannedParagraph
    trigger: A CommonMark bullet list is laid out.
    logic: The paragraph is planned with bullet = true and its level; the adapter writes BULLET_DISC_CIRCLE_SQUARE with createParagraphBullets and then writes the paragraph's indents with updateParagraphStyle. A bullet item has indentFirstLine = the list's start and indentStart = the list's start plus the width of that level's bullet glyph (disc, circle or square) at the body size plus one normal space. The list's start is 0 at the top level, and a nested list starts at its parent item's indentStart (BR5.2). The paginator measures wrapped bullet lines against indentStart.
    violation: Bullets are typed as characters, or a wrapped bullet line is measured at a different indent from the one written.
    source: FR9.6 (Q29; Changed 2026-12-12, u3-layout functional-design)

  - id: BR5.4
    statement: Only bold, italic, bullet and numbered lists, line breaks and links are rendered; any other CommonMark shows as plain text (Changed 2026-12-19, u3-layout code-generation, Step 9 Q8).
    category: validation
    applies_to: TextItem
    trigger: A text item is parsed.
    logic: IF the item holds a table, heading, image, code block or other unsupported node THEN that node is written as its plain text and nothing else happens: Make slides shows no warning and logs none; the editor (U4) warns while the user types (Changed 2026-12-19, u3-layout code-generation, Step 9 Q8). Every single Enter (a CommonMark soft or hard line break) is written as a new line within the paragraph, and a blank line starts a new paragraph with paragraphGap (Changed 2026-12-19, u3-layout code-generation, Step 9 Q9).
    violation: Markdown syntax shows on a slide with no warning.
    source: FR9.2

  - id: BR5.5
    statement: The Spiritual Wisdom source line comes last on the last slide, starts with "— " and is aligned to the right, kept referenceRightIndent from the right edge.
    category: constraint
    applies_to: TextItem
    trigger: A quote with a source is laid out.
    logic: The last paragraph of the last slide is "— " plus the source, spaceAbove = paragraphGap (Q41 A), alignment end, indentEnd = referenceRightIndent; it counts in the space the paginator checks. After pagination, IF that slide's height with one blank line in place of the paragraphGap above the source still fits the box (the paginator's own height sum and tolerance, the rule BR2.1 uses for the passage reference line) THEN an empty paragraph goes before the source and neither has space above, ELSE the source keeps spaceAbove = paragraphGap. This never adds a slide or moves text (Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 34).
    violation: The source is on an earlier slide or not right-aligned.
    source: FR9.5 (Q1.4, Q14 A)

  - id: BR5.6
    statement: Long unbroken words, emoji, combining marks and right-to-left text never overflow the box.
    category: constraint
    applies_to: TextParagraph, Verse, HymnBlock
    trigger: Any text is measured.
    logic: Text is measured by grapheme; a word wider than a line is broken inside at a character boundary, never inside a grapheme.
    violation: Text overflows or is cut off.
    source: FR9.7

  - id: BR5.7
    statement: Each item of a text-blocks row (Announcements, Supplications) starts its own slide, and an item never shares a slide with another item (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5).
    category: constraint
    applies_to: TextItem
    trigger: A row of layoutKind text-blocks whose editor is text-blocks is laid out.
    logic: Each item the row hands over is its own TextItem, in item order. Each TextItem starts on a new slide and is paginated and balanced on its own (BR3.1, BR3.2), so an item that fits on one slide takes one slide. An item too tall for one slide continues on more slides, split between whole paragraphs, then at sentences, then at a word (BR5.1, BR5.6). Every slide of every item has the row's title. Supplications' numbers still count 1, 2, 3 across the slides, each item showing the number the app wrote before it (BR5.2). The row hands over only its items that have text, numbered or not, so an item with no text makes no slide and gets no number, and the numbers always start at 1 with no gaps; the editor keeps the empty box and the saved service is unchanged (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). IF an item's Markdown shows nothing on a slide THEN it has no text: spaces (no-break and other Unicode spaces too), invisible format characters such as a zero-width space, emphasis marks with no words (`**`, `****`), `---`, a lone `>` or `#`, and a link with no words show nothing. `TextBlockLayout.hasVisibleText` is this one rule; the layout leaves such an item out too, and U4 uses the same rule for the slide list's item count and for a row with nothing to make. The row hands its items one by one, no longer also joined into one text (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). This is the text-blocks behaviour, not a slide-type setting. A Catechism row (editor catechism) is one TextItem, and a Spiritual Wisdom row (layoutKind quote) is one TextItem; both are laid out as before.
    violation: Two items share a slide, an item's later slide has no title or another title, Supplications' numbers restart on a new slide, or an item with no text makes a slide or leaves a gap in the numbers (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).
    source: FR9.3 (David, 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: "For announcements (and supplication if not already), each entry/item should be put on a new slide, I see that in announcements that 2 items are put into 1 slide")

  - id: BR6.1
    statement: Every slide title is written in capitals; text with no upper case is unchanged, and body text, dates and speakers keep their case.
    category: calculation
    applies_to: PlannedSlide
    trigger: A title is planned on any slide type.
    logic: title = the text converted to upper case independent of the computer's language setting (so "i" never becomes a dotted capital I); 本月金句 stays as it is. The converted text is what the paginator and BR4.5 measure. The service row keeps the title as typed. The default and preset titles in the shared configuration are written in title case ("Monthly Scripture"), and this rule turns them into capitals on the slides (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8).
    violation: A lower-case title on a slide, or a body changed to capitals.
    source: FR4.5 (summary correction 2)

  - id: BR6.2
    statement: Every title is at most 2 lines; the small size (from titleSmallScale) is used only on a 2-line title (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13); only hymn slides move {Text}; the Sermon Header's sermon title is the exception.
    category: constraint
    applies_to: PlannedSlide, SlideType
    trigger: A title is planned on any slide type, or typed in an editor.
    logic: Each slide type that has a {Title} must set titleMaxLength in slide-types.yaml (Changed 2026-12-12, u3-layout functional-design, was "may set"), chosen by the developer so the widest capitals fit on 2 lines at the small size in that type's {Title} box; the hymn counter " (n/N)" is not counted (Q32 A). The editors (U4, and the hymn editor and New hymn in U5) stop the user typing past it (Q33 A). At layout the title in capitals is measured against the {Title} box - IF it fits on one line at the template size THEN it is written on one line at the template size; ELSE it is written on 2 lines at the small size. A title that still does not fit on 2 lines (a library hymn, a reference title) is written on 2 lines and cut at the last whole word that fits, with "…" at the end, and the row is still made (Q33 A). For a hymn the cut is made in the title text and the counter " (n/N)" always follows the "…" ("LONG TITLE… (2/5)"); the measuring includes " (9/9)" (Q45). The small size is the {Title} box's own template size times the slide type's titleSmallScale, rounded down to a whole point; titleSmallScale is set per slide type in slide-types.yaml, a number above 0 and at most 1 (0.8 to start, so a 72 pt title gives 57, 45 gives 36 and 40 gives 32), required with no fallback on every type whose title is measured (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13; was one titleSmallSize in points in layout.yaml, Q34 A, Q38 C). Only a hymn moves its {Text} for a 2-line title (BR4.5); every other slide type keeps {Text} where the template puts it. EXCEPT the Sermon Header's sermon title - its limit is 120 characters, and it is written at the template size on as many lines as it needs, never at the small size, and nothing else on the slide moves (Q35 A). The reference titles of the Sermon's passage slides follow the usual rule, at the sermon type's titleSmallScale (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). titleMaxLength is required on every slide type that has a {Title} (BR8.4).
    violation: A title takes 3 lines (other than the sermon title), the small size shows on a 1-line title, or a non-hymn slide moves {Text}.
    source: FR4.5, FR6.4 (Q30, Q32 A, Q33 A, Q34 A, Q35 A, Q37; Added and Changed 2026-12-12, u3-layout functional-design)

  - id: BR7.1
    statement: A Header (Sunday Service, Worship) writes its title in {Title} and the service date in {Text} on autoppt:title-text 1.
    category: constraint
    applies_to: PlannedSlide
    trigger: A header row is planned.
    logic: {Title} = the title in capitals; {Text} = ServiceDate.headerText with the ordinal ending superscript.
    violation: The date is missing or in the title.
    source: FR4.3 (Q15 A, FQ10 X)

  - id: BR7.2
    statement: A Sermon row first writes its Sermon Header slide, the sermon title in {Title} and the speaker in {Text} on the type's tag, autoppt:title-text 13, with no date; its passage slides follow on the type's passageTag (BR2.6) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3).
    category: constraint
    applies_to: PlannedSlide
    trigger: A row of layoutKind sermon (editor sermon) is planned (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: was a sermon-header row).
    logic: {Title} = the sermon title in capitals; {Text} = the speaker as typed; no date is written. Then the passage slides, titled with each chapter's reference (BR2.6), autoppt:title-text 4; none when the passage field is empty, which is neither a warning nor a Problem.
    violation: A date appears on the Sermon Header.
    source: FR4.3 (FQ10 X, FQ12 A)

  - id: BR7.3
    statement: Dates read "September 27th, 2026", with the ordinal ending raised.
    category: calculation
    applies_to: ServiceDate
    trigger: A date is written.
    logic: The ending is "th" for 11 to 13 and any day ending 0 or 4 to 9, otherwise "st" for 1, "nd" for 2, "rd" for 3; the ending's characters are superscript.
    violation: "21th" or a flat ending.
    source: FR4.3

  - id: BR7.4
    statement: The service date is today if today is a Sunday, otherwise the next Sunday, and next week's date is the Sunday after the service date, in the computer's time zone.
    category: calculation
    applies_to: ServiceDate
    trigger: A service starts, or a schedule slide is planned.
    logic: serviceDate = today IF today is Sunday ELSE the next Sunday; nextWeekDate = the next Sunday after serviceDate (7 days later when serviceDate is a Sunday).
    violation: A wrong Sunday at a month or year end or near midnight.
    source: FR3.2, FR10.2

  - id: BR7.5
    statement: The schedule writes each role into its placeholder, with emptyRoleText for an empty role, keeping the cell formatting.
    category: constraint
    applies_to: PlannedSlide
    trigger: A next-week-schedule row is planned.
    logic: For each role placeholder the text is the name, or emptyRoleText when empty; the date placeholder gets nextWeekDate in the BR7.3 form; values are written by a replace limited to the schedule slide.
    violation: An empty cell, or lost formatting.
    source: FR10.1, FR10.3

  - id: BR7.6
    statement: Chinese Monthly Scripture writes only its title on autoppt:title-text 2, leaves {Text} empty and puts the reminder in the speaker notes.
    category: constraint
    applies_to: PlannedSlide
    trigger: A chinese-monthly-scripture row is planned.
    logic: {Title} = the title (default 本月金句); {Text} = empty; speakerNote = the FR11.2 reminder; the row is reported as To do in Google Slides.
    violation: The body is filled or the reminder is missing.
    source: FR11.1, FR11.2 (FQ12 A, FQ16 A)

  - id: BR7.7
    statement: Static slides are copied as they are.
    category: constraint
    applies_to: PlannedSlide
    trigger: A static row is planned.
    logic: Each tag of the type is planned in order with no text change.
    violation: A static slide is altered.
    source: FR4.2

  - id: BR8.1
    statement: Layout and font values are read from layout.yaml and fonts.yaml with no fallback or default; a value that is not a number, or is below its minimum, is a malformed configuration file.
    category: validation
    applies_to: LayoutSettings, FontMetrics
    trigger: The configuration is loaded.
    logic: Every value is read as given or recorded as missing; none is replaced by a built-in value (the old fallbacks sideInset 7.2, referenceRightIndent 18, emptyRoleText "N/A", widthScale 1.0 and the measurement font's own line height are gone). Missing values are reported at Make slides by BR8.4, not at load, so the app still opens. sourceIndent is ignored when present or absent (AutoPPTData keeps it until every user runs a U3 build). IF a value is present but not a number or below its minimum THEN the file is malformed and handled as the existing configuration rule says (contract C7).
    violation: A built-in value is used without the developer seeing it.
    source: FR5.8, FR6.4, FR9.5, FR13.3 (Q38 C; Changed 2026-12-12, u3-layout functional-design)

  - id: BR8.2
    statement: A slide that cannot be measured stops that row with the existing layout message, and no slide is guessed.
    category: validation
    applies_to: PlannedSlide
    trigger: A placeholder, its size or its font metrics is missing, a font is not measurable, or the template has no hymn background slide.
    logic: The row gets Problem "Couldn't measure the slide. Ask the developer." and the log names the slide tag and what is missing; the run follows the all-or-nothing rule.
    violation: A PPT with overflowing slides is made.
    source: FR12.3

  - id: BR8.3
    statement: U3 is pure layout in core and calls neither Google nor the screens.
    category: constraint
    applies_to: all U3 components
    trigger: Any layout.
    logic: U3 reads the configuration snapshot, the template info and the row content it is given, and returns a plan; it makes no network call.
    violation: A layout test needs the network.
    source: FR9.8

  - id: BR8.4
    statement: Every setting a slide type in the service needs must be present; when one is missing, Make slides makes no slides and shows "A setting is missing from the shared library. Ask the developer."
    category: validation
    applies_to: SlideType, LayoutSettings, FontMetrics
    trigger: Make slides is pressed; MakeSlidesRun calls this check before the template copy (Q47).
    logic: For each slide type used by a row of the service, the app checks the settings that type needs - titleMaxLength (slide-types.yaml) for every type with a {Title}; titleSmallScale (slide-types.yaml) for every type with a {Title}, the sermon type included for its passage slides' reference titles (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3); passageTag (slide-types.yaml) for a type whose editor is sermon, checked like tag (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3); verseTextStart and verseNumberScale (Changed 2026-12-19, u3-layout code-generation, Step 15 Q20) for passage, reference-passage and sermon types; referenceRightIndent for passage types and the quote type; verseGap for passage, reference-passage and sermon types; blockGap, hymnSplitFrom and hymnSplitTo for the hymn type; paragraphGap for text-blocks and quote types; emptyRoleText for the schedule type; safetyMargin, and lineHeight (fonts.yaml) for every font fonts.yaml maps, for the kinds whose body text is paged (passage, reference-passage, sermon, hymn, text-blocks, quote); sideInset, and widthScale (fonts.yaml) for every font fonts.yaml maps, for those kinds and for every type whose title is measured, which is every type that needs titleSmallScale (so header and title-only need them too), because the title rules (BR6.2) measure only the title's width and use no box height (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C). A setting a type does not use is not required for it (Q38 C). IF any is missing THEN the run stops before the copy and no slides are made; the person sees "A setting is missing from the shared library. Ask the developer." (Q39; a new message, contract C2 kind Malformed, no new failure kind); the log names the file, the slide type key and the missing key, one line per missing setting.
    violation: Slides are made with a value the developer did not set, or the screen shows a file or key name.
    source: FR4.5, FR13.3, FR13.3a (Q37 X, Q38 C, Q39, Q47; Added and Changed 2026-12-12, u3-layout functional-design; Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C)
```

## Rules summary

| Rule | What it says |
|---|---|
| BR1.1 | S2 is the first real Make slides run after the hanging indent with a tab is built; it checks verses and one numbered list; the developer judges it. |
| BR1.2 | No spacing fallback: a failed S2 is recorded and waits for the developer. |
| BR1.3 | Verse text starts at max(`verseTextStart`, widest verse number in the row times `verseNumberScale`, plus one space) (Changed 2026-12-19, u3-layout code-generation, Step 15 Q20). |
| BR1.4 | Hanging indent at that start, also for a split verse's continuation. |
| BR2.1 | One flattened paragraph per verse, `verseGap` between verses. |
| BR2.2 | A verse moves whole; only one taller than a slide splits, at a line, except a chapter's last verse that does not fit on a slide with the reference line (Changed 2026-12-19, u3-layout code-generation, Step 5 Q4). |
| BR2.3 | Each piece and each new chapter starts a new slide. |
| BR2.4 | Bible Passage, Opening Passage and Offering end each chapter with the right-aligned reference line. |
| BR2.5 | A typed or default title stays the same on every slide of the row. |
| BR2.6 | Call to Worship and the Sermon's passage slides (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) are titled per chapter ("GENESIS 1:1-31") with no reference line. |
| BR2.7 | References give the full chapter and verses ("Psalm 1:1-6"); a piece that is not continuous keeps ESV's reference ("John 3:16, 18"); a chapter with a gap in a piece across chapters uses the list form ("Genesis 2:1-3, 5"); en dash in reference lines, hyphen in titles. |
| BR2.8 | A piece whose verses the ESV all omits stops the row: "The ESV leaves out '…'. Choose another verse." |
| BR2.9 | A piece that runs from one book into the next stops the row, before BR2.8: "A passage can't run from one book into the next. Split it with ';' (for example 'Genesis 50; Exodus 1')." (Added 2026-12-19, u3-layout code-generation, review-01 Q22) |
| BR3.1 | Fewest slides, filled in order; for a text-blocks row, per item (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). |
| BR3.2 | On the fewest slides, the split of whole units with the smallest sum of squared line counts, earlier slides fuller on a tie (aim 2 lines) (Changed 2026-12-19, u3-layout code-generation, Step 5 Q3). |
| BR4.1 | Hymn blocks: gap, move whole, split a tall block evenly. |
| BR4.2 | Split only a lyric line too wide for the box, at punctuation between `hymnSplitFrom` and `hymnSplitTo`. |
| BR4.3 | Blocks as written, in file order; no "(x2)", no merging (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6). |
| BR4.4 | "TITLE (n/N)" on two or more slides; bare title on one. |
| BR4.5 | Hymn title decided once, measured with "(9/9)"; on 2 lines, the top of {Text} moves down one title line. |
| BR4.6 | One random background per hymn, no repeat until the pool is used; each run picks again. |
| BR4.7 | No credits. |
| BR5.1 | Text moves in whole paragraphs; only a paragraph taller than a slide splits, at English sentence boundaries into even parts, else at a word; title repeated (Changed 2026-12-19, u3-layout code-generation, Step 9 Q7). |
| BR5.2 | Numbered lists are plain-text numbers that keep written numbers, carry on across slides, and hang at the widest number plus one normal space, where the tab stops; nested lists start at the parent's text. A numbered item keeps its number whatever it starts with: on the same line as its first text, or on a line of its own, on the same slide, before a list (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). |
| BR5.3 | Bullets are Google's bullets; U3 writes their indents: glyph width plus one normal space per level. |
| BR5.4 | Unsupported Markdown shows as plain text; no warning at Make slides, the editor warns (Changed 2026-12-19, u3-layout code-generation, Step 9 Q8). |
| BR5.5 | Source line last, "— ", right-aligned with `referenceRightIndent`; a blank line above it in place of `paragraphGap` when it fits (Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 34). |
| BR5.6 | Odd text never overflows. |
| BR5.7 | Each Announcements or Supplications item starts its own slide and never shares one; a tall item continues with the row's title (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). An item with no text makes no slide and gets no number, so Supplications' numbers start at 1 with no gaps (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). An item has no text when its Markdown shows nothing on a slide, such as only spaces, `---` or `**` (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). |
| BR6.1 | Every title in capitals; 本月金句 unchanged; body text, dates and speakers unchanged. |
| BR6.2 | Titles at most 2 lines: `titleMaxLength` per type in the editors, cut with "…" at layout; the small size (`titleSmallScale` per type) only on 2 lines (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13); only hymns move {Text}; the sermon title (120 characters, template size) is the exception. |
| BR7.1 | Header: title and date on `autoppt:title-text 1`. |
| BR7.2 | Sermon: the Sermon Header slide, title and speaker on `autoppt:title-text 13`, no date, then the passage slides on `autoppt:title-text 4`, none for an empty passage field (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). |
| BR7.3 | "September 27th, 2026" with the raised ending. |
| BR7.4 | Service date and next week's date. |
| BR7.5 | Schedule roles, `emptyRoleText` for an empty one. |
| BR7.6 | Chinese Monthly Scripture: title only on `autoppt:title-text 2`, reminder in the notes. |
| BR7.7 | Static slides copied as they are. |
| BR8.1 | Layout and font values have no fallback; malformed values. |
| BR8.2 | An unmeasurable slide stops the row with the existing message. |
| BR8.3 | No network in U3. |
| BR8.4 | Every setting a slide type in the service needs must be present; missing stops Make slides: "A setting is missing from the shared library. Ask the developer." |
