<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
- 2026-12-19: Step 8. Each lyric line is its own paragraph and blockGap is written as space above a block's first line. A punctuation mark's position is the split point after it, as a fraction of the line's characters. "One title line at the size written" uses the title font's fonts.yaml lineHeight and the title box's line spacing. Open question for David: an arrangement name with no matching block.
- 2026-12-19: Step 6. "Measured as raised text at the body size" (BR1.3) is read as the number's width at the body font size, plus one normal space, times widthScale. A chapter of a range that runs on into the next chapter ends at the last verse ESV returned in it, and a chapter the range enters starts at verse 1 (the verse id gives no chapter length). A chapter that no parsed range reaches is named by the verses returned (cannot happen once BR2.8 passes, kept so the layout never fails on it). Until Step 13, EsvClient passes no parsed ranges and counts chapters from 1, so a real ESV passage stops at BR2.8; the tests use ranges.
- 2026-12-19: Step 5 Q4 (David) replaces the earlier reading that a reference which cannot fit with its verse goes alone on the next slide: the verse is now split first. Left open: a slide too small to hold one line beside the reference line (with the gap); there the cut stays allowed so the row can still be laid out, and the question is put to David.
- 2026-12-19: Step 5 Q3 (David): balancing redone as one dynamic-programming pass. "Earlier slides fuller on a tie" is read as: compared from the first slide, the first slide that differs is the fuller one; the pass keeps the cost of the units from j on, on k slides, so the cuts can be read from the front. The no-cut rule before a reference line applies when the reference and the unit before it fit on one slide; otherwise the fill's U2 behaviour (the reference alone on the next slide) stands, since no split could keep them together.
- 2026-12-19: Step 5 reads "splitting is the caller's rule" as: the paginator keeps U2's split at a line (the verse rule passages use), and hymn and text callers split their units before paginating. BR3.2's "stay with the last unit" is built as: a keep-with-previous block and the block just before it never move.
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
- 2026-12-19: Step 4 also changed `EsvClient` (and its test) so the build compiles: chapters are counted from 1 within a passage and parsed ranges are left empty until Step 13 reads the verse ids and `parsed` (both marked TODO). `SlideWriter` lost only its `NumberedList` case; Step 12 writes the bullet levels. Step 3 Q1 C (David) changed `SettingsCheck` and BR8.4 and its documents, archived first.
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
