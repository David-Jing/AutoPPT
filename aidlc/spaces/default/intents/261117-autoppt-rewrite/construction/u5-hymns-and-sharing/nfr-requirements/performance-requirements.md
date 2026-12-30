# Performance Requirements: u5-hymns-and-sharing

Unit U5 (kind `ui`) has no time targets: operators accept waiting while the screen shows that work is going on (requirements.md Assumptions). These requirements keep the window responsive during the hymn actions and Reload all hymns, bound each call, and keep the migration tool usable on the whole archive. They inherit the inception NFR ids.

Inputs: U5 `functional-spec.md` (W2 to W5, W8, W9, R11, R15, R16), `frontend-components.md` (HymnEditor, ReloadProgressDialog), `requirements.md` (NFR1 to NFR3), `contract-summary.md` (C1 timeouts, the `LibrarySyncPort` and `HymnStorePort` notes), and `nfr-requirements-questions.md` (Q1 A, Q2, and the "Decided without asking" list, confirmed "Looks correct").

## Requirements

| ID | Requirement | Source | Check |
|---|---|---|---|
| NFR2.1 | Slow work never runs on the Swing thread: Save for everyone, Add (the save of a new hymn), Delete for everyone, Reload all hymns, the Check for updates started from the "Hymn not saved" or "Hymn not deleted" dialog, and the service save that each hymn edit triggers (U4 W5). Each runs off the Swing thread through U2's `BackgroundWork`, and its result is moved back to the Swing thread. Discard my changes, Use my text on the newer version and typing in the lyrics box change only the row in memory and need no network call. | NFR2; Q1 A; functional-spec W2 to W5, W7, W8 | A view-model test for each of the five actions (Save for everyone, Add, Delete for everyone, Reload all hymns, and the Check for updates started from the "Hymn not saved" or "Hymn not deleted" dialog) checks that no port call runs on the Swing thread, the way U2's and U4's off-thread tests do; the service save after each edit is covered by U4's existing off-thread test of the service save (Changed 2026-12-29, u5 nfr-requirements review-01 minors) |
| NFR2.2 | While such work runs, the screen shows it: the action line says "Saving for everyone…", "Deleting for everyone…" or "Checking for updates…", with the three hymn buttons and the lyrics box off (R11); Reload all hymns shows its blocking progress dialog with a bar from the download's progress (W8 step 3). | NFR2; Q1 A; functional-spec R11, W8 | Each view model's state while its work runs |
| NFR3.1 | Each save, add or delete is one call to the shared library with a 30-second limit, as `HymnStorePort` says, and is not retried. A call that runs out of time ends as any other failure (functional-spec R10): "⚠ Couldn't save the hymn for everyone. Your text is kept." or "⚠ Couldn't delete the hymn. Nothing was changed." The typed text stays. | NFR3; Q1 A; "Decided without asking" (time-outs); `HymnStorePort` | A `ShareHymn` test with a fake `HymnStorePort` that throws `TimedOut` gets the failure line and keeps the edit |
| NFR3.2 | Reload all hymns is the full download of the whole library (up to 500 hymns and the configuration files) as one archive, with U2's limits: connect 10 s, each request 5 minutes, and no whole-download time target. Progress is reported by bytes read, as at first start. | NFR3 (b); Q1 A; contract C1; functional-spec W8 | A `ReloadAllHymns` test with a fake library that reports progress and then succeeds; the U2 tests of the full download stand |
| NFR3.3 | After a successful save, add or delete, this computer's copy of the library learns the change at once, with no refresh and no other network call (functional-spec W2 step 3, W4 step 5, W5 step 3). | NFR3; functional-spec R6 to R8 | `LibrarySync` tests: after the save bookkeeping, `cachedHymns()` holds the new version; after the delete bookkeeping, the hymn is gone from `cachedHymns()`; in both, no request was sent (Changed 2026-12-29, u5 nfr-requirements review-01 minors) |
| NFR3.4 | The migration tool has no time target. It reads the archive one PPT at a time (about 6 years of Sundays, one or two PPTs read in each; Changed 2026-12-29, u5-hymns-and-sharing nfr-design Q2 A), so it never holds more than one PPT in memory at once, and it prints one line per Sunday folder while it runs. | NFR3; "Decided without asking" (migration); functional-spec W9 | A run on a small sample archive prints one line per folder and finishes |

## Requirements that do not apply to U5's performance

| ID | Why |
|---|---|
| NFR1 | The time to make slides is U4's (its NFR1.1). U5's edits change only which lyrics a hymn row hands the run. |
| NFR5 | Ease of use is checked once on the finished app (U4 NFR5.1). |
| NFR6, NFR7 | Measured after launch, over 4 Sundays. |

## Sources

- [Q1 A] No time targets, slow work off the Swing thread with visible progress, the 30-second limit per save, add or delete, and Reload all hymns as the full download with U2's limits.
- [Q2] The migration runs once, before operators first use the new app; no second run.
- "Decided without asking" in `nfr-requirements-questions.md`: time-outs fail with no retry; the migration prints one line per folder and has no time target.
- [scope] Ids from requirements.md; workflows and rules from U5 functional-spec.md; contract C1.

## Assumptions & Open Questions

- [assumption] The archive of past services holds about 300 Sunday folders since 2020, most with one or two PPTs to read once the Stream, Projected and Announcements files are left out (Changed 2026-12-29, u5-hymns-and-sharing nfr-design Q2 A). The tool's memory use does not depend on the count, because it reads one PPT at a time (NFR3.4).
- None otherwise.
