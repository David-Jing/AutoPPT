<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
- 2026-12-23T03:40:19Z — Requirements win over stale mockups; M2a, M2b, M4b and M5 still show rules from before all or nothing, the order choice and the stack trace in support details. The design follows FR12.3, FR3.3 and FR15.3, and only the wording left open by M4b is asked (Q5). Schedule name suggestions are settled as an assumption rather than asked: names join the one `nameSuggestions` list (C9) when a run finishes with a PPT, newest first, 30 kept.
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
- 2026-12-25T03:06:58Z — Review 1 came back NOT-READY. R-01, R-02, R-05, R-06, R-07, R-10, R-11 and R-12 were fixed from the documents; for R-02 the requirements win over M4c, so the lost-connection line was dropped (AC12.4.2). R-03, R-04, R-08 and R-09 need David, so they were added as Q9 to Q12, and the second review waits for his answers so that it covers the final files.
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
- 2026-12-25T03:32:03Z — Review 2 was READY with two Majors. R-14 to R-19 were fixed from the documents after the verdict; R-13 (Catechism's one box) needs David, so it became Q13, and the Unit's completion is held until he answers, so the record covers the final files.
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
