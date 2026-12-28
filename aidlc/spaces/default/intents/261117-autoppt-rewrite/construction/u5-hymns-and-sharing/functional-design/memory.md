<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
- 2026-12-28: Q5's note (ignore one-slide hymns with no counter) is read as adding no new detection; FR8.3's existing rule, a bare title recognised when the same title has a counter elsewhere in the archive, is kept. Q3's question also applies to a new hymn not yet saved for everyone.
- 2026-12-28: The Refined Mockups (M3e, M7) and FR7, FR8 and FR14.5 already settle the buttons, confirmations, conflict dialog and New hymn dialog, so only five gaps became questions (Discard on an unsaved new hymn, wait and success feedback, picking another hymn over an edit, migrated title casing, counter false positives). Low-level choices are listed in the questions file under "Decided without asking".
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
- 2026-12-28: Save, Delete, Discard and Reload clear the service's undo history rather than being undo steps, so undo can never bring back an edit that was saved, discarded or reloaded; the cost is losing unrelated undo steps after these four actions. Also added "⚠ Type the lyrics." for an emptied lyrics box and the W6 question before "New hymn…", both following existing patterns.
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
- 2026-12-28: Review 1 (READY) found that Delete for everyone on an edited row whose hymn has a newer shared version is refused every time, because the delete sends the edit's basedOnSha. Proposed fix: Delete for everyone off while the newer-version badge shows. Held for David before the Unit's Functional Design completion is recorded. Its finding about update fields in migrated files does not apply: U2's HymnFile reads updated and updatedBy as optional, and the 5 test hymns have neither.
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
