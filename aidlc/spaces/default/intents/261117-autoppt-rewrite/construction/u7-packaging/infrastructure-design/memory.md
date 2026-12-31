<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
- 2026-12-31 NFR Design review-01 was READY with one Major (the shared start-up time limit was ambiguous: the probe has 5 s, library downloads 5 minutes) and three Minor findings. The reviewed NFR Design files were not edited after the READY receipt; this stage settles all four in its Decided without asking list (one shared short limit constant in core used by the probe and ReleaseChecker; release check list additions; result=failed for a non-version tag; port comments updated in Code Generation). David's NFR Design correction (no hard 5-second limit) is a learnings candidate for the U7 checkpoint. One question only: confirm the settled list.
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
