<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
- 2026-12-27T03:10Z Read Q46 of the U3 Functional Design as settling the hymn {Title} top-anchor check, so it is carried forward, not asked. Treated the developer as the user of this Unit, so how the command is run and what it reports count as user-visible questions; code structure, the placeholder table, the reader change and test split are settled in the questions file with a one-line reason each.
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
- 2026-12-27T18:40Z The re-check was AI-DLC's one recovery review after the revision, so its READY verdict is final for these files: its three new Minor findings were not fixed after it, since an edit would void the review with no further one allowed unless the person asks. BR1.2's reach over unused tags goes to David as a question; the dependency note and the BR5.4 tie-break wait for the same revision.
- 2026-12-27T18:05Z Review-01's two findings that change what the developer does or sees (the untagged layout 3 slide, and a measurement font the app does not bundle) were not decided in the design: they are open questions for David in the spec, not new Q7 and Q8 in the questions file, so the confirmed summary and the review could stand until he answers. Review-02's three new Minor findings were left after its READY verdict, so the reviewed files stay as reviewed; they belong in the revision David's answers will need.
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
- 2026-12-27T03:40Z The schedule's {Date} sits in a table cell, which U2's reader does not list as a placeholder, so the reader gains cellPlaceholders (names only) rather than mixing cell entries into placeholders, which the layouts look up by name and size. The check reuses SettingsCheck over every type for Q4 rather than a second copy of the rule. A box with no anchoring anywhere counts as top, as Slides draws it, recorded as an assumption for Code Generation to confirm.
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
- 2026-12-27T19:00Z For U6's Code Generation plan, its first design-correction step (orchestrator's decision under David's heads-up answer, "let's not fail on it but simply give a headsup"): (1) BR1.2's duplicate-tag rule applies only to the tags BR1.1 lists; an unused tag is only a BR1.3 heads-up, however often it is written; (2) record U6's dependency on the settings check and the layouts' text measurer and table (U3, U4) in unit-of-work.md and components.md, archived first and marked; (3) BR5.4's last tie-break: by kind, in the order rules.md lists them, so tag-not-unique comes before tag-repeated. No further Functional Design review for these.
- 2026-12-27T18:30Z David's answers to the two review questions changed the confirmed Q5, so they went in as Q7 and Q8 after the summary and the summary was put to him again, as the summary rule asks, before the design files are revised and re-checked. FR13.2 and contract C5 (unsupported anchor) were corrected meanwhile, since they do not depend on the confirmation.
- 2026-12-27T03:20Z For the design: the Offering's placeholders follow the code and slide-types.yaml ({Title} and {Text}), and contract C10's Offering row, which lists {Text} only, is to be updated when the design is written (orchestrator's note). The checkTemplate task must take -PdevConfigDir as :app:run does (Q3 A).
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
