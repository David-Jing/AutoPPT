# Infrastructure Specification: u5-hymns-and-sharing

U5 is part of the one desktop app, plus a one-time developer tool. It has no server, no cloud resource and no infrastructure of its own to provision (`infrastructure-design-questions.md` Q1 A). This file records where U5's files and calls live, so Code Generation and the release work have one place to look.

Inputs: U5 `performance-design.md` (D1 to D8), `security-design.md` (S1 to S9), `logical-components.md`, `functional-spec.md` (W2 to W9), `components.md`, `contract-summary.md` (C1, C6, C9, C11), U4 `infrastructure-specification.md`, high-level-design.md §10, and `infrastructure-design-questions.md` (Q1 A and the "Decided without asking" list, confirmed "Looks correct").

## Deployment

| Facet | Choice | Rationale |
|---|---|---|
| Compute model | The hymn editor and Reload all hymns run inside the operator's desktop app process, as U2 set up; background work on virtual threads through `BackgroundWork` (`HYMN_SHARE`, `HYMN_RELOAD`). The migration is a separate developer-only Java process started by `./gradlew :app:migrateHymns` on the developer's Mac | performance-design D1, D8; Q1 A items 1 and 6 |
| Networking | The app: outbound HTTPS only, to the shared library's file service (new create, update and delete calls from `HymnStore`) and its archive download (Reload all hymns, as U2's full download). No inbound port. The migration: no network at all | NFR10; security-design S2, S7 |
| Storage | The app-data folder U2 set up. U5 adds the `hymnEdit` key in U4's `service.json`, and writes saved hymns into U2's library copy (`library/hymns/<id>.md` and `library/complete.json`). The migration writes only into the empty output folder the developer names | contract C9; security-design S5, S6, S7 |
| Environments | None: there is no staging. Each operator's computer is its own environment, and AutoPPTData's `main` is the one shared library | team.md Deployment |
| IaC approach | None: nothing to provision | Q1 A item 4 |
| Resource sizing | No sizing: a hymn file is a few kilobytes; the library holds up to 500 hymns; the migration holds one PPT in memory at a time | NFR3; performance-design D8 |

## Infrastructure Services

| Service | Role | Configuration | Notes |
|---|---|---|---|
| Shared library file service (`contents/hymns/<id>.md`: create, update, delete) | external file service | The shared-library key the setup file already holds (Contents read/write); U2's endpoints and HTTP set-up; connect 10 s, request 30 s; no retry | `HymnStore`; only `hymns/` (security-design S3, S4) |
| Shared library archive download | external file service | U2's `LibrarySyncPort.firstDownload`; connect 10 s, each request 5 minutes; staging and swap unchanged | Reload all hymns (performance-design D5) |
| Shared library refresh | external file service | U2's `LibrarySyncPort.refresh`, started from the "Hymn not saved" or "Hymn not deleted" dialog through U4's `CHECK_FOR_UPDATES` | performance-design D1 |
| Local library copy | storage | `PrivateFiles.writeAtomically` for the hymn file and the marker, under `LibrarySync`'s lock (`recordWritten`, `recordDeleted`) | security-design S6 |
| Local service file | storage | U4's `ServiceStore`, now with `hymnEdit` | security-design S6 |
| Archive of past services and `HymnDatabase.db` | local developer input | Read only by the migration; the database opened with `mode=ro` | security-design S7; developer's Mac only |

## Shared Infrastructure

| Shared Resource | Owner Unit | Consumer Units | Access Boundary |
|---|---|---|---|
| AutoPPTData (`hymns/`) | U2 u2-first-slice (reader) | U5 (writer of `hymns/<id>.md` only) | `HymnStore` writes only ids of lower-case letters, digits and hyphens under `hymns/` (security-design S3) |
| Local library copy (`library/` in the app-data folder) | U2 u2-first-slice | U5 (`recordWritten`, `recordDeleted`, Reload) | Written only by `LibrarySync`, under its lock |
| `service.json` | U4 u4-service-builder | U5 (the `hymnEdit` key) | Written only by `ServiceStore` |
| `BackgroundWork` and `TaskKind` | U2 u2-first-slice | U5 (two new task kinds) | One task of each kind at a time (performance-design D1) |

## Sources

- [Q1 A] No cloud, no new key, no new workflow; the migration only on the developer's Mac.
- "Decided without asking": no AutoPPTData change.
- [scope] U5 NFR Design; contracts C1, C6, C9, C11; team.md Deployment.

## Assumptions & Open Questions

None.
