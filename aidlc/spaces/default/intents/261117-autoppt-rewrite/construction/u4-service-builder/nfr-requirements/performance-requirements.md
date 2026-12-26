# Performance Requirements: u4-service-builder

Unit U4 (kind `ui`) has no time targets: operators accept waiting while the screen shows that work is going on (requirements.md Assumptions). These requirements keep the window responsive and record the time a run takes. They inherit the inception NFR ids.

Inputs: U4 `functional-spec.md` (W4 to W9, R16, R24), `requirements.md` (NFR1 to NFR3, NFR5), `contract-summary.md` (C1 timeouts, C3), and `nfr-requirements-questions.md` (Q1 A, Q4 A).

## Requirements

| ID | Requirement | Source | Check |
|---|---|---|---|
| NFR1.1 | Making slides has no time target. Each run writes one INFO line to the local log when it ends: how it ended (finished with a PPT, no slides because of a Problem row, or stopped and why), the number of rows, the number of slides and the seconds taken from Make slides to the end. Nothing is shown to the operator. The developer compares it with the reference values (about 2 minutes for 60 slides) by reading the log. | NFR1; AC18.1.1; Q4 A | A run against fakes writes exactly one such line, with the counts and a number of seconds |
| NFR1.2 | The progress dialog shows every row's state from when work on it begins (U3 Q14), so a long run always shows activity. | NFR1; AC18.1.1; contract C3 | A view-model test: a `rowStarted` event shows the row In progress |
| NFR2.1 | Slow work never runs on the Swing thread: reading `service.json` when the main window opens, saving the service, every `settings.json` save (the theme, the delete-last-week option, the name, the window size and position), checking a passage field, Make slides, Check for updates (with the full download), Replace setup file, signing out and reading the schedule roles. Each runs off the Swing thread through U2's `BackgroundWork`, and its result is moved back to the Swing thread. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: there are no name suggestions to save, R27.) | NFR2; contract C1; functional-spec W1, W4, W5, W8, W9, R25 | The existing U2 off-thread check covers each new view model; a test calls each action and checks that no port call and no `ServiceStore` or `UserSettings` call runs on the Swing thread, the way U2's tests wrap `UserSettings` |
| NFR2.2 | While such work runs, the screen shows it: the progress dialog for a run, "Checking for updates…" next to Check for updates in Settings (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4), the full-download dialog with its bar, "Getting the roles from the slide template…" in the schedule editor. A save shows nothing unless it fails (R13). | NFR2; functional-spec W8, W9; frontend-components.md | Each view model's state while its work runs |
| NFR3.1 | A service of up to 100 slides is made like any other; there is no limit on rows. The time is recorded as NFR1.1 says. | NFR3 (a) | One run against fakes with rows making 100 slides finishes |
| NFR3.2 | The service is saved on every change with no delay timer, one save at a time; changes made during a save are written by one more save right after it (W5). A save writes the whole service file, which for a service of 30 rows is a few kilobytes. | NFR3; functional-spec W5; Q1 A | A test makes 50 changes while a save is held, then checks that exactly one more save runs and the file holds the last state |
| NFR3.3 | The clean-up after a finished run (W7) uses the Google read timeout of 30 seconds per call (contract C1), and its calls are not retried. It runs before the run ends, so the PPT opens after it. | NFR3; contract C1; functional-spec R24 | A test with a fake `SlidesCleanerPort` checks the order: `markFinished`, clean-up, `runEnded` |
| NFR5.1 | Ease of use is checked on the finished app, as NFR5 says: the developer times one operator's first full build after launch. | NFR5 | That timing |

## Requirements that do not apply to U4's performance

| ID | Why |
|---|---|
| NFR3 (b) | The library refresh and full download are U2's; U4 only starts them from Check for updates (NFR2.2). |
| NFR6, NFR7 | Measured after launch, over 4 Sundays. |

## Sources

- [Q1 A] No time targets, off-thread work, one save at a time, the 30-second Google read timeout.
- [Q4 A] One log line per run with its time.
- [scope] Ids and wording from requirements.md, contract-summary.md and U4 functional-spec.md.

## Assumptions & Open Questions

None.
