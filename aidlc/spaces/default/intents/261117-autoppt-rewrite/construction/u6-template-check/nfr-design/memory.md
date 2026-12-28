<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
- 2026-12-28: No NFR Design questions asked. David's NFR answers (Q1 A as a preference, Q2 A) and the Functional Design settle everything the developer sees; the rest (package names, exit codes 0, 1 and 2, the autoppt.log.fileName property and its letters-digits-hyphens rule, the folder step from NFR Requirements review-02) was settled in security-design.md with reasons. Library Unit: only security-design.md, logical-components.md and traceability.json.
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
- 2026-12-28: Drafted security-design.md, logical-components.md and traceability.json before any questions file; AI-DLC refused the review (SUMMARY_QUESTIONS_MISSING). Wrote nfr-design-questions.md with Q1 (folders on a computer never set up) and Q2 (a library sync during a check). The drafts stay as drafts and are rewritten after David's answers and the summary confirmation, then reviewed.
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
- 2026-12-28: Review-01 Major 2 (never-set-up computer saw the missing-file line, not David's Q1 A sign-in line) fixed in the design rather than asked: S1a moves the sign-in check before the configuration read, which is what David confirmed. It reorders functional-spec W1 steps 3 and 4 and SM1; carry that edit into U6 Code Generation's design-correction step with the other FD corrections (archive first, mark Changed). Major 1 (JUL bridge) and Minor (devConfigDir path, lock file under the S7 fall-back) fixed as low-level.
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
