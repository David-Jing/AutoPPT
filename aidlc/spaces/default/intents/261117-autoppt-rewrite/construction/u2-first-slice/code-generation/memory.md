<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
- 2026-12-03: Row reasons and notices produced in core come from a core resource bundle (autoppt/core/messages.properties) so R12 holds; start-up step budgets are 5 s for checks, 30 s for the full download and 1 s for getting ready, since NFR2.2 gives about 8 s overall and no per-step split. The PassagePlan the plan names was not added as a separate type: PassageLayout returns C4's PlannedRow directly.
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
- 2026-12-05: The approved plan was edited again for the two verifications (P-1 to P-5, S-01 to S-10 follow-ups, N-1 to N-4): Steps 6, 7, 8 and 11 carry the transport, scope, Configurator, tarball-by-commit, 50 MB archive cap and swap-marker notes; LibrarySync goes from 12 to 14 tests. No code was written.
- 2026-12-05: The approved plan was edited in place at the developer's request for the design reviews S-01 to S-10 and A-01 to A-10 (Step 5a added, Steps 6 to 10 revised); upstream artifacts and the design doc were changed the same way, with old copies in archive/2026-12-05-review-fixes/. No code was written in this change.
- 2026-12-04T07:40:00Z — review fixes C-01 to C-10 on Steps 1 to 5 before Step 6, at the developer's request: layout.yaml gains an optional sideInset (default 7.2 pt, provisional for spike S1; C7 and R20 updated), and SecretStore's three save methods now also throw PortFailure NeedsAppUpdate for a too-new secrets.json, a signature change Step 6's GoogleAuth sign-in and sign-out must handle
- 2026-12-03: google-java-format pinned at 1.36.1, not 1.37.0. Spotless 8.12.0 (newest) calls JavaFormatterOptions.Style.valueOf, which 1.37.0 removed (NoSuchMethodError). Added gradle.properties with the jdk.compiler exports the formatter needs inside the Gradle daemon.
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
- 2026-12-03: The build stopped after Step 5 to stay within one session; Step 6 (Google adapters) is next. The catalog's JUnit is 6.1.3 (the Jupiter line after 5), while the plan text says JUnit 5; the developer may want to confirm.
- 2026-12-03T22:55 Build stopped in Step 1: the chat sandbox (KIROCREW_SANDBOX_LEVEL standard) makes the project root report as not writable to access() and Java canWrite, although writes succeed, so Gradle 9.9.3 refuses to configure the root project and no gradle or gradlew command can run. Needs the developer to relax the sandbox for this folder or run the build outside it.
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
