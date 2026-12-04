## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-04
**Iteration:** 2
**Verdict Dictated:** no

### Prior findings

| ID | Was | Now | Evidence |
| --- | --- | --- | --- |
| R-01 | Major | Fixed | traceability.json now has 63 upstream_ids and 63 coverage rows. I extracted every NFRx.y id (lettered sub-ids included) from U2's nfr-design and nfr-requirements files and compared: no id is missing, and each row is OK with a named IS, MD or CI target, or N/A with a reason. The N/A rows (for example NFR9.8a, NFR11.2, NFR13.3) name the design section that meets them. |
| R-02 | Major | Fixed | infrastructure-specification.md > Shared Infrastructure now says each AutoPPTData file carries a whole-number schemaVersion of 1 (NFR12.1). Deployment > Secrets says no system keychain is used (NFR9.1). The NFR9.9 row names security-design S4, which exists (the S4 heading covers NFR9.9 to NFR9.13). |
| R-03 | Major | Fixed | cicd-pipeline.md > Pass rule no longer credits team.md with a pull-request rule. The run on main is the check for direct commits, and the pull request for topic branches is stated as the developer's practice and repeated under Assumptions. The monitoring SLI reads "Every push to main green on all three runners; a red run is fixed before the next change". |
| R-04 | Minor | Fixed | The matrix names windows-2025, macos-15 and macos-15-intel, says never -latest, and drops macos-13. A sentence says Windows 10 and macOS 12 are covered by the manual pre-release check. An assumption covers a label being retired. |
| R-05 | Minor | Fixed | Concurrency cancels only per pull request; runs on main are never cancelled. The On failure row has each module's test task finalized by its JaCoCo report (finalizedBy), so the report exists when a test fails. |
| R-06 | Minor | Fixed | The IS Google Cloud project row holds the lifetime rules (client deleted after 6 months unused, oldest refresh token lost after 100 sign-ins). monitoring-design.md Alerts has a "Google client gone" row with cause, severity and route. |

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u2-first-slice/infrastructure-design/traceability.json > upstream_ids and coverage | (R-01) The file does not cover every upstream id. Missing ids that the NFR design files or tech-stack-decisions name: NFR2.6, NFR2.7, NFR2.8 (ESV and check 10 s, every Google call 30 s, sign-in 5 minutes; performance-design D2 says NFR2.4 to NFR2.10); NFR9.2, NFR9.2a, NFR9.2b (owner-only files and folders, security-design S1); NFR9.6, NFR9.6a to NFR9.6c (logging, S3); NFR9.7a (crash dumps, S7); NFR9.8, NFR9.8a (S2); NFR9.10, NFR9.11, NFR9.12 (loopback server, page, scopes; S4 says NFR9.9 to NFR9.13); NFR12.2 (D7 says NFR12.1 to NFR12.3); NFR13.1 to NFR13.3, NFR14.1, NFR15.1, NFR16.1 (tech-stack-decisions, and cicd-pipeline.md and infrastructure-specification.md cite several of them). The gap is visible inside the artifacts: cicd-pipeline.md cites NFR9.2 for the system-specific tests, and infrastructure-specification.md states the scopes and the 5-minute sign-in wait, yet none of these ids is in the file. Show it by diffing the ids in nfr-design/*.md and tech-stack-decisions.md against `coverage`. | Add every missing id (including the lettered sub-ids) to `upstream_ids` and `coverage`, each with an OK target that names the real section, or a reasoned N/A. | New |
| R-02 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u2-first-slice/infrastructure-design/traceability.json > coverage rows NFR12.1, NFR9.9, NFR9.1 | (R-02) Some OK targets name content the target does not hold. NFR12.1 points to "IS Shared Infrastructure (the initial AutoPPTData configuration files carry schemaVersion)", but that row says nothing about schemaVersion. NFR9.9 points to IS Infrastructure Services for "PKCE and state", but that row only says the client is a Desktop app. NFR9.1 names "no keychain", which infrastructure-specification.md never says. | Either add the missing statement to the named section (one clause each) or change the target to the section that holds it (security-design S4 for PKCE and state, performance-design D7 for schemaVersion). | New |
| R-03 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u2-first-slice/infrastructure-design/cicd-pipeline.md > The build workflow, Pass rule; monitoring-design.md > SLIs / SLOs, CI on main | (R-03) The pass rule says topic branches merge "only after a green pull-request run (team.md Way of Working)", and the SLI says "green ... before any squash merge". team.md Way of Working says only that small changes go straight to `main` and bigger ones use topic branches merged by squash. It requires no pull request and no green run before merge. The coverage floor is "checked in the automated build before merge" (Testing Posture), which a direct push to `main` cannot satisfy before the fact. The design invents a merge rule and credits it to team.md. | Reword: a green run on `main` is the check for direct commits, and a green pull-request run is the developer's practice for topic branches (no stated team rule). Drop the team.md attribution, or record the pull-request rule as an assumption. | New |
| R-04 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u2-first-slice/infrastructure-design/cicd-pipeline.md > Matrix; Assumptions & Open Questions | (R-04) The matrix uses floating labels (`windows-latest`, `macos-latest`), so the OS image changes under the build with no commit. The Intel label option `macos-13` was retired by GitHub in late 2025, so the assumption offers a label that cannot run. NFR4.1 claims Windows 10/11 and macOS 12 or later, and the runners cover only the newest images; the design does not say so. | Name explicit runner labels in the design (for example `windows-2025`, `macos-15`, `macos-15-intel`) and drop `macos-13`. Add one sentence that CI covers current OS images only and older systems are covered by the manual pre-release check. | New |
| R-05 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u2-first-slice/infrastructure-design/cicd-pipeline.md > Concurrency; On failure | (R-05) "A newer push cancels the older run on the same branch" also cancels a `main` run when two pushes arrive close together, and the monitoring design counts every red or missing run on `main` as a signal. Separately, the failure upload names JaCoCo reports, but a failed test task stops before the report task runs unless the report is wired to run after tests (`finalizedBy`). Without it, the coverage report is missing exactly when the coverage rule fails. | Limit cancel-in-progress to pull-request runs (keep every `main` run). State that the JaCoCo report and verification run after the tests even when they fail, or drop the JaCoCo report from the failure artifact. | New |
| R-06 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u2-first-slice/infrastructure-design/infrastructure-specification.md > Infrastructure Services, Google Cloud project | (R-06) The row omits the Google project's own lifetime rules in high-level-design (Google section, near line 589): the OAuth client is deleted after 6 months with no sign-ins or token use, and a 101st sign-in with the same client drops the oldest token. monitoring-design.md routes `KeyRejected` for the Google client to a new setup file but never says why it can happen or that weekly use (or a developer sign-in) keeps the client alive. | Add one sentence to the row on the 6-month client deletion and the token-per-client limit, and one line in monitoring-design.md Alerts naming this as a cause of `KeyRejected` for the Google client. | New |
| R-07 | Minor | none | No new findings. The fixes introduced no contradictions: ids, runner labels, alert names and cross-references resolve across the four artifacts. | None | New |

> R-01 Not re-checked this round

> R-02 Not re-checked this round

> R-03 Not re-checked this round

> R-04 Not re-checked this round

> R-05 Not re-checked this round

> R-06 Not re-checked this round

### Validation Tool Results

| Tool | Result | Interpretation |
| --- | --- | --- |
| NFR id coverage diff (grep of ids in U2 nfr-design and nfr-requirements against traceability.json) | PASS: 63 of 63 ids covered, none extra | Confirms R-01 is fixed |
| Cross-reference spot checks (security-design S4, NFR4.1, NFR9.9, NFR12.1 wording) | PASS | Targets named in the artifacts exist and say what the artifacts claim |

### Summary

All six prior findings are fixed and the fixes introduced no new problems. The traceability file covers every upstream NFR id, the shared-infrastructure and secrets clauses are in place, the pass rule is honest about what team.md requires, the runners are pinned, and the Google client lifetime has both a specification entry and an alert. A developer could build the U2 workflow, Google project and local monitoring from these files without further architectural guidance. Verdict: READY, because there are no Critical or Major findings open.
