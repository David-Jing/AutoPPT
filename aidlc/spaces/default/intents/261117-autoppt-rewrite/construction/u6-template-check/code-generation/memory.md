<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations

- 2026-12-28 (developer, Step 2): until Step 6, the google TemplateReader.viewersMayCopy throws UnsupportedOperationException naming that step; no main code calls the method yet apart from the TemplateInfoCache pass-through.
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
- 2026-12-28: Infrastructure Design review-01 Minor 1 (developer-visible): ./gradlew ends with 1 on any failure, so its exit code cannot tell found problems from could not run. Plan Step 9 keeps the design (the program's 0, 1 or 2 shows in Gradle's failure line; the report's last line names the outcome) and the question goes to David with that recommendation.
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
