# Monitoring Design: u4-service-builder

The app sends nothing anywhere (FR15.1, NFR10). Monitoring is the local rolling log U2 set up, which the developer reads from a support request or the operator's "Open log folder". There are no alerts, dashboards or SLOs: a desktop app for fewer than 10 trusted operators has no on-call (Q1 A item 5).

Inputs: U4 `performance-design.md` (D6), `security-design.md` (S1, S2), `logical-components.md`, `functional-spec.md` (R26, R28), U2 `monitoring-design.md`, and `infrastructure-design-questions.md` (Q1 A).

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| Time to make slides | The `run end` INFO line: `outcome`, `rows`, `slides`, `seconds` (performance-design D6) | None; compared by hand with about 2 minutes for 60 slides | NFR1, NFR3 reference values |
| Save failures | WARN line `service save failed` with the failure kind (security-design S1) | None | Shows a full disk or a folder that can't be written |
| Unreadable service file | WARN line `service file unreadable file=service.json deleted=true` (or `deleted=false`, after a WARN line `service file not deleted file=service.json class=...`) (Changed 2026-12-25, u4-service-builder code-generation, review-01) | None | R5 |
| Clean-up failures | WARN line with the clean-up step and failure kind | None | W7 |

## Alerts

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| None | n/a | n/a | The operator sees the plain message on screen (R13, R19, R28) and can copy the support details to the developer (R26) |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| None | n/a: no service-level targets for a desktop app (requirements.md Assumptions) | n/a |

## Logs & Tracing

- One local rolling log, as U2 set up: up to 5 files of 1 MB, the oldest removed first, under `logs/` in the app-data folder. U4 writes to it only through U2's set-up, so every line passes the secret-removing converter (security-design S1).
- U4 logs structure and keys only: row ids, slide-type keys, failure kinds and codes, file names, counts and the run's seconds; never typed row text, lyrics or passage text (NFR9.2).
- No tracing: one process, one run at a time. A run's lines are found by their order in the log.
- No dashboard. The support details (R26) carry the version, system, Java version, error code, exception class and affected row, which is what the developer needs to find the matching log lines.

## Sources

- [Q1 A] Monitoring is the local log only.
- [scope] U4 NFR Design D6, S1, S2; U2 monitoring design; FR15.1.

## Assumptions & Open Questions

None.
