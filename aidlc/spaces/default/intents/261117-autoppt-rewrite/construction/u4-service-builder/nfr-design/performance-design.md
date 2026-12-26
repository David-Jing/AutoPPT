# Performance Design: u4-service-builder

U4 has no time targets (performance-requirements.md). This design keeps the window responsive and the code simple: background work goes through U2's `BackgroundWork`, the service is touched only on the Swing thread, and each slow task works on a frozen copy.

Inputs: U4 `performance-requirements.md` (NFR1.1 to NFR5.1), `security-requirements.md`, `tech-stack-decisions.md`, `functional-spec.md` (W1 to W9, R8, R24), `contract-summary.md` (C1, C3), U2 performance-design D1 (`BackgroundWork`), and `nfr-design-questions.md` (Q1 to Q5, all A).

## Decisions

### D1. Task kinds (Q1 A)

Every slow U4 task runs through U2's `BackgroundWork` on its own virtual thread, and its result reaches the view model on the Swing thread. At most one task of a kind runs at once. U4 adds these kinds to `TaskKind`:

| Kind | Used for | Notes |
|---|---|---|
| `SERVICE_SAVE` | Writing `service.json` | One at a time; D3 coalesces changes |
| `SETTINGS_SAVE` | Writing `settings.json` (theme, option, name, window bounds; no name suggestions, R27; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8) | One at a time; the same rule as D3 |
| `SERVICE_LOAD` | Reading `service.json` when the main window opens | Once |
| `PASSAGE_CHECK` | One `BibleSource.passage` check of one field | D4 queues the rest |
| `CHECK_FOR_UPDATES` | `LibrarySyncPort.refresh`, then `firstDownload` when it returns `fullDownloadNeeded` | The button is off while it runs |
| `SCHEDULE_ROLES` | `TemplateReaderPort.read` for the schedule roles | Once per session; the result is kept (Q1 A item 6) |

Make slides keeps U2's `RUN` kind, and the clean-up of W7 runs inside that same task (R24). Replace setup file keeps `SETUP_CHECK`, and sign-out keeps `SIGN_OUT`.

### D2. The service lives on the Swing thread (Q2 A)

`ServiceBuilder` is used only on the Swing thread; it is not thread-safe and has no locks. A save or a run gets a `ServiceSnapshot`, an unchangeable `record` copy of the date and rows made on the Swing thread, and works only on it. `ServiceBuilder.toRunRequest(ServiceSnapshot, String templateId, boolean deleteLastWeeks)` builds the `RunRequest` from such a copy (R14), so the run never reads the live service.

```java
record ServiceSnapshot(ServiceDate serviceDate, List<RowSnapshot> rows) {}
// made on the Swing thread: builder.snapshot(); handed to ServiceStore.save or toRunRequest
```

`ServiceDate` is U2's `autoppt.core.dates.ServiceDate`, the type `RunRequest` already takes.

### D3. One save at a time, then one more (Q3 A)

The main window's view model keeps one flag, `changedSinceSaveStarted`:

```text
on change:     if a SERVICE_SAVE runs: changedSinceSaveStarted = true
               else start SERVICE_SAVE with builder.snapshot()
on save end:   if changedSinceSaveStarted: clear it, start SERVICE_SAVE with a new snapshot
```

So the file always ends with the latest state, at most one save runs, and `BackgroundWork` does not change (NFR3.2). U2's `VirtualThreadBackgroundWork` frees a kind before it posts the task's end, so the end listener can start the next save of the same kind. The Settings view model uses the same rule for `SETTINGS_SAVE`.

**Closing the window** (W5 step 4). `BackgroundWork` cannot be waited on, and the Swing thread must not block, so closing is done from the save listeners. When a `RUN` is going, closing first asks "Slides are being made. Quit anyway?" (the QuitDuringRunDialog, functional-spec R31): Keep making slides is the default and Escape keeps making slides, and nothing below happens. Choosing Quit anyway goes on as below; the run is stopped by `work.shutdown()`, so a copy already made stays in Drive marked in progress for the next finished run to move to the Trash, and last week's PPT is not touched (FR12.5; Q6) (Changed 2026-12-24, u4-service-builder nfr-design, Q6).

```text
on close:      if a RUN runs: ask (above); stop here unless Quit anyway
               closing = true
               if no SERVICE_SAVE runs: start the final SERVICE_SAVE now
               (otherwise the running save's end listener starts it)
final save end (succeeded or failed): start SETTINGS_SAVE with the window bounds
settings save end (succeeded or failed): quit as today (ScreenFlow: monitor.stop(),
               work.shutdown(), System.exit(0))
```

While `closing` is set, edits are ignored and no further save is queued. A failed final save is logged and does not stop the quit; the previous good file survives (NFR11.1).

"A `SERVICE_SAVE` runs" is the view model's own flag, set when it starts a save and cleared when that save's end reaches the Swing thread, not `BackgroundWork`'s view of the kind: `BackgroundWork` frees the kind before it posts the end, so asking it would miss a save whose end is still on its way and start a second final save beside it. With the flag, a window closed while a save runs waits for that save's end, the final save runs exactly once after it, and the app quits only after the final save has written (or failed) and the settings save after it has ended (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

### D4. Passage checks one at a time (Q4 A)

The main window's view model keeps a map from row id to the latest field text waiting to be checked. When a passage field loses focus with text in it:

1. if no `PASSAGE_CHECK` runs, start one for that row and text;
2. otherwise put the row's text in the map, replacing any older text for that row.

When a check ends, its result is applied only if that row's field still holds the text it was made for (R8); then the next waiting row is taken from the map. One call to the scripture service at a time keeps well inside its limit of 60 a minute (FR5.11).

### D5. One path for every change (Q5 A)

Only the main window's view model calls `ServiceBuilder`. After each call it refreshes what it shows: the slide list (names, summaries, warnings), the editor of the selected row, the past-date line and Make slides' enabled state. Editors call that view model, never `ServiceBuilder`. `ServiceBuilder` has no listeners or events. Check for updates and a passage check's result come back through the same view model and the same refresh.

### D6. The run's time line (NFR1.1)

`MakeSlidesRun` gets U2's `MonotonicClock` through its constructor (`RunFactory` and `AppModule` pass it) and takes a start time when the run begins. Its existing INFO line `run end outcome=<FINISHED|STOPPED> how=<...>`, written by its `end(...)` method, gains `rows=<n> slides=<n> seconds=<n>`; no second line is added. Nothing is shown to the operator.

### D7. Clean-up order (NFR3.3, R24)

Inside the `RUN` task, after `markFinished` and before `runEnded`: `mostRecentEarlier` and `moveToTrash` when `deleteLastWeeks` is on, then `leftoversInProgress` and `moveToTrash` for each. Each call keeps the contract C1 read timeout of 30 seconds and is not retried. Its lines go into `RunOutcome.notices`. The PPT opens in the browser when the view model gets `runEnded`.

### D8. Progress events (NFR1.2)

`RunListener` is called on the run's background thread (contract C3). The `RUN` task passes `MakeSlidesRun.run` a small forwarding listener that hands each event to `ProgressViewModel` through `TaskContext.toUi`, as U2's `SliceViewModel.ToUi` does today; that class moves out of the removed `slice` package into `app/run`. `ProgressViewModel` itself only ever runs on the Swing thread. `RunFactory` does not change for this. A `rowStarted` shows the row In progress at once.

## Coverage

| Requirement | Design |
|---|---|
| NFR1.1 | D6 |
| NFR1.2 | D8 |
| NFR2.1 | D1, D2 |
| NFR2.2 | D1 (each kind's visible state, per frontend-components.md) |
| NFR3.1 | D2, D7 (no row limit; the run works on a snapshot) |
| NFR3.2 | D3 |
| NFR3.3 | D7 |
| NFR5.1 | Checked by the developer after launch; no design needed |

## Sources

- [Q1 A] to [Q5 A] in `nfr-design-questions.md`.
- [scope] U4 NFR Requirements; U2 performance-design D1; contract C1 and C3.

## Assumptions & Open Questions

None.
