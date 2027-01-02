<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
- 2027-01-02: CI already exists (build.yml, release.yml, dependabot.yml), so the stage records and checks it rather than skipping: it owns the "tests in CI before merge" target Build and Test handed on, and the Construction to Operation check. The public API shows main has no protection rule and the last Build and Release runs green. Three questions for David: how merges to main are gated, the Dependabot schedule, a security scan.
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
- 2027-01-02: Request Changes at the gate, David: "Add the dependency-submission job". The orchestrator found the dependency graph lists only the 5 actions. Archived the questions file, ci-config.md and quality-gates.md to archive/2027-01-02-ci-pipeline-dependency-submission/, changed Q3's answer and the summary, and put the summary to David again before changing build.yml or the documents. Checked that gradle/actions v6.5.0 is commit e8fca55a and holds dependency-submission; its default cache is the commercial one, so the job sets cache-provider basic as build.yml does.
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
- 2027-01-02: Not confirmed whether GitHub's dependency graph reads this Gradle build (version catalog and lock files) without the dependency-submission action. ci-config.md asks David to check the Dependency graph page after turning alerts on and to say if it lists none.
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
