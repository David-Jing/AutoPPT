# Performance Design: u5-hymns-and-sharing

U5 has no time targets (performance-requirements.md). This design keeps the window responsive during the hymn actions and Reload all hymns, keeps the code simple, and keeps the migration tool's memory flat. Background work goes through U2's `BackgroundWork`, the service is touched only on the Swing thread, and each slow task works on a frozen copy.

Inputs: U5 `performance-requirements.md` (NFR2.1 to NFR3.4), `security-requirements.md`, `tech-stack-decisions.md`, `functional-spec.md` (W2 to W9, R6 to R16, M1 to M8), `contract-summary.md` (C1, the `LibrarySyncPort` and `HymnStorePort` notes), U2 performance-design D1, U4 performance-design D1 to D5, and `nfr-design-questions.md` (Q1 A, Q2 A and the "Decided without asking" list, confirmed "Looks correct").

## Decisions

### D1. Task kinds (Q1 A)

Every slow U5 task runs through U2's `BackgroundWork` on its own virtual thread, and its result reaches the view model on the Swing thread. At most one task of a kind runs at once. U5 adds two kinds to `TaskKind`:

| Kind | Used for | Notes |
|---|---|---|
| `HYMN_SHARE` | One Save for everyone, Add (the save of a new hymn) or Delete for everyone | D3: one at a time in the whole service |
| `HYMN_RELOAD` | Reload all hymns: the full download and swap | Its blocking dialog (W8) keeps every other hymn action from starting |

The Check for updates started from the "Hymn not saved" or "Hymn not deleted" dialog uses U4's `CHECK_FOR_UPDATES` kind, so it cannot run beside a Check for updates started from Settings. Discard my changes, Use my text on the newer version and typing in the lyrics box touch only the service in memory and run on the Swing thread (NFR2.1). The service save each edit triggers is U4's `SERVICE_SAVE` with its "one more" flag (U4 D3).

### D2. A hymn action on a frozen copy (Q1 A item 2)

The hymn editor calls the main window's view model, which on the Swing thread reads the row and builds one unchangeable request, then starts the `HYMN_SHARE` task with it:

```java
record HymnShareRequest(RowId row, Kind kind, Hymn hymn,
    Optional<String> versionSha, String userName) {}
// kind: SAVE, ADD or DELETE; built on the Swing thread, handed to ShareHymn off it
```

`hymn` is the hymn to write: for a save, the shared version the edit is based on, with the edit's blocks in place of its own, so its `language`, `aliases` and unknown front-matter keys are written back unchanged (R6, NFR12.1); for an add, the new hymn's title and blocks with `language` `en` and no other titles (R7), its id made in the task; for a delete, the hymn on screen. `versionSha` is the version the change is based on: for a save, the edit's `basedOnSha`; for a delete, the edit's `basedOnSha` when the row has an edit, otherwise the SHA of the version on screen when the operator confirmed (R8); empty for an add (Changed 2026-12-30, u5-hymns-and-sharing nfr-design review-01).

`ShareHymn` (core) runs off the Swing thread with that request, calls `HymnStorePort` once, records the change in this computer's copy of the library (D4), and returns one outcome: `Saved(newSha)`, `Added(id, newSha)`, `Deleted`, `Refused`, or `Failed(kind)`. For an Add, `ShareHymn` makes the id (R7) from `LibrarySyncPort.cachedHymns()` at that moment, so a save after Check for updates gets a free id. `ServiceBuilder` is never called from the task.

### D3. One hymn action at a time ("Decided without asking")

While a `HYMN_SHARE` task runs, the main window's view model marks "a hymn action runs". Save for everyone and Delete for everyone are off in every hymn row; typing and Discard my changes stay on in the other rows, and the row that started the action has its lyrics box and buttons off (R11). Settings' Reload all hymns button is off while a hymn action runs; while `HYMN_RELOAD` runs its dialog blocks Settings and the main window.

### D4. The result, and this computer's copy (NFR3.3)

When the outcome reaches the Swing thread, the view model looks up the row by its `RowId`:

- the row is still there and still holds the same hymn (same id, or for an Add the same new-hymn edit): the edit is dropped or kept as W2, W4 or W5 say, the row's copy is updated, and the action line shows its result;
- the row was removed, or its hymn changed while the call ran: no row is touched, and the action line shows nothing.

In both cases this computer's copy has already learned the change inside the task, before the outcome returns. `LibrarySync` checks every cached file's bytes against the Git blob SHA its marker lists, and one mismatch makes the whole copy count as not complete, so the copy must get the exact bytes that were sent. So `HymnStorePort.save` and `create` return a `Written` record with the new SHA and those bytes, and `LibrarySyncPort` gains two methods, which U5 adds to `core` (contract ownership rules; a change to the ports U2 owns, so their fakes and every user are rechecked in Code Generation):

```java
record Written(String path, byte[] content, String sha) {}
Written save(Hymn edited, String lastKnownSha, String userName);  // was: returns String
Written create(Hymn added, String userName);                      // was: returns String
void recordWritten(Written written);  // after a save or an add
void recordDeleted(String path);      // after a delete
```

`ShareHymn` passes the `Written` it got from `HymnStorePort` straight to `recordWritten`. `LibrarySync` writes `content` unchanged into the cache, puts `sha` into the marker's per-file index (or removes the path for a delete), writes the new marker, each through a temporary file and a rename (security-design S6), keeps the new marker as already checked, as it does after its own swap, and clears its in-memory hymn list, so the next `cachedHymns()` reads the new version, with no network call (Changed 2026-12-30, u5-hymns-and-sharing nfr-design review-01: `recordWritten` took a `Hymn`, from which the exact bytes cannot be rebuilt). Then the view model calls U4's `ServiceBuilder.matchHymns(cachedHymns())`, so every other row of the same hymn follows the new version or shows the badge (W2 step 3, W7) or the gone note (W5 step 3).

### D5. Reload all hymns (NFR3.2)

`ReloadAllHymns` (core) calls U2's existing `LibrarySyncPort.firstDownload(listener)`, the full download: one archive into `library/.staging/`, swapped in with a new marker only when every file has arrived, the old copy kept on any failure. No new port method is needed. It returns `Reloaded` or `Failed(kind)`. On `Reloaded`, the view model, on the Swing thread, calls `ServiceBuilder.clearHymnEdits()` and then does what a Check for updates that works does (U4 W8 steps 4 and 6). On `Failed`, nothing is called: every edit stays (R15). Because Settings and the reload dialog are modal, no edit can be made between the swap and the clearing. The progress bar follows the download's bytes, as U2's first download does.

### D6. Time limits (NFR3.1)

`HymnStore` sends each create, update or delete as one HTTP request with U2's HTTP set-up: connect 10 s, request 30 s. It is never retried; a timeout is `TimedOut` and ends as R10's failure line. The full download keeps U2's limits (connect 10 s, each request 5 minutes).

### D7. What a hymn action logs (NFR9.2)

`ShareHymn` and `ReloadAllHymns` each write one INFO line when they end: the action (`save`, `add`, `delete`, `reload`), the hymn id (none for a reload), how it ended (`saved` for a save or an add, `deleted` for a delete, `reloaded` for a reload, `refused`, or the failure kind; Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 9: a delete or a reload that worked was `saved`) and the seconds taken, measured with U4's `MonotonicClock`. Nothing is shown to the operator beyond the action line.

### D8. The migration tool (NFR3.4)

The tool walks the Sunday folders in date order (dates from the `year.month.day` names). It opens one PPT at a time with Apache POI, reads every slide's title and text, closes the file, and keeps only the hymns it found (title variants, blocks, date, file), so memory does not grow with the archive. It reads `HymnDatabase.db` once, read only, through the SQLite JDBC driver. It prints one line per Sunday folder (`2024.7.7: 2 PPTs read, 4 hymns`) and a last line with the totals. It has no time target and no threads of its own.

## Requirements that do not apply

| ID | Why |
|---|---|
| NFR1.1, NFR5.1 | U4's requirements (the time to make slides, ease of use), named only to say U5 does not change them |

## Sources

- [Q1 A] Background work through `BackgroundWork`, the service on the Swing thread, one path for every change.
- "Decided without asking" in `nfr-design-questions.md`: one hymn action at a time; the late-result rule; the copy updated by a temporary file and a rename; Reload as U2's full download; the migration's dates.
- [scope] U5 NFR requirements and functional spec; U2 and U4 performance design; contract C1.

## Assumptions & Open Questions

None.
