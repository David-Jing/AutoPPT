<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
- 2026-12-30: Listing the archive's file names (names only) showed FR8.1's "only *-Regular.pptx" would skip 2020, most of 2021 and many 2023 to 2026 weeks (files named Worship-YYYY-MM-DD.pptx or without "Regular"). Asked as Q2; the answer changes FR8.1, AC8.1.1 and U5 functional-spec W9 step 3, each to be archived first. Folder names are year.month.day, which settles the functional spec's date assumption.
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
