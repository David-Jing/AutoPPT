# Monitoring Design: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). The app has no server and sends no data anywhere except to the services it uses, so there is no remote telemetry, no crash-reporting service, no alert routing and no dashboard (Q4). The developer sees problems through four local sources, which the operator sends when asked. This file says what each source holds and what to look for in it.

Inputs: U2's `performance-design.md` (D1 to D7), `security-design.md` (S3), `logical-components.md`, `functional-spec.md`, `contract-summary.md` (C2, the 14 failure kinds), and `infrastructure-design-questions.md` (Q4).

## Sources

| Source | Where | What it holds | Who sees it |
|---|---|---|---|
| The log file | `logs/autoppt.log` in the app-data folder, 5 x 1 MB rolling | Start-up step timings, each port call's name, result kind and duration, retries, run start and end with each row's result, failures with error code, kind and class names. Redacted in the pipeline; no bodies, passage or hymn text, file contents or schedule names (security-design S3) | The operator, who sends it to the developer when asked |
| "Copy details for support" | The error screens (`ErrorModel`) | Error code, failure kind, class names of the cause chain; no message text, no secrets (same `core` code as the log) | The operator pastes it to the developer |
| DEBUG logging | Switched on by `autoppt.log.level=DEBUG` or `AUTOPPT_LOG_LEVEL=DEBUG`, never from the UI | More call detail for the app's own packages, still redacted and without bodies | The developer, on their own computer or with an operator |
| CI status | GitHub Actions, the AutoPPT repository | Build, Spotless, tests and coverage on the three runners (`cicd-pipeline.md`) | The developer |

## Metrics & KPIs

These are read from the log lines, not collected remotely.

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| Start-up step time (`startup step=<name> ms=<n>`) | Log, INFO | The NFR2.2 budget of each step (about 8 s); over it writes a WARN line | Finds the slow step (performance-design D6) |
| Start-up total (`startup total ms=<n>`) | Log, INFO | The app's own code adds no more than 1 s (NFR2.3) | A rise between versions points at the app, not the network |
| Library refresh time | Log, the refresh call's duration | 3 s target, 5 s limit (NFR3.1) | A slow shared library service or too many changed files |
| Full download time | Log, the download call's duration | 30 s for 500 hymns (NFR3.2), 60 s limit | First start and S1d |
| Retries per run | Log, each `writeRow` retry with its kind and wait | More than one retry in most runs | Google rate limits or server trouble (performance-design D3) |
| `TimedOut` count | Log, result kind | Any repeated `TimedOut` on the same call | A limit too tight, or a slow network at the operator's site |
| Row results per run | Log, run end | Any Problem row | The run worked only in part |
| CI pass rate | GitHub Actions | Any red run on `main` | A broken build blocks every later Unit |

## Alerts

There is no automatic alerting. Each line below is what the operator sees in the app, and where it leads.

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| No connection (NC) | The probe fails or times out at start-up | Low: re-checks every 5 s | The operator (their network) |
| Connection lost cover | `ConnectionLost` after start-up | Low | The operator; the app recovers when the probe succeeds |
| Library not available (LNA) | The full download fails | Medium | The operator retries; repeated, the operator sends support details to the developer |
| Update required (UR) | `NeedsAppUpdate` on `app.yaml` or `slide-types.yaml` with no readable cached copy | High: the app cannot run | The developer publishes a new version |
| "Ask the developer for a new setup file" | `KeyRejected` for the ESV key, library token or Google client | High | The developer issues a new setup file |
| Google client gone | `KeyRejected` at token refresh (a Make slides run stops with "Ask the developer for a new setup file."). At sign-in Google shows its own error page and never returns to the app, so the operator sees `CANCELLED` (after Cancel or the 5-minute wait) with "If Google showed an error, ask the developer for a new setup file.", and users report Google's error page (changed 2026-12-05, verification of S-01). A likely cause is that Google deleted the OAuth client after 6 months with no sign-ins or token use (infrastructure-specification Google Cloud project) | High: no one can sign in | The developer creates a new Desktop client in the same project and issues a new setup file; weekly use, or a developer sign-in, prevents it |
| Sign in again | `SignInExpired` (for example a refresh token unused for 6 months, or revoked) | Medium | The operator signs in again in the wizard |
| Template access | `AccessDenied` on `checkAccess` | High for that run | The developer shares the template with the user as viewer with copying allowed |
| Drive full | `DriveFull` | High for that run | The operator frees Drive space |
| Unexpected | `Unexpected`, or an uncaught exception (logged by the default handler) | High | The operator sends support details; the developer reads the code and class names |
| Red CI run | Any runner fails on `main` or a pull request | High for the developer | GitHub's own failure e-mail to the developer |

## SLIs / SLOs

These are targets the developer checks against support logs and the manual pre-release check, not service promises.

| SLI | SLO target | Measurement window |
|---|---|---|
| Start-up to the slice window, connected, cache complete | Within the NFR2.2 per-step budgets; app code at most 1 s (NFR2.3) | Each start-up, from the log |
| Library refresh at start-up | 3 s target, 5 s limit (NFR3.1) | Each start-up |
| Make slides run that ends with no Problem row, when the services are up | All runs in the manual pre-release check (team.md Testing Posture) | Each release |
| CI on `main` | Every push to `main` green on all three runners; a red run is fixed before the next change | Each push to `main` |

## Logs & Tracing

- **Aggregation**: none beyond the one local rolling file; nothing leaves the operator's computer (Q4). The developer reads the file the operator sends.
- **Tracing**: no distributed tracing. Each run logs a start line and an end line with the row results, and each port call logs its name, kind and duration, which is enough to follow one run.
- **Dashboards**: none. The GitHub Actions run list for the AutoPPT repository is the only status page.
- **What to look for first**: the last ERROR or WARN line, its error code and failure kind, then the `startup step` lines before it.

## Sources

- [Q4] No remote telemetry; the local log, the support text, the timing lines and CI status.
- [scope] Requirement ids from U2's NFR files; failure kinds from contract C2.

## Assumptions & Open Questions

- [assumption] GitHub's default notification of a failed workflow run reaches the developer by e-mail; no other routing is set up.
- None otherwise.
