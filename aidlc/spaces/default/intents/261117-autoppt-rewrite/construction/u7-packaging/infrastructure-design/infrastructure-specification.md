# Infrastructure Specification: u7-packaging

Unit U7 (kind `packaging`) has no server, no database and no cloud resource of its own. What it runs on is GitHub's free build machines (the release workflow) and AutoPPT's public release page (the zips and the latest-release address the app reads). Everything an operator runs is on their own computer.

Inputs: U7 `security-design.md` (S1 to S8, NFR Design, reviewed), `security-requirements.md` and `tech-stack-decisions.md` (NFR Requirements), `components.md` (`Startup`, `ReleaseChecker`, `ScreenViews`), `contract-summary.md` (`ReleaseCheckerPort`, `ReleaseInfo`, the time limits), team.md Deployment, today's `.github/workflows/build.yml` and `app/build.gradle.kts`, and `infrastructure-design-questions.md` (Q1 A, answered by the orchestrator under David's standing delegation, and the "Decided without asking" list, confirmed "Looks correct"). For a `packaging` Unit NFR Design writes only `security-design.md`: there is no `performance-design`, `scalability-design`, `reliability-design`, `observability-design` or `logical-components` file for U7, and U7 has no Functional Design (`functional-spec`); the start-up behaviour comes from FR16, the stories US16.1, US16.2, US18.9 and the mockup M0c instead.

## Deployment

| Facet | Choice | Rationale |
|---|---|---|
| Compute model | The desktop app on the operator's own computer; the release build on GitHub-hosted runners (`windows-2025`, `macos-15`, `macos-15-intel`) | No server (C-T4); `jpackage` cannot build for another system, so each zip is made on its own kind of machine (high-level-design F11) |
| Networking | Outbound only from the app: one HTTPS `GET` to `https://api.github.com/repos/David-Jing/AutoPPT/releases/latest` at start-up; Download opens a `https://github.com/David-Jing/AutoPPT/releases/download/...` link in the browser. No inbound connection | security-design S1, S2; NFR10.1 |
| Storage | The zips on the release page (kept for every release, so rollback can mark an older one as latest); between release jobs, each zip as a workflow artifact kept 1 day | team.md Deployment; Q1 A item 6 |
| Environments | One: published releases. Drafts are the check step, never seen by the update check. No staging | team.md Deployment; NFR17.1 |
| Infrastructure as code | The two workflow files in the project: `build.yml` (unchanged) and the new `release.yml`; the packaging task in `app/build.gradle.kts` | security-design S5; cicd-pipeline.md |
| Sizing | The runners' default size; the 30-minute job limit `build.yml` uses | Free tier (C-T8); today's builds finish well inside it |
| What a release holds | `AutoPPT-<version>-windows-x64.zip`, `AutoPPT-<version>-macos-arm64.zip`, `AutoPPT-<version>-macos-x64.zip`, each unpacking to one folder `AutoPPT` with only the app and "README.txt"; `licences.txt` is inside the app (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1) | security-design S5; NFR4.1 |

## Infrastructure Services

| Service | Role | Configuration | Notes |
|---|---|---|---|
| GitHub release page of `David-Jing/AutoPPT` | Distribution (the zips) | Public; each release created as a draft and published by hand | Free (NFR16); the latest-release address ignores drafts and pre-releases |
| GitHub latest-release address | The update check's one source | `GET /repos/David-Jing/AutoPPT/releases/latest`, no key; a short whole-call limit shared with the start-up connection check (one constant in `core`), never the shared library's 5-minute download limit | security-design S1; NFR2.1; David: no hard 5-second limit |
| GitHub Actions | Build and release | `build.yml` as today; `release.yml` on `v*.*.*` tags, `contents: read` everywhere except the draft-release job (`contents: write`), actions pinned to fixed commits, the workflow's built-in token only | security-design S5; NFR17.2 |

## Shared Infrastructure

| Shared Resource | Owner Unit | Consumer Units | Access Boundary |
|---|---|---|---|
| The start-up network time limit (one constant in `core`) | U7 moves it to `core`; U2 built it in the connection check | U2 (`HttpsConnectivityProbe`), U7 (`ReleaseChecker`) | Read only; no setting changes it |
| The build workflow `build.yml` and `./gradlew build` | U2 | Every Unit; the release jobs run the same `./gradlew build` first | U7 adds the licence check to `./gradlew build` (security-design S6) and does not change `build.yml` |

## Sources

- [Q1 A] One new workflow; free public hosting; operators reach only the public address and the release page; local log only; the release check list; rollback.
- "Decided without asking" in `infrastructure-design-questions.md`: the shared time-limit constant, the workflow's shape, the packaging task, the licence check, no new secret, the tag log line, the check list additions, the port comments, old releases kept.
- [scope] U7 NFR Design S1 to S8; team.md Deployment; `build.yml`.

## Assumptions & Open Questions

- [assumption] AutoPPT's repository and its releases stay public.
- [assumption] GitHub keeps the `macos-15-intel` runner until August 2027; after that its job and zip are removed (security-design S5).
- None otherwise.
