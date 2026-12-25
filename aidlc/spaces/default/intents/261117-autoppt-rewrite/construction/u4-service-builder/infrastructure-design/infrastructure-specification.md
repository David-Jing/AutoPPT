# Infrastructure Specification: u4-service-builder

U4 is part of the one desktop app. It has no server, no cloud resource and no infrastructure of its own to provision (`infrastructure-design-questions.md` Q1 A). This file records where U4's files and calls live, so Code Generation and the release work have one place to look.

Inputs: U4 `performance-design.md` (D1 to D8), `security-design.md` (S1 to S8), `logical-components.md`, `functional-spec.md` (W5, W7, R5, R31), `components.md`, `contract-summary.md` (C1, C9, C11), U2 `infrastructure-specification.md` and `infrastructure-design-questions.md` (Q1 A, Q2 A).

## Deployment

| Facet | Choice | Rationale |
|---|---|---|
| Compute model | Runs inside the operator's desktop app process, as U2 set up; background work on virtual threads through `BackgroundWork` | NFR Design D1; FR16.1 |
| Networking | Outbound HTTPS only, through U2's existing clients: Google Drive (new calls from `SlidesCleaner`), Google Slides, the scripture service and the shared library. No inbound port | NFR10; security-design S6 |
| Storage | The app-data folder U2 set up (`%APPDATA%\AutoPPT`, `~/Library/Application Support/AutoPPT`). U4 adds `service.json` and more keys in `settings.json` (Changed 2026-12-25, u4-service-builder code-generation, review-01: no `service.json.bad`) | contract C9; security-design S3 |
| Environments | None: there is no staging. Each operator's computer is its own environment | team.md Deployment |
| IaC approach | None: nothing to provision | Q1 A |
| Resource sizing | No sizing: `service.json` is a few kilobytes for a normal service; no limit on rows | performance-requirements NFR3.2 |

## Infrastructure Services

| Service | Role | Configuration | Notes |
|---|---|---|---|
| Google Drive (`files.list`, `files.update`) | external file service | The Drive client and sign-in U2 already have; Slides and Drive access, as granted at sign-in; 30-second read timeout; no retry on clean-up | `SlidesCleaner`; no change to the Google project or the setup file (Q1 A item 4) |
| Scripture service | external text service | U2's `BibleSource`; one passage check from the editor at a time | performance-design D4 |
| Google Slides (`presentations.get`) | external template reader | U2's `TemplateReaderPort` and Google client; 30-second read timeout; read once per session for the schedule roles (`SCHEDULE_ROLES`), as well as by each run | performance-design D1 |
| Shared library | external file service | U2's `LibrarySyncPort.refresh` and `firstDownload`, started from Check for updates (`CHECK_FOR_UPDATES`); U2's timeouts | functional-spec W8 |
| Local files | storage | `PrivateFiles.writeAtomically`; 0600 in a 0700 folder on macOS | security-design S3 |

## Shared Infrastructure

| Shared Resource | Owner Unit | Consumer Units | Access Boundary |
|---|---|---|---|
| App-data folder | U2 u2-first-slice | U4 (`service.json`, `settings.json` keys; Changed 2026-12-25, u4-service-builder code-generation, review-01) | Only `ServiceStore` writes the service files and only `UserSettings` writes `settings.json` |
| Google sign-in and Drive client | U2 u2-first-slice | U4 `SlidesCleaner` | Through `GoogleAuthPort` and the existing Google clients |
| `BackgroundWork` and `TaskKind` | U2 u2-first-slice | U4 (six new task kinds) | One task of each kind at a time (performance-design D1) |

## Sources

- [Q1 A] No cloud, no new Google set-up, no new workflow.
- [scope] U4 NFR Design; contract C9 and C11; team.md Deployment.

## Assumptions & Open Questions

None.
