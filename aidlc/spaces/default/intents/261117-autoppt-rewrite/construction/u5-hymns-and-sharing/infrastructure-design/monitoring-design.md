# Monitoring Design: u5-hymns-and-sharing

The app sends nothing anywhere (FR15.1, NFR10). Monitoring is the local rolling log U2 set up, which the developer reads from a support request or the operator's "Open log folder". The migration prints to the developer's console. There are no alerts, dashboards or SLOs: a desktop app for fewer than 10 trusted operators has no on-call (Q1 A item 5).

Inputs: U5 `performance-design.md` (D7, D8), `security-design.md` (S1), `logical-components.md`, `functional-spec.md` (R10, M8), U4 `monitoring-design.md`, and `infrastructure-design-questions.md` (Q1 A).

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| Hymn actions | One INFO line per save, add, delete and reload: `action`, `hymn` (id), `result` (`saved`, `deleted`, `reloaded`, `refused` or the failure kind; Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 9), `seconds` (performance-design D7) | None | Shows how often saves are refused because someone else was first, and whether calls are slow |
| Hymn action failures | The same line with the failure kind and `PortFailure.code()` (security-design S1) | None | Matches the support details when an operator reports "Couldn't save the hymn for everyone" |
| Library copy updates | WARN line when `recordWritten` or `recordDeleted` fails, with the library path and failure kind | None | A failed update leaves the copy to U2's start-up repair (security-design S6) |
| Migration progress | One console line per Sunday folder (`2024.7.7: 2 PPTs read, 4 hymns`) and a totals line | None | The developer sees the run move and its size |
| Migration problems | `report.md` sections: unreadable PPTs and slides, folders with no PPT to read (functional-spec M8) | None | The developer reviews them before committing the files |

## Alerts

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| None | n/a | n/a | The operator sees the plain message on screen (R10, W8) and can copy the support details to the developer |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| None | n/a: no service-level targets for a desktop app (requirements.md Assumptions) | n/a |

## Logs & Tracing

- One local rolling log, as U2 set up. U5 writes to it only through U2's set-up, so every line passes the secret-removing converter (security-design S1).
- U5 logs structure and keys only: actions, hymn ids, library paths, failure kinds and codes, seconds. Never lyrics, a title typed in New hymn, the operator's name or a response body (NFR9.2).
- No tracing: one process, one hymn action at a time. An action's line is found by its order in the log.
- No dashboard. The migration writes no log file; its console output and `report.md` are its whole record.

## Sources

- [Q1 A] Monitoring is the local log only; the migration prints to the console.
- [scope] U5 NFR Design D7, D8, S1; U4 monitoring design; FR15.1.

## Assumptions & Open Questions

None.
