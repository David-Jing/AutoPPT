# Monitoring Design: u7-packaging

The app sends nothing anywhere (FR15.1, NFR10). Monitoring is the local rolling log U2 set up, which the developer reads from a support request or the operator's "Open log folder", plus what GitHub shows the developer about each release run. There are no alerts, dashboards or SLOs: a desktop app for fewer than 10 trusted operators has no on-call.

Inputs: U7 `security-design.md` (S3, S5, S8), `security-requirements.md` (NFR9.1, NFR13.3, NFR17.1), U5 and U4 monitoring designs, and `infrastructure-design-questions.md` (Q1 A, answered by the orchestrator under David's standing delegation, and the "Decided without asking" list, confirmed "Looks correct"). U7 has no `observability-design` (kind `packaging`), so the strategy here comes from security-design S3 and the shared rule that the app logs locally only.

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| Update check result | One INFO line per start: `update check result=<newer\|not-newer\|no-zip\|failed> version=<x.y.z or none>`, with `kind=` and `code=` on a failure; a release tag that is not a version logs `result=failed code=RELEASE_TAG_INVALID` (security-design S3) | None | Tells the developer, from a support request, whether an operator's app saw the new release and why not |
| Release run | The release workflow's run page on GitHub: each job's status and log | A failed job stops the release | No draft release is created unless every build job passed |
| Draft release contents | The draft's assets | Exactly three zips (two after the Intel runner is retired) | Checked by hand in the release check list |

## Alerts

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| Release workflow failed | Any job of `release.yml` fails | Blocks the release | GitHub's own e-mail to the developer about a failed run; no extra alerting is set up |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| None | n/a: no service-level targets for a desktop app and a release run by hand | n/a |

## Logs & Tracing

- The update check writes to the app's local log only through U2's set-up, so every line passes the secret-removing converter. It logs no key, no reply body, no URL with a query and no path in the user's folders (NFR9.1).
- No tracing: one request per start.
- No dashboard. The release check list, `docs/release-checklist.md`, is the record of each release check: before the first release only, read the release workflow's tag check (the tag must be `v` and the `version=` line of `gradle.properties`) and its permissions (only the draft-release job can write) (Changed 2026-12-31, u7-packaging code-generation, Step 11); each zip opens on its kind of computer; the version on the start-up screen; an installed copy replaced with the service and settings kept; one real PPT made in Google Drive; the keyboard and contrast of the new screen in both themes; each zip's font folder holds only TeX Gyre Adventor and its licence; each app holds `licences.txt` (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1); a text search of the message files and the three "README.txt" files finds none of "GitHub", "repo", "commit", "API", "token" or "deck"; then publish by hand. From the second release, with the previous version installed, no prompt while the release is a draft and the prompt once it is published (security-design S8).

## Sources

- [Q1 A] Monitoring is the local log only; the developer checks each release by hand.
- "Decided without asking": the tag log line; the check list additions.
- [scope] U7 security-design S3, S5, S8; FR15.1; NFR10.

## Assumptions & Open Questions

None.
